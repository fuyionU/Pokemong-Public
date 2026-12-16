## The TCP station controls the passenger list and train clock. The original
## town stays loaded throughout boarding, free movement and the match.
extends Node
const Nav=preload("res://map/walkways.gd")
const Battle=preload("res://arena/battle.gd")
const Stadium=preload("res://arena/stadium.gd")
const Rig=preload("res://system/camera_rig.gd")
const Motion=preload("res://map/train_motion.gd")
const Online=preload("res://system/online.gd")
const Desk=preload("res://arena/reception.gd")
enum Mode { WALK, WAIT, READY, BOARD, ARRIVE, ROAM, PREP, PLAY, LEAVE, RETURN }
var mode:=Mode.WALK
var time:=0.
var game:Node
var net:Online
var rig:Rig
var rail:Motion
var fade:=ColorRect.new()
var start_foot:Vector3
var start_eye:Vector3
var arena:Stadium
var battle:Battle
var desk:=Desk.new()
var message:=""
var requested:=false
var busy:bool:
	get:return mode!=Mode.WALK

func _ready() -> void:
	game=get_parent()
	net=game.online
	desk.game=game
	rig=game.camera
	rail=game.stage.props.rail
	fade.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	fade.mouse_filter=Control.MOUSE_FILTER_IGNORE
	fade.color=Color.BLACK
	fade.modulate.a=0.
	fade.z_index=20
	add_child(fade)

func begin() -> void:
	if busy or not net.boarding or not Nav.can_board(game.foot) or game.hud.shot>=0:return
	if Battle.jar_path().is_empty():
		game.hud.say("找不到对战包 StarIsles.jar，请先运行 sh build.sh")
		game.hud.message_until+=3.
		return
	game.stop_demo()
	game.hud.clean=false
	game.player.walk(0.,Vector2.UP)
	start_foot=game.foot
	game.saves.save()
	start_eye=rig.position
	message=""
	requested=false
	_switch(Mode.WAIT)
	game.hud.message_until=0.
	if not net.bridge:net.open("127.0.0.1",0,"SOLO")
	_request_board()

func _request_board() -> void:
	if requested or not net.connected or not rail.docked() or not net.boarding:return
	net.send_position(start_foot,game.player.frame,true)
	net.bridge.command("BOARD")
	requested=true

func _switch(next:Mode) -> void:
	mode=next
	time=0.

func handle(event:InputEvent) -> void:
	if mode in [Mode.PLAY,Mode.PREP]:battle.forward(event)
	elif mode==Mode.ROAM:desk.handle(event)
	elif mode==Mode.READY:
		var key:bool=event is InputEventKey and event.pressed and not event.echo
		var click:bool=event is InputEventMouseButton and event.pressed and event.button_index==MOUSE_BUTTON_LEFT
		if key and event.keycode==KEY_ESCAPE:
			net.bridge.command("UNBOARD")
		elif net.departure_host and ((key and event.keycode in [KEY_ENTER,KEY_KP_ENTER]) or (click and game.hud.DEPART.has_point(event.position))):
			net.bridge.command("DEPART")
	elif mode==Mode.WAIT and not requested and event is InputEventKey and event.pressed and event.keycode==KEY_ESCAPE:
		game.hud.message_until=0.
		game.sound.one("dp_button3")
		if net.solo:net.disconnect_room()
		_switch(Mode.WALK)

func failed(reason:String) -> void:
	if mode in [Mode.WAIT,Mode.READY]:
		_switch(Mode.WALK)
		game.hud.say(reason)
		game.hud.message_until+=3.
	elif mode not in [Mode.WALK,Mode.LEAVE,Mode.RETURN]:_leave(reason)

func server_view(screen:String,reason:String) -> void:
	if not reason.is_empty():
		if mode==Mode.WAIT:
			failed(reason)
			return
		desk.say(reason)
	if mode in [Mode.WAIT,Mode.READY]:
		if net.zone==1 and net.delay>=0.:
			game.hud.visible=false
			_switch(Mode.BOARD)
		elif mode==Mode.WAIT and net.zone==1:
			_switch(Mode.READY)
		elif mode==Mode.READY and net.zone==0:
			game.sound.one("dp_button3")
			_switch(Mode.WALK)
	if mode==Mode.ARRIVE and net.zone==2:
		battle=net.bridge
		desk.set_page(Desk.FLOOR)
		desk.until=0
		_show_floor()
	if mode not in [Mode.ROAM,Mode.PREP,Mode.PLAY]:return
	if net.zone==0:
		_leave("")
		return
	battle.show_menu(screen=="PREP" or (screen=="PLAY" and net.phase=="SELECT"))
	if screen=="PLAY" and mode!=Mode.PLAY:
		_switch(Mode.PLAY)
		arena.set_combat(true)
		game.hud.visible=false
		battle.editor=false
		battle.visible=true
	elif screen=="PREP" and mode!=Mode.PREP:
		_switch(Mode.PREP)
		game.hud.visible=false
		battle.editor=true
		battle.visible=true
	elif screen=="MAP" and mode!=Mode.ROAM:
		if mode==Mode.PLAY:
			desk.set_page(Desk.FLOOR)
			desk.say("已返回竞技场，找接待员可以再次参赛。")
		_show_floor()

func _show_floor() -> void:
	_switch(Mode.ROAM)
	arena.set_combat(false)
	game.hud.visible=true
	battle.visible=false
	battle.editor=false
	game.hud.queue_redraw()

func advance(dt:float,input:Vector2,fast:bool) -> void:
	time+=dt
	match mode:
		Mode.WAIT:
			game.update_scene()
			if not requested and not net.boarding:failed("列车已开走，请等下一班")
			else:_request_board()
		Mode.READY:
			game.update_scene()
		Mode.BOARD:
			if net.train!=net.group:
				_arrive()
				return
			time=net.service_time
			_board()
			if time>=9.95:_arrive()
		Mode.ARRIVE:
			arena.advance(dt)
			fade.modulate.a=1.-smoothstep(.12,.96,time)
			if time>=arena.FLY_IN and not requested:
				net.bridge.command("ARRIVE")
				requested=true
			if time>12.:net._failed("未收到到站确认，请重新连接大厅")
		Mode.ROAM,Mode.PREP,Mode.PLAY:
			arena.advance(dt)
			if mode==Mode.ROAM:
				desk.speech.tick(dt,fast)
				arena.stroll(input if desk.page==Desk.FLOOR and not net.locked else Vector2.ZERO,dt,fast)
				game.hud.queue_redraw()
		Mode.LEAVE:
			fade.modulate.a=smoothstep(0.,.45,time)
			if time>=.5:_restore()
		Mode.RETURN:
			game.update_scene()
			fade.modulate.a=1.-smoothstep(.05,.65,time)
			if time>=.65:
				game.hud.visible=true
				game.hud.say("已返回星涧驿" if message.is_empty() else message)
				if not message.is_empty():game.hud.message_until+=3.
				_switch(Mode.WALK)

func _board() -> void:
	var distance:=rail.express(time,Online.opening(time))
	var foot:=net.queue.walk(game.player,net.me,time,game.foot)
	game.foot=foot
	var approach:=smoothstep(0.,1.04,time)
	var wide:=clampf((net.queue.order.size()-1)/3.,0.,1.)
	var eye:=start_eye.lerp(Vector3(-.66,12.80+wide*2.08,-14.1),approach)
	var aim:=(start_foot+Rig.FOLLOW_AIM).lerp(Vector3(0.,10.57,-22.39),approach)
	var span:=lerpf(20.24,8.15+wide*2.54,approach)
	var focus:=aim.lerp(foot+Vector3.UP*.87,.44)
	if time>=7.06:
		var pull:=smoothstep(6.73,9.33,time)
		eye=Vector3(-.9,13.35,-14.1).lerp(Vector3(-6.,18.8,-12.8),pull)
		aim=Vector3(.35*distance,10.7,-23.4)
		span=lerpf(10.,26.,pull)
		focus=aim
	elif time>=net.queue.window_shot:
		# Shoot from beneath the shelter, behind its sign and between the
		# columns. Keep the view on the passengers through the real sashes.
		eye=Vector3(3.66,11.65,-19.54)
		aim=Vector3(lerpf(2.94,3.74,wide),10.82,-22.60)
		span=lerpf(4.24,6.38,wide)
		focus=Vector3(aim.x,10.72,-23.92)
	rig.gallery="express"
	rig.frame(eye,aim,span,focus)
	game.update_scene()
	fade.modulate.a=smoothstep(8.83,9.85,time)

func _arrive() -> void:
	game.stage.visible=false
	arena=Stadium.new()
	add_child(arena)
	arena.build(game.lights.environment)
	arena.populate(game.player.key,net.me)
	game.vignette.visible=true
	game.lens.set_shader_parameter("night",0.)
	requested=false
	_switch(Mode.ARRIVE)

func _leave(reason:String) -> void:
	message=reason
	game.hud.visible=false
	if is_instance_valid(battle):
		battle.show_menu(false)
		battle.visible=false
	_switch(Mode.LEAVE)

func _restore() -> void:
	if net.solo:net.disconnect_room()
	battle=null
	if is_instance_valid(arena):
		arena.visible=false
		arena.queue_free()
		arena=null
	game.stage.visible=true
	game.player.visible=true
	game.foot=Nav.support(Online.Boarding.landing(net.me) if net.connected else Nav.PLATFORM)
	game.player.walk(0.,Vector2.DOWN)
	rail.charter=false
	rail.schedule=12.
	net.place_service()
	game.stage.props.last_tick=game.seconds
	rig.current=true
	rig.follow(game.foot,0.,true)
	game.update_scene()
	_switch(Mode.RETURN)
