@tool
extends Node3D
const Rig = preload("res://system/camera_rig.gd")
const DayCycle = preload("res://system/day_cycle.gd")

var environment := Environment.new()
var lens := CameraAttributesPractical.new()
var key := DirectionalLight3D.new()
var world := WorldEnvironment.new()
var shafts := preload("res://system/light_shafts.gd").new()
var lit := 1.0
var night := 1.0
var lamps: Array[OmniLight3D] = []
var base_power := PackedFloat32Array()
var flickers := PackedByteArray()
var props: Array[MeshInstance3D] = []
var braziers:=preload("res://system/braziers.gd").new()
var houses: Array[ShaderMaterial] = []
var masonry: ShaderMaterial = preload("res://materials/masonry.tres").duplicate()
var caster_material:=ShaderMaterial.new()
var dof := true
var lamps_enabled := true
var mist_enabled := true
var original_dof := false
var original_mist := false
var shadowed: Array[int] = []
const LOOK_AHEAD := .48
const ENTER_MARGIN := .60
const LEAVE_MARGIN := 1.80
var shadow_view:=Transform3D.IDENTITY
var shadow_prediction:=Transform3D.IDENTITY
var shadow_projection:=Projection()
var shadow_ready:=false
var shadow_overview:=false
var carried := OmniLight3D.new()
var bounce := DirectionalLight3D.new()
# Blender gives total radiant power for a point. Account for inverse-square
# spreading and a Lambert surface, then fit the finite Godot light radius.
const POINT_GAIN := .57/(4.*PI*PI)
var source_mode:=false
var source:Dictionary
var radiant_power:=PackedFloat32Array()
var classic_power:=PackedFloat32Array()
var source_colors:=PackedColorArray()

func build(town:Node3D, camera:Camera3D, from_blender:bool) -> void:
	source=town.get_meta("blender")
	name = "Daylight"
	key.name = "SunAndMoon"
	key.shadow_enabled = true
	key.shadow_bias = .027
	key.shadow_normal_bias = .9
	key.directional_shadow_mode = DirectionalLight3D.SHADOW_PARALLEL_4_SPLITS
	key.directional_shadow_blend_splits = true
	key.directional_shadow_fade_start = .975
	# Fixed PCF taps avoid the frame-to-frame changes in the contact-hardening
	# filter when the sun rotates slowly. Keep the actual light moving.
	key.light_angular_distance = 0.
	key.shadow_blur = 1.6
	add_child(key)
	bounce.name = "Skylight"
	add_child(bounce)
	bounce.look_at_from_position(Vector3(-13.,7.,8.),Vector3.ZERO,Vector3.UP)
	bounce.light_specular = .0
	bounce.light_color = Color("92ccff")
	world.environment = environment
	add_child(world)
	camera.attributes = lens
	environment.background_mode = Environment.BG_COLOR
	environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	environment.reflected_light_source = Environment.REFLECTION_SOURCE_DISABLED
	environment.tonemap_mode = Environment.TONE_MAPPER_ACES
	environment.tonemap_white = 4.8
	environment.ssao_enabled = true
	environment.ssao_radius = .85
	environment.ssao_intensity = 3.7
	environment.ssao_detail = 1.1
	environment.ssao_power = 1.48
	environment.ssao_light_affect = .42
	environment.adjustment_enabled = true
	environment.adjustment_saturation = .98
	environment.adjustment_contrast = 1.03
	environment.glow_enabled = true
	environment.glow_blend_mode = Environment.GLOW_BLEND_MODE_ADDITIVE
	environment.glow_intensity = .427
	environment.glow_strength = 1.025
	environment.glow_hdr_threshold = 1.54
	environment.glow_hdr_scale = 1.21
	environment.glow_bloom = .003
	environment.glow_normalized = true
	for i in range(7): environment.set_glow_level(i,[.08,.16,.51,.83,.68,.39,.19][i])
	environment.fog_enabled = true
	environment.fog_mode = Environment.FOG_MODE_DEPTH
	environment.fog_depth_curve = 1.23
	environment.fog_light_energy = .58
	environment.fog_sky_affect = 1.
	environment.fog_height_density = 0.
	environment.volumetric_fog_density = .006
	environment.volumetric_fog_length = 55.
	environment.volumetric_fog_detail_spread = 1.25
	environment.volumetric_fog_temporal_reprojection_enabled = false
	environment.volumetric_fog_sky_affect = 0.
	environment.volumetric_fog_ambient_inject = .31
	environment.volumetric_fog_anisotropy = .43
	add_child(shafts)
	shafts.build()
	caster_material.shader=preload("res://materials/caster.gdshader")
	for piece in town.get_children():
		if piece.is_in_group("braziers"):
			props.append(piece)
		elif piece.is_in_group("facades"):
			piece.material_override=piece.mesh.surface_get_material(0).duplicate()
			houses.append(piece.material_override)
		else:
			piece.material_override=masonry
			if piece.name!="Lantern":
				add_caster(piece)
	braziers.build(self,props)
	build_points()
	set_source(from_blender)
	carried.name = "LanternGlow"
	carried.light_color = Color("ffbd65")
	carried.omni_range = 2.85
	# The smaller lamp hangs close to the fingers and paving.
	carried.omni_attenuation = .78
	carried.shadow_enabled = true
	carried.shadow_normal_bias = .28
	carried.shadow_bias = .02
	carried.light_specular = .5
	town.get_node("Lantern").add_child(carried)

func add_caster(piece:MeshInstance3D) -> void:
	# Draw the original triangles exactly once into each shadow map, including
	# distant woods. Skip the expensive pigment, cutaway and surface shaders.
	# Sharing the Mesh also keeps the animated wheel and train in lockstep.
	piece.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	var depth:=MeshInstance3D.new()
	depth.name="Shadow"
	depth.mesh=piece.mesh
	depth.material_override=caster_material
	depth.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_SHADOWS_ONLY
	piece.add_child(depth)

func build_points() -> void:
	# Both grades share the same emitters, depth maps and attenuation. Sum
	# coincident Blender emitters once, retaining classic brightness at street level.
	var seen:={}
	for row in source.points:
		var v:=Vector3(row[0],row[1],row[2])
		var cool:bool=row[5]<.5
		var hearth:int=braziers.index.get(braziers.key_at(v),-1)
		var fire:=hearth>=0 and is_equal_approx(row[4],.44)
		var power:float=row[3]*POINT_GAIN*(.38 if cool else 1.)
		if seen.has(v):
			radiant_power[seen[v]]+=power
			continue
		seen[v]=lamps.size()
		var light:=OmniLight3D.new()
		light.name="Point_%02d"%lamps.size()
		light.position=v
		light.shadow_normal_bias=.5
		light.shadow_bias=.031
		if fire:
			# The flame has a broad luminous core. Let the rim occlude
			# part of it instead of projecting a point-source silhouette.
			var scale_factor:float=props[hearth].get_meta("brazier_scale")
			light.light_size=.155*scale_factor
			light.shadow_blur=1.35
		else:
			var radius:float=minf(.07,row[4]) if cool else row[4]*.35
			light.shadow_blur=clampf(1.36+radius*5.45,1.55,3.2)
		light.omni_shadow_mode=OmniLight3D.SHADOW_DUAL_PARABOLOID
		light.light_volumetric_fog_energy=.72
		light.omni_range=clampf(sqrt(row[3])*.67,3.4,9.)
		light.omni_attenuation=2.
		add_child(light)
		lamps.append(light)
		flickers.append(2 if cool else (1 if fire else 0))
		source_colors.append(Color(row[5],row[6],row[7]).linear_to_srgb())
		radiant_power.append(power)
		# Keep the classic pools of warm light. The slightly lower bowls
		# need a little less power with the shared inverse-square falloff.
		classic_power.append(row[3]*(.014 if cool else (.055 if fire else .023)))

func set_source(enabled:bool) -> void:
	if enabled==source_mode and not base_power.is_empty():return
	source_mode=enabled
	masonry.set_shader_parameter("source_material",enabled)
	for mat in houses: mat.set_shader_parameter("source_material",enabled)
	environment.tonemap_mode=Environment.TONE_MAPPER_AGX if enabled else Environment.TONE_MAPPER_ACES
	environment.adjustment_enabled=not enabled
	environment.ssao_intensity=1.35 if enabled else 3.7
	base_power=radiant_power if enabled else classic_power
	for i in lamps.size():
		var cool:=flickers[i]==2
		var tint:=Color("4cbeff") if cool else (Color("ffae53") if flickers[i]==1 else Color("ffb25b"))
		lamps[i].light_color=source_colors[i] if enabled else tint
		lamps[i].light_specular=(.055 if cool else .5) if enabled else .57

func toggle_focus(original:bool) -> bool:
	if original:
		original_dof=not original_dof
		return original_dof
	dof=not dof
	return dof

func toggle_mist(original:bool) -> bool:
	if original:
		original_mist=not original_mist
		return original_mist
	mist_enabled=not mist_enabled
	return mist_enabled

func update_shadows(camera:Rig, wide:bool) -> void:
	# Stable cascades around the occupied depth bands. The furthest surfaces
	# are within 117 m on the routes and 171 m in the two wide shots.
	if not shadow_ready or shadow_overview!=wide:
		key.directional_shadow_max_distance=185. if wide else 136.
		key.directional_shadow_split_1=.46 if wide else .19
		key.directional_shadow_split_2=.57 if wide else .29
		key.directional_shadow_split_3=.70 if wide else .45
		shadow_overview=wide
	var current:=camera.global_transform
	var predicted:=camera.forecast(LOOK_AHEAD)
	var projection:=camera.get_camera_projection()
	if shadow_ready and current==shadow_view and predicted==shadow_prediction and projection==shadow_projection:return
	var now:=camera.get_frustum()
	var ahead:Array[Plane]=[]
	if predicted!=current:
		var move:=predicted*current.affine_inverse()
		for p in now: ahead.append(move*p)
	shadow_view=current
	shadow_prediction=predicted
	shadow_projection=projection
	shadow_ready=true
	shadowed.clear()
	for i in base_power.size():
		var lamp:=lamps[i]
		# A bulb outside the frame can cast across a visible wall. Only retire
		# it when the entire influence sphere has cleared both camera views.
		var radius:=lamp.omni_range+(LEAVE_MARGIN if lamp.shadow_enabled else ENTER_MARGIN)
		var pos:=lamp.global_position
		var keep:=true
		for j in now.size():
			if now[j].distance_to(pos)>radius and (ahead.is_empty() or ahead[j].distance_to(pos)>radius):
				keep=false
				break
		if lamp.shadow_enabled!=keep:lamp.shadow_enabled=keep
		if keep:shadowed.append(i)

func update(cycle: DayCycle, t: float, camera: Rig, foot: Vector3, focus: float, overview := false) -> void:
	var sky := cycle.sample()
	var original:bool=source_mode and camera.get("gallery")=="blender"
	var energy:float=sky.energy*(.423+sky.moon*.13)
	var ambient_energy:float=sky.fill*(.51+sky.moon*.196)
	# The file contains an evening key. Fade to it at dusk and let the
	# existing clock animate sunlight for the remainder of the day.
	var weight:=smoothstep(.0,.94,sky.moon)
	var sun:Dictionary=source.sun
	var d:Array=sun.direction
	sky.direction=sky.direction.slerp(Vector3(d[0],d[1],d[2]),weight)
	if source_mode:
		sky.key=sky.key.lerp(Color(sun.color[0],sun.color[1],sun.color[2]).linear_to_srgb(),weight)
		energy=lerpf(energy,sun.energy/PI,weight)
		var bg:Array=source.ambient
		sky.ambient=sky.ambient.lerp(Color(bg[0],bg[1],bg[2]).linear_to_srgb(),weight)
		ambient_energy=lerpf(ambient_energy,1.,weight)
		sky.exposure=lerpf(sky.exposure,source.exposure,weight)
		sky.lit=lerpf(sky.lit,1.,weight)
	environment.glow_enabled=not original
	environment.glow_intensity=.19 if source_mode else .427
	night = sky.lit
	lit = night if lamps_enabled else 0.
	key.light_color = sky.key
	bounce.light_energy = 0. if source_mode else sky.moon*.182
	key.light_energy = energy
	key.look_at_from_position(sky.direction * 50., Vector3.ZERO,Vector3.UP)
	environment.ambient_light_color = sky.ambient
	environment.ambient_light_energy = ambient_energy
	environment.fog_light_color = sky.fog
	environment.background_color = sky.fog
	environment.fog_enabled = original_mist if original else mist_enabled
	environment.volumetric_fog_enabled = mist_enabled and not overview
	environment.volumetric_fog_density = lerpf(.0044,.0068,sky.moon)*(.45 if source_mode else 1.)
	environment.volumetric_fog_albedo = Color("f7e1d3").lerp(Color("6b94ce"),sky.moon)
	shafts.update(sky,environment.volumetric_fog_enabled,source_mode,t)
	environment.fog_density = sky.density * .79
	environment.fog_light_energy = lerpf(.56,.393,sky.moon)
	environment.fog_depth_begin = focus + (1.22 if not overview else 2.5)
	environment.fog_depth_end = focus + (24. if not overview else 53.)
	environment.tonemap_exposure = sky.exposure
	lens.dof_blur_far_enabled = original_dof if original else dof
	lens.dof_blur_near_enabled = lens.dof_blur_far_enabled
	lens.dof_blur_near_distance = maxf(1.,focus - (2.04 if not overview else 16.))
	lens.dof_blur_near_transition = 8.4 if not overview else 25.
	lens.dof_blur_far_distance = focus + (2.25 if not overview else 14.)
	lens.dof_blur_far_transition = 15.4 if not overview else 35.
	lens.dof_blur_amount = .20 if not overview else .11
	if camera.get("gallery")=="jetty":
		lens.dof_blur_near_distance=focus-1.37
		lens.dof_blur_near_transition=5.27
		lens.dof_blur_far_transition=18.86
	masonry.set_shader_parameter("seconds",t)
	caster_material.set_shader_parameter("seconds",t)
	masonry.set_shader_parameter("warmth",lit)
	masonry.set_shader_parameter("traveler",foot)
	masonry.set_shader_parameter("observer",camera.position)
	for mat in houses:
		mat.set_shader_parameter("warmth",lit)
		mat.set_shader_parameter("traveler",foot)
		mat.set_shader_parameter("observer",camera.position)
	update_shadows(camera,overview)
	braziers.advance(t,lit)
	for i in base_power.size():
		var modulation := lit
		if flickers[i]==1: modulation *= braziers.illumination(lamps[i].position)
		if flickers[i]==2: modulation = .44+.56*sky.moon if not source_mode else lit
		lamps[i].visible = modulation>.001
		lamps[i].light_energy = base_power[i]*modulation
	carried.light_energy = braziers.lantern_gain(t)*lit
	carried.visible = lit>.03
