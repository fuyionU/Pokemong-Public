@tool
## The clock, train, millwheel, river and wind are real 3D objects.
extends Node3D

const WATER_Y := -2.57
const Lantern = preload("res://map/lantern.gd")
var river := ShaderMaterial.new()
const Reflection = preload("res://map/river_reflection.gd")
var reflection:Reflection
var motes := ShaderMaterial.new()
var hour_hand: Node3D
var minute_hand: Node3D
const Motion = preload("res://map/train_motion.gd")
var rail:Motion
var last_tick:=0.
var wheel: MeshInstance3D
var lantern: MeshInstance3D
var lamp_paint: StandardMaterial3D
var hub:=Vector3(17.35,7.889,-7.33)

func hand(length:float,thick:float,forward:float) -> Node3D:
	var pivot:=Node3D.new()
	add_child(pivot)
	pivot.position=hub+Vector3.BACK*forward
	var bar:=MeshInstance3D.new()
	var box:=BoxMesh.new()
	box.size=Vector3(thick,length,.037)
	var paint:=StandardMaterial3D.new()
	paint.albedo_color=Color("1a1123")
	paint.shading_mode=BaseMaterial3D.SHADING_MODE_UNSHADED
	box.material=paint
	bar.mesh=box
	bar.position.y=length*.39
	bar.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	pivot.add_child(bar)
	return pivot

func build(town:Node3D) -> void:
	rail=Motion.new(town,self)
	for side in [-1,1]:
		var board:=Label3D.new()
		board.font=preload("res://art/fonts/fusion-pixel-12px-monospaced-zh_hans.ttf")
		board.text="星 涧 驿" if side<0 else "星弧竞技场 →"
		board.font_size=48
		board.pixel_size=.0085 if side<0 else .0073
		board.outline_size=0
		board.modulate=Color("ffe5a2")
		board.texture_filter=BaseMaterial3D.TEXTURE_FILTER_NEAREST
		board.position=Vector3(side*3.66,11.71,-18.215)
		add_child(board)
	wheel=town.get_node("Wheel")
	lantern=town.get_node("Lantern")
	lamp_paint=Lantern.build(lantern)
	hour_hand=hand(.33,.072,.009)
	minute_hand=hand(.463,.047,.054)
	var water := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size=Vector2(26.,85.)
	plane.subdivide_width=58
	plane.subdivide_depth=219
	water.mesh=plane
	water.position.y=WATER_Y
	water.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	river.shader=preload("res://materials/brook.gdshader")
	water.material_override=river
	add_child(water)
	if DisplayServer.get_name()!="headless":
		# Tileable slopes at three scales share a single mip chain.
		var noise:=FastNoiseLite.new()
		noise.seed=7919
		noise.frequency=.049
		noise.fractal_octaves=3
		noise.fractal_gain=.31
		var slopes:=noise.get_seamless_image(256,256,false,false,.25)
		slopes.bump_map_to_normal_map(3.)
		slopes.generate_mipmaps()
		river.set_shader_parameter("slopes",ImageTexture.create_from_image(slopes))
		reflection=Reflection.new()
		add_child(reflection)
		reflection.build(town,rail,river,WATER_Y)
	add_motes()

func update(t:float,hour:float,night:float,passenger:bool):
	motes.set_shader_parameter("seconds",t)
	motes.set_shader_parameter("dimmer",night)
	hour_hand.rotation.z=-TAU*hour/12.
	minute_hand.rotation.z=-TAU*fposmod(hour,1.)
	river.set_shader_parameter("night",night)
	river.set_shader_parameter("seconds",t)
	if Engine.is_editor_hint():rail.preview(t)
	else:rail.service(maxf(0.,t-last_tick),passenger)
	last_tick=t
	wheel.rotation.z=t*.51
	# The 24 blades pass the water once each per revolution.
	river.set_shader_parameter("mill",Vector3(wheel.position.x,wheel.position.z,24.*wheel.rotation.z))

func carry(grip:Vector3,pose:Basis,lit:float) -> void:
	# Use the same pixel axes as the sleeves, even on angled staircases.
	lantern.global_transform=Transform3D(pose,grip-pose*Lantern.GRIP)
	lamp_paint.emission_energy_multiplier=lit*5.

func add_motes():
	var dust:=MultiMeshInstance3D.new()
	dust.name="RiverMotes"
	var mesh:=MultiMesh.new()
	mesh.transform_format=MultiMesh.TRANSFORM_3D
	mesh.use_custom_data=true
	var mote:=QuadMesh.new()
	mote.size=Vector2.ONE
	motes.shader=preload("res://materials/motes.gdshader")
	mote.material=motes
	mesh.mesh=mote
	var zones:=[Vector3(-21,1.75,12),Vector3(-12,3.4,2),Vector3(0,6.87,-6),
		Vector3(18.,6.4,-6),Vector3(0,1.98,12),Vector3(1.,2.72,5),
		Vector3(0.,9.78,-16.),Vector3(14.,2.16,11.)]
	mesh.instance_count=zones.size()*34
	var rng:=RandomNumberGenerator.new()
	rng.seed=81605
	for i in mesh.instance_count:
		var p:Vector3=zones[i%zones.size()]+Vector3(rng.randf_range(-8.9,8.9),rng.randf_range(-1.02,4.18),rng.randf_range(-5.9,5.9))
		mesh.set_instance_transform(i,Transform3D(Basis.IDENTITY,p))
		mesh.set_instance_custom_data(i,Color(rng.randf(),rng.randf(),rng.randf(),rng.randf()))
	dust.multimesh=mesh
	dust.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(dust)
