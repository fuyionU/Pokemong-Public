## Drive the actual rig and resolve light volumes against the current camera.
## Run with --headless --path godot --script res://tests/verify_shadows.gd
extends SceneTree

const Nav=preload("res://map/walkways.gd")
const Rig=preload("res://system/camera_rig.gd")
const Game=preload("res://main.gd")
var game:Game
var checks:=0
var failures:=0
var views:=0
var lit_volumes:=0
var offscreen_centres:=0
var missed:=0
var late:=0
var retired:=0
var prepared:=0
var previous:=PackedByteArray()

func _initialize() -> void:
	call_deferred("run")

func expect(value:bool,message:String) -> void:
	checks+=1
	if not value:
		push_error(message)
		failures+=1

# Check every influence sphere, independently of the light list selected by
# the game. A centre offscreen can still illuminate a visible patch of ground.
func sample(cut:=false) -> void:
	views+=1
	var cam:=game.camera
	var lights:=game.lights
	var planes:=cam.get_frustum()
	var size:=lights.base_power.size()
	if cut:previous.resize(size)
	for i in size:
		var lamp:=lights.lamps[i]
		var separation:=-INF
		for p in planes:
			separation=maxf(separation,p.distance_to(lamp.global_position))
		if separation<=lamp.omni_range:
			lit_volumes+=1
			if separation>0:offscreen_centres+=1
			if not lamp.shadow_enabled:missed+=1
			if not cut and previous[i]==0:late+=1
		elif not lamp.shadow_enabled:
			retired+=1
		elif not cut and previous[i]==0 and separation>lamp.omni_range+lights.ENTER_MARGIN:
			prepared+=1
		previous[i]=int(lamp.shadow_enabled)

func walk(points:Array) -> void:
	game.begin_demo(points,false)
	game.update_scene()
	sample(true)
	var speed:=0.
	for i in 1600:
		game.simulate(1./30.)
		sample()
		speed=maxf(speed,game.camera.travel.length())
		if game.waypoint<0:break
	expect(game.waypoint<0 and Nav.xz(game.foot).distance_to(points.back())<.01,"walk destination")
	expect(speed>=3.1,"automatic route drives prediction")

func sprint() -> void:
	game.reset_position()
	game.foot=Nav.support(Vector2(-4.,-6.))
	game.camera.follow(game.foot,0.,true)
	game.update_scene()
	sample(true)
	var shafts:=game.lights.shafts
	var fixed:=shafts.global_transform
	var axis:Vector2=shafts.mist.get_shader_parameter("slope")
	var centre:=shafts.to_global(Vector3(1.6,4.8,-5.2)+Vector3(axis.x,1.,axis.y)*3.)
	var first:=game.camera.unproject_position(centre)
	var distances:=[]
	for fast in [false,true]:
		for i in 20:
			game.simulate(1./30.,Vector2.RIGHT,fast)
			sample()
		distances.append(game.camera.travel.length()*game.lights.LOOK_AHEAD)
	expect(distances[1]>distances[0] and distances[0]>1.,"sprinting reaches farther than walking")
	var moved:=game.camera.unproject_position(centre)
	expect(shafts.global_transform==fixed and moved.x<first.x-100.,"camera passes a fixed shaft on the bridge")
	for i in 34:
		game.simulate(1./30.,Vector2.LEFT,true)
		sample()
	expect(game.camera.travel.x < -5.,"prediction reverses after a turn")
	expect(game.camera.unproject_position(centre).x>moved.x+100.,"shaft scrolls back on reversal")
	for i in 18:
		game.simulate(1./30.)
		sample()
	expect(game.camera.travel.is_zero_approx(),"prediction stops at rest")
	game.reset_position()
	game.update_scene()
	sample(true)
	expect(game.camera.travel.is_zero_approx(),"cuts never extrapolate a teleport")

func run() -> void:
	game=load("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	game.enter_lobby()
	game.clock.seek(23.15)
	var l:=game.lights
	var key:=l.key
	var shafts:=l.shafts
	expect(shafts.multimesh.instance_count==shafts.OPENINGS.size()*shafts.RAYS.size(),"complete light clusters")
	l.toggle_mist(false)
	game.update_scene()
	expect(not shafts.visible,"clear air removes beams")
	l.toggle_mist(false)
	game.clock.seek(12.)
	game.update_scene()
	var noon:Color=shafts.mist.get_shader_parameter("tint")
	game.clock.seek(23.15)
	game.update_scene()
	var moon:Color=shafts.mist.get_shader_parameter("tint")
	expect(shafts.visible and noon.r>noon.b and moon.b>moon.r,"warm sun and cool moonlight")
	expect(not l.source_mode and game.vignette.visible,"classic grade starts active")
	expect(key.light_angular_distance==0. and key.shadow_blur>=1.5,"constant sun shadow filter")
	expect(ProjectSettings.get_setting("rendering/lights_and_shadows/directional_shadow/soft_shadow_filter_quality")>=4,"high quality sun filter")
	for hr in [3.+41./60.,12.55,19.5]:
		game.clock.seek(hr)
		l.set_source(true)
		game.update_scene()
		var axis:Vector3=key.global_basis.z
		var list:Array=l.lamps.map(func(o):return [o.position,o.omni_range,o.omni_attenuation,o.light_size,o.shadow_blur])
		l.set_source(false)
		game.update_scene()
		expect(key.global_basis.z.is_equal_approx(axis),"shared solar and lunar path at "+game.clock.label())
		expect(list==l.lamps.map(func(o):return [o.position,o.omni_range,o.omni_attenuation,o.light_size,o.shadow_blur]),"unchanged light geometry at "+game.clock.label())
	game.clock.seek(23.15)
	var atlas:=root.positional_shadow_atlas_size
	var resolution:=atlas/16
	for i in 4:
		expect(root.get_positional_shadow_atlas_quadrant_subdiv(i)==Viewport.SHADOW_ATLAS_QUADRANT_SUBDIV_64,"uniform shadow tile size")
	expect(resolution>=512 and 4*64>=2*(l.lamps.size()+1),"atlas resolution and capacity")
	expect(key.shadow_enabled and key.directional_shadow_mode==DirectionalLight3D.SHADOW_PARALLEL_4_SPLITS and key.directional_shadow_blend_splits,"continuous cascades")
	expect(l.carried.shadow_enabled,"portable lantern shadows")
	var hearths:=0
	for i in l.lamps.size():
		var lamp:=l.lamps[i]
		var hearth:int=l.braziers.index.get(l.braziers.key_at(lamp.position),-1)
		if l.flickers[i]==1:
			hearths+=1
			var scale_factor:float=l.props[hearth].get_meta("brazier_scale") if hearth>=0 else 0.
			expect(hearth>=0 and is_equal_approx(lamp.light_size,.155*scale_factor),"soft fire source "+str(i))
		else:
			expect(is_zero_approx(lamp.light_size),"other lights keep their point source "+str(i))
	expect(hearths==13 and hearths==l.props.size(),"all brazier lights accounted for")
	var wrong:=0
	for piece in game.stage.town.get_children():
		if piece.is_in_group("braziers") or piece.name=="Lantern":continue
		if piece.is_in_group("facades"):
			if piece.cast_shadow==GeometryInstance3D.SHADOW_CASTING_SETTING_OFF:wrong+=1
			continue
		var depth:=piece.get_node_or_null("Shadow") as MeshInstance3D
		if not depth or depth.mesh!=piece.mesh or depth.cast_shadow!=GeometryInstance3D.SHADOW_CASTING_SETTING_SHADOWS_ONLY:
			wrong+=1
	expect(wrong==0,"all opaque pieces share their full-resolution geometry")
	for source in [true,false]:
		l.set_source(source)
		for id in Rig.GALLERY:
			game.set_shot(id)
			game.update_scene()
			sample(true)
			expect(shafts.visible!=game.camera.is_overview(),"street-level shafts only: "+id)
			var range_m:=key.directional_shadow_max_distance*key.directional_shadow_fade_start
			expect(range_m>(171. if game.camera.is_overview() else 117.),"directional coverage "+id)
			if game.camera.is_overview():
				expect(l.shadowed.size()==l.base_power.size(),"whole town casts "+id)
		game.leave_shot()
		for path in [Nav.MAIN,Nav.NORTH,Nav.SOUTH]:
			walk(path)
		sprint()
	expect(lit_volumes>0 and missed==0,"all visible light volumes cast shadows")
	expect(late==0,"moving light volumes are prepared before their first visible frame")
	expect(offscreen_centres>0,"lights beyond the screen edge included")
	expect(retired>0 and prepared>0,"offscreen retirement and advance activation")
	print("SHADOW views ",views," visible volumes ",lit_volumes," offscreen centres ",offscreen_centres," missing ",missed," late ",late," ahead ",prepared," off ",retired," tile ",resolution)
	print("SHADOW CHECKS ",checks," FAILED ",failures)
	quit(1 if failures else 0)
