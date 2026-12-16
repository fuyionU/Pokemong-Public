## Developer capture hooks. With no command-line flag these are not loaded.
extends Node
const Rig = preload("res://system/camera_rig.gd")
const Nav = preload("res://map/walkways.gd")
var game:Node
var failures:=0
var injecting:=false

# Only developer captures install this driver. Do not let a desktop click
# or a real key change the actor or open a menu between scripted key taps.
func _ready():
	get_window().set_flag(Window.FLAG_NO_FOCUS,true)

func _input(event:InputEvent):
	if not injecting and (event is InputEventKey or event is InputEventMouseButton):
		get_viewport().set_input_as_handled()

func settled(n:int):
	for i in range(n): await RenderingServer.frame_post_draw

func save_shot(dest:String):
	var image:=get_viewport().get_texture().get_image()
	var err:=image.save_png(dest)
	if err!=OK: failures+=1
	print(dest.get_file()," ",image.get_size()," focus ",snappedf(game.camera.focus,.01)," ",error_string(err))

func stills(destination:String,list:PackedStringArray):
	var default_source:bool=game.lights.source_mode
	for key in list:
		var parts := key.split("-")
		var id := parts[0]
		game.clock.seek(float(parts[1]))
		game.seconds = float(parts[2]) if parts.size()>2 and parts[2].is_valid_float() else 13.5
		game.lights.dof="clear" not in parts
		game.lights.mist_enabled="dry" not in parts
		game.lights.lamps_enabled="moon" not in parts
		game.lights.set_source("source" in parts or (default_source and "classic" not in parts))
		game.hud.visible="hud" in parts
		game.hud.help="help" in parts
		game.hud.end_conversation()
		game.set_shot(id)
		if "follow" in parts:
			game.hud.shot=-1
			game.camera.follow(game.foot,0.,true)
		if "talk" in parts:
			game.talk()
			game.hud.chat.speech.reveal()
		game.update_scene()
		await settled(24 if get_viewport().use_taa else 6)
		save_shot(destination.path_join(key+".png"))

func record(destination:String, take:String, fps:int, sampling:int):
	# Save the actual scene framebuffer. Sampling every nth frame is used only
	# while checking sightlines, never for the final movies.
	var time_lapse:=take in ["cycle","station","town","mill","blender"]
	var duration:=24.
	game.hud.started=-10.
	game.hud.message_until=-10.
	game.clock.seek(4.75 if time_lapse else 21.5)
	game.clock.rate_index=2 if time_lapse else 0
	if time_lapse:
		game.set_shot("gate" if take=="cycle" else take)
		game.player.frame-=game.player.frame%3
		game.hud.shot=-1
	elif take=="north":
		duration=29.8
		game.begin_demo(Nav.NORTH,false)
	elif take=="south":
		duration=43.5
		game.begin_demo(Nav.SOUTH,false)
	else:
		game.reset_position()
	game.hud.started=-10.
	if not time_lapse: game.hud.clean=true
	game.update_scene()
	await settled(10)
	var end_frame:=-1
	var start:=Time.get_ticks_msec()
	var step:=1./float(fps)
	var count:=roundi(fps*duration)
	var moving_at:=roundi(fps*1.0)
	var stats:=FileAccess.open(destination.path_join("timeline.csv"),FileAccess.WRITE)
	stats.store_line("frame,hour,x,y,z,focus,waypoint,pose,speaker")
	for i in range(count):
		if not time_lapse and take=="walk" and i==moving_at: game.begin_demo()
		if i>0:
			game.clock.advance(step)
			if time_lapse or i<moving_at:
				game.seconds+=step
				game.update_scene()
			else: game.simulate(step)
		if not time_lapse and i>=moving_at and game.waypoint==-1 and end_frame<0:
			end_frame=i
		if i%sampling==0:
			await RenderingServer.frame_post_draw
			var frame:=get_viewport().get_texture().get_image()
			var path:=destination.path_join("frame%05d.png"%i)
			if frame.save_png(path)!=OK:
				push_error("Cannot save "+path)
				failures+=1
				break
		stats.store_line("%d,%.5f,%.4f,%.4f,%.4f,%.4f,%d,%d,%s"%[i,game.clock.hour,game.foot.x,game.foot.y,game.foot.z,game.camera.focus,game.waypoint,game.player.frame,game.hud.speaker])
		if i%(fps*4)==0: print(take," ",i,"/",count," ",game.foot," ",game.clock.label())
	stats.close()
	if not time_lapse:
		check(end_frame>=0,"walk ended")
		check(Nav.xz(game.foot).distance_to(game.route.back())<.01,"destination")
		if take=="walk": check(game.hud.speaker=="阿戴克","dialogue at station")
	else: check(game.clock.days==1,"one day")
	print(take," END at ",end_frame,"/",count,"  render ms ",Time.get_ticks_msec()-start)

func check(cond:bool,what:String) -> void:
	if not cond:
		push_error("FAIL "+what)
		failures+=1
	else: print("PASS ",what)

func tap(code:int):
	for state in [true,false]:
		var event:=InputEventKey.new()
		event.keycode=code
		event.physical_keycode=code
		event.pressed=state
		# The smoke run can be launched behind another macOS window. Deliver
		# each event to the scene's viewport without the OS input queue.
		# This still exercises GUI handling and _unhandled_key_input.
		injecting=true
		get_viewport().push_input(event, true)
		injecting=false
		await get_tree().process_frame
	game.update_scene()

func smoke():
	await settled(3)
	check(game.actors.size()==7 and game.lights.lamps.size()>=60,"map + actors")
	var reference:bool="blender" in OS.get_cmdline_user_args()
	check(game.lights.source_mode==reference and game.vignette.visible!=reference,"classic by default, Blender by request")
	check(game.hud.choosing and not game.player.visible,"select before entering")
	await tap(KEY_G)
	await tap(KEY_RIGHT)
	check(game.hud.choosing and game.waypoint<0 and game.hud.selection==1,"block shortcuts while choosing")
	await tap(KEY_4)
	check(game.hud.choosing and game.hud.selection==3,"fourth trainer selected before Enter")
	await tap(KEY_ENTER)
	check(game.player.key=="bianca" and game.player.nameplate=="白露" and game.player.visible,"confirm fixed trainer")
	await tap(KEY_P)
	check(game.clock.paused,"pause key")
	check(game.stage.props.wheel.position.is_equal_approx(Vector3(5.04,-.375,9.12)),"mill wheel axis clear of bank")
	var frame:=game.stage.town.get_node_or_null("MillFrame") as MeshInstance3D
	check(frame!=null,"fixed frame on mill race")
	if frame:
		var stationary:=frame.global_transform
		var rotor:MeshInstance3D=game.stage.props.wheel
		var initial:=rotor.global_transform
		game.simulate(1./30.)
		check(frame.global_transform==stationary and rotor.global_basis!=initial.basis and rotor.global_position==initial.origin,"only the wheel rotates about the fixed bearings")
	await source_checks()
	for i in 5:
		await tap(KEY_1+i)
		check(game.clock.phase==i,"time key "+str(i+1))
	await tap(KEY_P)
	await tap(KEY_T)
	check(not game.clock.paused and game.clock.rate_index==1,"time rate")
	await tap(KEY_C)
	await tap(KEY_L)
	await tap(KEY_M)
	check(game.lights.night>.9 and game.lights.lit==0., "night grade is stable with the lamps off")
	check(not game.lights.lens.dof_blur_far_enabled and game.lights.lit==0. and not game.lights.environment.fog_enabled,"independent lighting controls")
	await tap(KEY_C)
	await tap(KEY_L)
	await tap(KEY_M)
	await tap(KEY_F)
	check(game.camera.gallery=="gate","view mode")
	for i in game.hud.GALLERY.size(): await tap(KEY_RIGHT)
	check(game.camera.gallery=="gate","cycle viewpoints")
	await tap(KEY_ESCAPE)
	check(game.camera.gallery=="" and game.foot.is_equal_approx(Nav.SPAWN),"return to saved position")
	await tap(KEY_E)
	check(game.hud.speaker=="红豆杉博士" and "白露" in game.hud.chat.line,"same-level contact")
	game.simulate(.1)
	check(game.hud.chat.speech.reading and game.hud.chat.speech.visible_text.length()>1,"text reveal")
	await tap(KEY_SPACE)
	await tap(KEY_ENTER)
	check("研究所缺不缺人" in game.hud.chat.line,"Juniper brings up the lab")
	await tap(KEY_E)
	await tap(KEY_RIGHT)
	await tap(KEY_SPACE)
	check("研究所几点关门" in game.hud.chat.line,"second topic")
	await tap(KEY_E)
	await tap(KEY_ENTER)
	check(game.hud.chat.options.is_empty() and "末班车" in game.hud.chat.line,"follow-up answer")
	await tap(KEY_E)
	await tap(KEY_SPACE)
	check(game.hud.speaker=="","end conversation")
	for i in range(15): game.simulate(1./60.,Vector2.RIGHT)
	check(game.foot.x>Nav.SPAWN.x+.4 and game.player.frame>=9,"walk + animation")
	await tap(KEY_R)
	check(game.foot.is_equal_approx(Nav.SPAWN),"reset")
	for pair in [["main",Nav.MAIN],["north",Nav.NORTH],["south",Nav.SOUTH]]:
		var points:Array=pair[1]
		await tap({"main":KEY_G,"north":KEY_N,"south":KEY_B}[pair[0]])
		var n:=0
		while game.waypoint>=0 and n<60*50:
			game.simulate(1./60.)
			n+=1
		check(n>10 and Nav.xz(game.foot).distance_to(points.back())<.02,pair[0]+" walk through scene")
		if pair[0]=="main":
			check(game.hud.speaker=="阿戴克","arrive and talk")
			await tap(KEY_SPACE)
			await tap(KEY_E)
			check("馆主" in game.hud.chat.line,"Alder brings up the journey")
			for i in 2:
				await tap(KEY_SPACE)
				await tap(KEY_E)
			check("门口" in game.hud.chat.line and game.hud.chat.options.is_empty(),"finish station branch")
			await tap(KEY_SPACE)
			await tap(KEY_E)
			await tap(KEY_E)
			check(game.hud.speaker=="阿戴克" and "第一扇门" in game.hud.chat.line,"remember station conversation")
			await tap(KEY_ESCAPE)
	await tap(KEY_H)
	check(game.hud.clean,"hide UI")
	await tap(KEY_I)
	check(game.hud.help,"open help")
	await tap(KEY_ESCAPE)
	check(not game.hud.help,"close help")
	await settled(3)
	# Let the mixer release active voices before ending this automated run.
	game.sound.queue_free()
	await get_tree().create_timer(.2).timeout
	print("SCENE SMOKE FAILED ",failures)

func source_checks():
	var aa:=[get_viewport().use_taa,get_viewport().screen_space_aa,get_viewport().msaa_3d]
	var state:bool=game.lights.source_mode
	var p:Vector3=game.foot
	if not state: await tap(KEY_V)
	await tap(KEY_4)
	await tap(KEY_0)
	var l=game.lights
	var cam=game.camera
	var packed:Dictionary=game.stage.town.get_meta("blender")
	check(cam.gallery=="blender" and game.foot==p,"source view and position")
	check(aa==[get_viewport().use_taa,get_viewport().screen_space_aa,get_viewport().msaa_3d],"overview keeps selected AA")
	check(l.environment.tonemap_mode==Environment.TONE_MAPPER_AGX and not game.vignette.visible,"AgX output")
	check(not l.environment.fog_enabled and not l.lens.dof_blur_far_enabled,"source camera defaults")
	check(l.props.size()==13 and l.houses.size()==17 and l.base_power.size()==73,"physical lights, braziers and facades")
	check(l.shadowed.size()==73 and l.key.directional_shadow_max_distance>=180.,"full town shadows in original view")
	check(get_viewport().positional_shadow_atlas_size>=8192,"high resolution shadow atlas")
	check(l.masonry.get_shader_parameter("source_material") and l.houses[0].get_shader_parameter("source_material"),"source material profile")
	if game.stage.town.has_node("MillFrame") or packed.sha256 in ["ab277fb4c166adc7522aa6416b92368e6086d3e4896e71ad359b8d02cd9463b5",
			"5734a94fcbc89395c5ad1117abc17ec8a9380c2f9f65d328709db7f746b3d31b",
			"d0261630e87367cf05ce017748b1754264f53a9920fc13fdb2da0ccf9dcc3d9e",
			"576485fef9727018099402d69bdad9d57f4bf6e08c8f1d866e1dfc2ea716c557"]:
		# Screen coordinates from Blender's world_to_camera_view, not a Godot readback.
		var size:=get_viewport().get_visible_rect().size
		for row in [[Vector3(-23,0,12),Vector2(263.423,514.292)], [Vector3(0,4.8,-6),Vector2(642.951,309.759)],
				[Vector3(17.35,7.89,-7.57),Vector2(893.071,264.233)], [Vector3(0,0,14),Vector2(632.036,542.422)],
				[Vector3(12,8,-17),Vector2(808.028,202.444)]]:
			var pixel:Vector2=cam.unproject_position(row[0])*Vector2(1280.,720.)/size
			check(pixel.distance_to(row[1])<.01,"source projection "+str(row[0]))
		check(l.key.basis.z.distance_to(Vector3(.534691,.700629,-.472466))<.001,"night key direction")
	await tap(KEY_C)
	await tap(KEY_M)
	check(l.environment.fog_enabled and l.lens.dof_blur_far_enabled,"independent overview overrides")
	await tap(KEY_M)
	await tap(KEY_C)
	var moon:Basis=l.key.basis
	var depth:Array=l.lamps.map(func(light):return [light.position,light.omni_range,light.omni_attenuation,light.shadow_blur,light.shadow_enabled])
	await tap(KEY_V)
	check(not l.source_mode and game.vignette.visible and l.environment.tonemap_mode==Environment.TONE_MAPPER_ACES,"classic lighting")
	check(l.environment.glow_enabled and is_equal_approx(l.environment.glow_intensity,.427) and not l.masonry.get_shader_parameter("source_material"),"classic bloom, lens and materials")
	check(l.shadowed.size()==73 and l.key.directional_shadow_max_distance>=180.,"full town shadows in classic view")
	check(l.key.basis.is_equal_approx(moon) and depth==l.lamps.map(func(light):return [light.position,light.omni_range,light.omni_attenuation,light.shadow_blur,light.shadow_enabled]),"same key and lamp shadow geometry in both grades")
	check(cam.gallery=="blender" and game.foot==p and game.clock.label()=="19:30","lighting change preserves time, view and position")
	await tap(KEY_V)
	check(l.base_power.size()==73 and l.lamps.size()==73,"no duplicate fill light")
	await tap(KEY_0)
	check(cam.gallery=="" and game.foot==p,"restore moving camera")
	check(aa==[get_viewport().use_taa,get_viewport().screen_space_aa,get_viewport().msaa_3d],"moving camera keeps selected AA")
	check(l.environment.fog_enabled and l.lens.dof_blur_far_enabled,"no leakage to walking settings")
	await tap(KEY_2)
	check(l.lit==0. and game.stage.props.lantern.visible and not l.carried.visible and not l.props[0].visible,"daytime transition")
	check(not l.braziers.embers.visible,"daylight cinders extinguished")
	await tap(KEY_5)
	check(l.lit>.99 and game.stage.props.lantern.visible and l.carried.visible and l.props[0].visible,"nighttime transition")
	check(l.shadowed.size()>5 and l.shadowed.size()<l.base_power.size(),"visible streets covered, distant lamps culled")
	var fx=l.braziers
	check(fx.index.size()==13 and fx.embers.visible and fx.flow.get_shader_parameter("eddies") is Texture3D,"13 live fire volumes")
	var sockets:Array=l.props.map(func(b):return b.transform)
	var focused:=true
	var independent:=false
	for frame in 120:
		fx.advance(frame/60.,1.)
		for i in l.props.size():
			focused=focused and l.props[i].transform==sockets[i]
		independent=independent or absf(fx.gains[6]-fx.gains[7])>.04
	check(focused,"all flame roots fixed for 120 samples")
	check(independent,"independent flicker at the two bridge bowls")
	var bound:=0
	for i in l.base_power.size():
		if l.flickers[i]==1 and fx.index.has(fx.key_at(l.lamps[i].position)) and l.lamps[i].light_size>0.: bound+=1
	check(bound==13,"soft light and visible flame share their socket")
	fx.advance(game.seconds,l.lit)
	if not state: await tap(KEY_V)

func performance(count:int):
	game.hud.visible=false
	game.clock.seek(22.)
	game.begin_demo()
	await settled(30)
	var ticks:Array[float]=[]
	var last:=Time.get_ticks_usec()
	var start:=last
	var peak:=0.
	for i in range(count):
		game.simulate(22./count)
		await RenderingServer.frame_post_draw
		var now:=Time.get_ticks_usec()
		ticks.append((now-last)/1000.)
		peak=maxf(peak,Performance.get_monitor(Performance.RENDER_TOTAL_DRAW_CALLS_IN_FRAME))
		last=now
	ticks.sort()
	print("FRAME CHECK n=",count," fps=",snappedf(1000000.*count/(last-start),.01)," median ms=",ticks[count/2]," p95 ms=",ticks[int(count*.95)]," peak draws=",peak," video MiB=",int(Performance.get_monitor(Performance.RENDER_VIDEO_MEM_USED)/1048576.))

func run(node:Node,args:PackedStringArray):
	game=node
	match args[0]:
		"stills": await stills(args[1],args[2].split(","))
		"record": await record(args[1],args[2],int(args[3]),int(args[4]))
		"smoke": await smoke()
		"performance": await performance(int(args[1]))
	get_tree().quit(0 if not failures else 1)
