## The town is available offline, with optional TCP lobbies.
extends Node3D
const Clock = preload("res://system/day_cycle.gd")
const Stage = preload("res://system/stage.gd")
const Rig = preload("res://system/camera_rig.gd")
const Resident = preload("res://actors/resident.gd")
const Cast = preload("res://actors/cast.gd")
const Nav = preload("res://map/walkways.gd")
const HUD = preload("res://system/interface.gd")

@onready var stage:Stage = $Stage
@onready var actors:=stage.actors
@onready var player:=stage.player
@onready var clock:=stage.clock
@onready var camera:=stage.camera
@onready var lights:=stage.lights
const Title = preload("res://title/title.gd")
@export var show_title := false
var title:Title
const Departure=preload("res://system/departure.gd")
var departure:Departure
var lens := ShaderMaterial.new()
var hud := HUD.new()
var saves:=preload("res://system/save_store.gd").new()
var antialiasing:=preload("res://system/antialiasing.gd").new()
var sound:=preload("res://system/sound.gd").new()
var online:=preload("res://system/online.gd").new()
var journey:=preload("res://system/journey.gd").new()
var foot:Vector3 = Nav.SPAWN
var seconds := 0.
var capturing := false
var nearby: Resident
var remembered := Vector3.ZERO
var last_frame := 3
var velocity := Vector2.ZERO
var route := []
var directions:=preload("res://map/station_route.gd").new()
var waypoint := -1
var auto_speak := false
var station_walk:=false
var blocked_time:=0.
var scene_ready := false
var vignette:=ColorRect.new()
var fullscreen:=false:
	get:
		# The OS can also change the window mode without going through the menu.
		if DisplayServer.get_name()=="headless":return fullscreen
		return get_window().mode in [Window.MODE_FULLSCREEN,Window.MODE_EXCLUSIVE_FULLSCREEN]
var windowed_mode:=Window.MODE_WINDOWED

func set_fullscreen(enabled:bool) -> void:
	if enabled==fullscreen:return
	if DisplayServer.get_name()=="headless":
		fullscreen=enabled
		return
	var window:=get_window()
	if enabled:
		windowed_mode=Window.MODE_MAXIMIZED if window.mode==Window.MODE_MAXIMIZED else Window.MODE_WINDOWED
		# Windows uses borderless fullscreen and keeps the desktop resolution.
		window.mode=Window.MODE_FULLSCREEN
	else:
		window.mode=windowed_mode

func _ready():
	vignette.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	vignette.mouse_filter=Control.MOUSE_FILTER_IGNORE
	lens.shader=preload("res://materials/lens.gdshader")
	vignette.material=lens
	add_child(vignette)
	add_child(hud)
	hud.init(clock)
	online.setup(self)
	add_child(journey)
	add_child(sound)
	player.visible=false
	camera.pose("town")
	scene_ready=true
	var args := OS.get_cmdline_user_args()
	var review:bool=not args.is_empty() and args[0] in ["stills","record","smoke","performance"]
	# Scripted checks and review recordings never touch a player's profile.
	if not saves.directory.is_empty() or (get_tree().current_scene==self and not review and not OS.get_cmdline_args().has("--script")):
		saves.start(self)
	else:antialiasing.restore(get_viewport())
	if "classic" in args: lights.set_source(false)
	if "blender" in args: lights.set_source(true)
	update_scene()
	# Direct play can skip the title, but still uses the same trainer entrance.
	if not review and (show_title or saves.active):
		departure=Departure.new()
		departure.setup(self)
		if show_title:open_title()
	if review:
		capturing=true
		if args[0]!="smoke":
			enter_lobby()
			set_process_unhandled_key_input(false)
			set_process_unhandled_input(false)
		var driver:=Node.new()
		driver.set_script(load("res://tests/review_driver.gd"))
		add_child(driver)
		driver.call_deferred("run",self,args)

func open_title() -> void:
	# Running starbrook.tscn directly skips the title at startup.
	if not title:
		title=Title.new()
		add_child(title)
		move_child(title,hud.get_index())
	title.open()

func return_to_title() -> void:
	saves.save()
	online.disconnect_room()
	reset_position()
	player.hide()
	hud.trainer=""
	hud.menu.focus=0
	hud.message_until=0.
	clock.last_tick_usec=-1
	camera.pose("town")
	update_scene()
	sound.play_title()
	open_title()

func quit_game() -> void:
	# Run _exit_tree (including the final save), then let the mixer release playing streams.
	var tree:=get_tree()
	queue_free()
	tree.create_timer(.25).timeout.connect(tree.quit)

func enter_lobby() -> void:
	if not hud.choosing or (title and title.visible): return
	sound.one("dp_decide")
	player.choose_trainer(Cast.PLAYERS.keys()[hud.selection])
	hud.trainer=player.key
	saves.select_trainer(player.key)
	if departure:
		departure.begin()
		return
	hud.started=seconds
	player.visible=true
	camera.follow(foot,0.,true)
	clock.realtime(Time.get_ticks_usec())
	update_scene()
	saves.save()

func update_scene():
	stage.draw_frame(foot,seconds)
	if departure and not departure.playing:departure.shop.swing(0.,lights.lit)
	vignette.visible=not lights.source_mode
	hud.source_lighting=lights.source_mode
	lens.set_shader_parameter("night",lights.night)
	nearby=null if hud.choosing else interlocutor()
	hud.seconds=seconds
	hud.nearby=nearby.nameplate if nearby else ""
	hud.walking=waypoint>=0
	hud.station=Nav.can_board(foot) and online.boarding and online.zone==0
	hud.waiting=journey.mode==journey.Mode.WAIT
	if hud.station and not journey.busy:
		hud.nearby="登车  ·  星弧竞技场"
		hud.anchor=camera.unproject_position(Vector3(0.,11.9,-22.3))
	elif nearby: hud.anchor=camera.unproject_position(nearby.position+Vector3.UP*1.72)
	hud.queue_redraw()

func interlocutor() -> Resident:
	var closest:Resident
	var best:=INF
	for other in actors:
		if other==player: continue
		var d:=other.position.distance_to(foot)
		if d<best and Nav.sightline(foot,other.position):
			closest=other
			best=d
	return closest

func talk():
	if hud.choosing or hud.menu.visible: return
	if hud.speaker!="":
		if hud.chat.speech.reveal():return
		sound.one("dp_button3" if hud.chat.options.is_empty() else "dp_decide")
		if hud.chat.options.is_empty(): hud.end_conversation()
		else: hud.chat.advance()
		return
	if Nav.can_board(foot):
		if online.boarding:journey.begin()
		return
	var target:=interlocutor()
	if target==null: return
	stop_demo()
	velocity=Vector2.ZERO
	var heading:=Nav.xz(target.position-foot).normalized()
	player.walk(0.,heading)
	target.face_visitor(-heading)
	hud.contact=target
	hud.chat.begin(target.key,player.key)
	sound.one("se_confirm")

func set_shot(id:String) -> void:
	if hud.shot<0:
		remembered=foot
		last_frame=player.frame
	hud.shot=HUD.GALLERY.find(id)
	camera.pose(id)
	foot=Rig.SHOTS[id][0] if id!="blender" else remembered
	player.frame=Rig.SHOTS[id][4] if id!="blender" else last_frame
	player.stride=0.
	player.step_lag=0.
	velocity=Vector2.ZERO

func leave_shot():
	if hud.shot<0: return
	hud.shot=-1
	foot=remembered
	player.frame=last_frame
	camera.follow(foot,0.,true)

func reset_position():
	stop_demo()
	leave_shot()
	foot=Nav.SPAWN
	player.walk(0.,Vector2.DOWN)
	camera.follow(foot,0.,true)
	hud.end_conversation()
	hud.help=false

func begin_demo(points:Array=Nav.MAIN, should_talk:=true):
	reset_position()
	foot=Nav.support(points[0])
	player.walk(0.,(points[1]-points[0]).normalized())
	camera.follow(foot,0.,true)
	route=points
	waypoint=1
	auto_speak=should_talk
	hud.message_until=0.

func head_to_station() -> void:
	leave_shot()
	stop_demo()
	if Nav.can_board(foot):return
	route=directions.plan(foot)
	if route.is_empty():
		hud.say("请移到道路中央，再按 J 前往站台")
		return
	station_walk=true
	if online.connected and online.riders.size()>1:
		# Walk past the stair posts before turning. Spread J arrivals across
		# the landing instead of giving all four clients the same destination.
		route=route.duplicate()
		route.append(online.Boarding.CENTRE)
		var end:=online.Boarding.landing([3,2,1,0][online.me])
		if end!=online.Boarding.CENTRE:route.append(end)
	hud.message_until=0.
	waypoint=1

func stop_demo():
	station_walk=false
	blocked_time=0.
	waypoint=-1
	auto_speak=false
	player.step_lag=0.
	velocity=Vector2.ZERO
	player.walk(0.,Vector2.ZERO)

func _unhandled_input(event:InputEvent) -> void:
	if not scene_ready:return
	if event is InputEventKey and event.pressed and not event.echo and event.keycode==KEY_F8:
		sound.toggle()
		saves.save()
		hud.say("游戏静音 · F8 恢复" if sound.muted else "游戏声音已开启")
		get_viewport().set_input_as_handled()
		return
	if departure and departure.playing:
		if event is InputEventKey and event.pressed and not event.echo and event.keycode in [KEY_ESCAPE,KEY_ENTER,KEY_KP_ENTER,KEY_SPACE] and departure.elapsed>.4:
			departure.finish()
		get_viewport().set_input_as_handled()
		return
	if online.dialog:
		online.handle(event)
		get_viewport().set_input_as_handled()
		return
	if journey.busy:
		journey.handle(event)
		get_viewport().set_input_as_handled()
		return
	if not event is InputEventMouseButton or not event.pressed:return
	if hud.help:
		if event.button_index==MOUSE_BUTTON_LEFT and HUD.HELP_BACK.has_point(event.position):hud.help=false
		return
	if hud.menu.visible:
		match event.button_index:
			MOUSE_BUTTON_LEFT:hud.menu.click(self,event.position)
			MOUSE_BUTTON_RIGHT:hud.menu.back(self)
			MOUSE_BUTTON_WHEEL_UP:hud.menu.step_by(-1)
			MOUSE_BUTTON_WHEEL_DOWN:hud.menu.step_by(1)
		return
	if event.button_index!=MOUSE_BUTTON_LEFT: return
	var point:Vector2=event.position
	if hud.choosing:
		for i in Cast.PLAYERS.size():
			if hud.card_rect(i).has_point(point):
				hud.selection=i
				return
		if HUD.CONFIRM.has_point(point): enter_lobby()
	elif hud.speaker!="":
		if HUD.EXIT_CHAT.has_point(point):
			sound.one("dp_button3")
			hud.end_conversation()
			return
		for i in hud.chat.options.size():
			if hud.response_rect(i).has_point(point):
				hud.chat.selected=i
				talk() # The first press during playback only reveals the line.
				return
		if HUD.DIALOGUE.has_point(point) or HUD.REPLIES.has_point(point):
			if hud.chat.options.is_empty():talk()
			else:hud.chat.speech.reveal()
	elif not hud.clean and hud.shot<0 and online.BTN.has_point(point):online.toggle()
	elif not hud.clean and hud.shot<0 and waypoint<0 and HUD.MENU_BTN.has_point(point) and hud.message_until<=seconds:
		hud.menu.open(self)
	elif (nearby or hud.station) and hud.shot<0 and not hud.clean and waypoint<0 and hud.prompt_rect().has_point(point):
		talk()

func _unhandled_key_input(event:InputEvent) -> void:
	if online.dialog or (departure and departure.playing):return
	if not scene_ready or journey.busy or not event is InputEventKey or not event.pressed or event.echo: return
	if event.ctrl_pressed or event.meta_pressed or event.alt_pressed: return
	var key:int=event.keycode
	var confirm:=key in [KEY_SPACE,KEY_ENTER,KEY_KP_ENTER,KEY_E]
	var direction:=0
	if key in [KEY_LEFT,KEY_A,KEY_UP,KEY_W]: direction=-1
	if key in [KEY_RIGHT,KEY_D,KEY_DOWN,KEY_S]: direction=1
	if hud.choosing:
		if key==KEY_ESCAPE and title:
			sound.one("dp_button3")
			title.open()
		elif confirm: enter_lobby()
		elif key>=KEY_1 and key<=KEY_4: hud.selection=key-KEY_1
		elif direction: hud.selection=posmod(hud.selection+direction,Cast.PLAYERS.size())
		return
	var original_view:=lights.source_mode and camera.gallery=="blender"
	if key in [KEY_F1, KEY_I]:
		hud.help=not hud.help
		return
	if hud.help:
		if key==KEY_ESCAPE: hud.help=false
		return
	if hud.menu.visible:
		hud.menu.key(self,key,direction,confirm)
		return
	if hud.speaker!="":
		if key==KEY_ESCAPE:
			sound.one("dp_button3")
			hud.end_conversation()
		elif confirm: talk()
		elif direction and not hud.chat.options.is_empty():
			hud.chat.selected=posmod(hud.chat.selected+direction,hud.chat.options.size())
		return
	if key>=KEY_1 and key<=KEY_5:
		clock.seek(Clock.PRESETS[key-KEY_1])
		saves.save()
		sound.day_set=false
		return
	match key:
		KEY_ESCAPE:
			if hud.shot>=0: leave_shot()
			elif waypoint>=0: stop_demo()
			else:
				hud.clean=false
				hud.menu.open(self)
		KEY_O:
			if hud.shot<0:online.toggle()
		KEY_H: hud.clean=not hud.clean
		KEY_R: reset_position()
		KEY_E,KEY_SPACE,KEY_ENTER,KEY_KP_ENTER:
			if hud.shot<0: talk()
		KEY_P: clock.paused=not clock.paused
		KEY_T:
			clock.rate_index=(clock.rate_index+1)%Clock.RATES.size()
			hud.say("时钟速度  × %d" % Clock.RATES[clock.rate_index])
		KEY_C:
			hud.say("景深已开启" if lights.toggle_focus(original_view) else "景深已关闭")
		KEY_L:
			lights.lamps_enabled=not lights.lamps_enabled
			hud.say("灯火随时段变化" if lights.lamps_enabled else "只看自然光")
		KEY_M:
			hud.say("雾气已开启" if lights.toggle_mist(original_view) else "雾气已关闭")
		KEY_V:
			lights.set_source(not lights.source_mode)
			hud.say("Blender 原稿光照" if lights.source_mode else "星涧驿 · 经典光照")
		KEY_0:
			if camera.gallery=="blender": leave_shot()
			else:
				stop_demo()
				set_shot("blender")
		KEY_F:
			if hud.shot<0:
				stop_demo()
				set_shot(HUD.GALLERY[0])
			else: leave_shot()
		KEY_LEFT,KEY_RIGHT,KEY_A,KEY_D:
			if hud.shot>=0:
				var shift: int=1 if key==KEY_RIGHT or key==KEY_D else -1
				set_shot(HUD.GALLERY[posmod(hud.shot+shift,HUD.GALLERY.size())])
		KEY_G,KEY_N,KEY_B,KEY_J:
			if waypoint>=0: stop_demo()
			elif key==KEY_J: head_to_station()
			elif key==KEY_N: begin_demo(Nav.NORTH,false)
			elif key==KEY_B: begin_demo(Nav.SOUTH,false)
			else: begin_demo()

	if key in [KEY_P,KEY_T,KEY_C,KEY_L,KEY_M,KEY_V,KEY_R]:saves.save()

func _notification(what:int) -> void:
	if what in [NOTIFICATION_WM_CLOSE_REQUEST,NOTIFICATION_APPLICATION_FOCUS_OUT] and scene_ready:
		saves.save()

func _exit_tree() -> void:
	if scene_ready:saves.shutdown()

func pressed(a:Key,b:Key) -> float:
	return 1. if Input.is_physical_key_pressed(a) or Input.is_key_pressed(b) else 0.

func _process(delta:float):
	if capturing:return
	saves.tick(delta)
	if departure and departure.playing:
		departure.advance(minf(delta,.1))
		return
	if hud.choosing:
		sound.tick(delta)
		if title and title.visible:title.advance(delta)
		hud.menu_time+=delta
		hud.queue_redraw()
		return
	var input:=Vector2(pressed(KEY_D,KEY_RIGHT)-pressed(KEY_A,KEY_LEFT),pressed(KEY_S,KEY_DOWN)-pressed(KEY_W,KEY_UP))
	clock.realtime(Time.get_ticks_usec())
	simulate(minf(.12,delta),input,Input.is_key_pressed(KEY_SHIFT))

func _step(motion:Vector2,heading:Vector2):
	var next:=Nav.slide(foot,motion)
	if online.blocked(foot,next,station_walk):next=foot
	var distance:=Nav.xz(next).distance_to(Nav.xz(foot))
	if distance>0.0001: hud.started=-10.
	# Lift before an uphill step and settle from above on the descent.
	# Never offset the soles below the actual supporting tread.
	player.step_lag=clampf(player.step_lag+foot.y-next.y,0.,.038)
	if next.z<foot.z:
		player.step_lag=maxf(player.step_lag,Nav.lift_to_next(Nav.xz(next)))
	player.walk(distance,heading)
	foot=next

func _autowalk(dt:float):
	var d:Vector2=route[waypoint]-Nav.xz(foot)
	var length:=d.length()
	var stride:=minf((5.25 if station_walk or route.back()==Nav.PLATFORM else 3.12)*dt,length)
	var before:=foot
	_step(d.normalized()*stride,d.normalized())
	if not foot.is_equal_approx(before):blocked_time=0.
	if Nav.xz(foot).distance_to(route[waypoint])<.004:
		waypoint+=1
		if waypoint==route.size():
			var speak:=auto_speak
			stop_demo()
			if speak: talk()
	elif foot.is_equal_approx(before) and stride>.001:
		if station_walk and online.connected and Nav.can_board(foot):
			blocked_time+=dt
			if blocked_time>.85:stop_demo()
			return
		stop_demo()
		push_warning("Demo met an obstacle at "+str(foot))

func simulate(dt:float,input:=Vector2.ZERO,fast:=false):
	if hud.choosing: return
	seconds+=dt
	online.tick(dt)
	if journey.busy:
		journey.advance(dt,input,fast)
		sound.tick(dt)
		return
	if hud.speaker!="" and not hud.help:
		hud.chat.speech.tick(dt,fast)
	player.step_lag*=exp(-dt*33.)
	if hud.shot<0:
		if not online.yielding and not online.dialog and not hud.help and not hud.menu.visible and hud.speaker=="":
			if input.length_squared()>.01 and waypoint>=0: stop_demo()
			if waypoint>=0: _autowalk(dt)
			else:
				var dir:=input.normalized()
				velocity=velocity.move_toward(dir*(5.45 if fast else 3.24),dt*34.)
				_step(velocity*dt,velocity.normalized())
		var track:=Vector3(foot.x,Nav._height(Nav.xz(foot),true),foot.z)
		camera.follow(track,dt)
	update_scene()
	sound.tick(dt)
