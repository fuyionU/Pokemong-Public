## Run with the built Java archive beside the project. No external server.
extends SceneTree
const Game=preload("res://main.gd")
const Nav=preload("res://map/walkways.gd")
const Trip=preload("res://system/journey.gd")
var game:Game
var trip:Trip
var checks:=0
var failures:=0
func _initialize():run.call_deferred()

func check(ok:bool,label:String):
	checks+=1
	if not ok:
		failures+=1
		push_error(label)

func tap(code:Key):
	var event:=InputEventKey.new()
	event.keycode=code
	event.pressed=true
	root.push_input(event,true)

func click(point:Vector2,button:=MOUSE_BUTTON_LEFT):
	var event:=InputEventMouseButton.new()
	event.position=point
	event.button_index=button
	event.pressed=true
	root.push_input(event,true)

func check_wing(side:float):
	var arena:=trip.arena
	var camera:=arena.camera
	var start:=Vector3(10.*side,.05,4.)
	for input:Vector2 in [Vector2.UP,Vector2.DOWN,Vector2.LEFT,Vector2.RIGHT,Vector2(1.,-1.)]:
		arena.hero.position=start
		arena.stroll(Vector2.ZERO,0.,false)
		check(camera.global_basis.z.x*side>.4,"sideline faces inwards")
		# Check against the last rendered view while the camera is turning.
		var initial_x:=camera.unproject_position(start).x
		var aligned:=true
		var smooth:=true
		for i in 32:
			var dt:=1./60.
			var old:=camera.global_basis
			var before:=arena.hero.position
			var fov:=camera.fov
			arena.stroll(input,dt,true)
			var forward:=Vector3(-old.z.x,0.,-old.z.z).normalized()
			var expected:=(old.x*input.x-forward*input.y).normalized()*6.4*dt
			aligned=aligned and (arena.hero.position-before).distance_to(expected)<.0001
			var turn:=old.z.angle_to(camera.global_basis.z)
			smooth=smooth and turn<deg_to_rad(22.1)*dt and absf(camera.fov-fov)<16.*dt
		if input.y==0.:
			var x:=camera.unproject_position(arena.hero.position).x
			check((x-initial_x)*input.x>0.,"strafe leads the camera on screen")
		check(aligned,"camera-relative sprint "+str(input))
		check(smooth,"bounded turn and zoom during sprint")

func check_roaming():
	var arena:=trip.arena
	var camera:=arena.camera
	var spawn:=arena.hero.position
	# The last simulated boarding tick can still carry movement input.
	arena.stroll(Vector2.ZERO,1.,false)
	var entry:=camera.global_transform
	check(entry.origin.distance_to(spawn)<7. and entry.origin.y<3.,"third-person arrival")
	var fan:=Vector3(10.,2.4,-21.)
	var depth:float=(camera.position-fan).dot(camera.global_basis.z)
	check(camera.is_position_in_frustum(fan) and depth<arena.lens.dof_blur_far_distance,"front row in focus")
	# Walk south to the LED view, then let the camera settle.
	for i in 20:arena.stroll(Vector2.DOWN,1./30.,false)
	for i in 44:arena.stroll(Vector2.ZERO,1./30.,false)
	for panel in [Vector3(-11.,22.,-15.),Vector3(0.,26.25,-17.66),Vector3(11.,22.,-15.)]:
		var pixel:=camera.unproject_position(panel)
		check(Rect2(32,90,1216,270).has_point(pixel),"LED above the field and clear of the HUD")
	check(camera.unproject_position(arena.hero.position).y<630.,"shoes above walking hint")
	await capture("ring")
	check_wing(-1.)
	check_wing(1.)
	arena.hero.position=spawn
	arena.stroll(Vector2.UP,0.,false)
	check(camera.position.distance_to(entry.origin)<.01,"return to the same arrival shot")

func check_projection():
	var arena:=trip.arena
	var camera:=arena.camera
	var floor_present:=false
	var markings:=0
	for piece in arena.get_child(0).get_children():
		if "细砂面" in piece.name:floor_present=true
		if "对阵位" in piece.name or "红白精灵球" in piece.name:markings+=1
	check(floor_present and markings==0,"continuous floor with no painted battle discs")
	check(is_equal_approx(arena.lens.dof_blur_amount,.10),"restore combat depth of field")
	check(camera.position.is_equal_approx(Vector3(-19.7,4.5,12.75)),"low sideline shot")
	var ground:=camera.unproject_position(Vector3(10.35,0.,0.))
	check(absf(ground.y-284.)<18. and absf(ground.x-919.)<65.,"paving behind the far fighter")
	var eye:=camera.global_transform
	var fov:=camera.fov
	arena.advance(.25)
	check(camera.global_transform==eye and camera.fov==fov,"locked shot during combat")

func wait_mode(mode:int):
	var until:=Time.get_ticks_msec()+5000
	while trip.mode!=mode and Time.get_ticks_msec()<until:
		game.simulate(.033)
		await process_frame

func editor_frames():
	var target:=trip.battle.frames+3
	var deadline:=Time.get_ticks_msec()+3000
	while trip.mode==Trip.Mode.PREP and trip.battle.frames<target and Time.get_ticks_msec()<deadline:
		await process_frame

func check_rules():
	var panel:=trip.battle
	var origin:=panel.position+panel.INSET
	var original:=game.online.format
	click(origin+Vector2(454,75)) # 黑白
	click(origin+Vector2(155,302)) # VGC 2011
	await editor_frames()
	check(game.online.format==original,"browsing a library does not change the room")
	await capture("rules-bw")
	click(origin+Vector2(934,151))
	await editor_frames()
	await capture("rules-bw-bans")
	click(origin+Vector2(896,611))
	await editor_frames()
	check(game.online.format=="64 VGC 2011","apply Unova format in the station")
	click(origin+Vector2(455,32))
	await editor_frames()
	click(origin+Vector2(294,75)) # 白金
	click(origin+Vector2(411,536)) # 自由对战
	click(origin+Vector2(888,612))
	await editor_frames()
	check(game.online.format==original and panel.search_kind=="BOX","restore free battle via Platinum")

func check_warehouse():
	var panel:=trip.battle
	var input:=panel.search
	var origin:=panel.position+panel.INSET
	check(panel.search_kind=="BOX" and input.visible,"warehouse search overlay")
	click(origin+Vector2(282,239))
	await process_frame
	check(input.has_focus(),"native search receives keyboard focus")
	# The Java panel emits one page-turn cue per actual change, including button turns.
	var turns:=[0]
	var count_turns:=func(cues:String):turns[0]+=cues.count("fx/DP_MEKURU3")
	panel.audio_batch.connect(count_turns)
	input.text="合众"
	var card:=origin+Vector2(110,313)
	click(card,MOUSE_BUTTON_WHEEL_UP)
	click(card,MOUSE_BUTTON_WHEEL_DOWN)
	await editor_frames()
	check(turns[0]==1 and input.has_focus() and input.text=="合众","wheel changes filtered page once and keeps focus")
	await capture("warehouse-wheel")
	click(origin+Vector2(282,239),MOUSE_BUTTON_WHEEL_UP)
	await editor_frames()
	check(turns[0]==2 and input.has_focus(),"wheel over search returns to first page")
	var pan:=InputEventPanGesture.new()
	pan.position=card
	pan.delta=Vector2(4,0)
	root.push_input(pan,true)
	pan.delta=Vector2(0,1)
	root.push_input(pan,true)
	check(not panel.events.has("WHEEL 1"),"ignore sideways motion and small pan")
	root.push_input(pan,true)
	await editor_frames()
	check(turns[0]==3 and input.has_focus(),"trackpad pages the warehouse")
	panel.audio_batch.disconnect(count_turns)
	for query in ["皮卡丘","Pikachu","＃０２５"]:
		input.select_all()
		root.push_text_input(query)
		await editor_frames()
		check(input.text==query and input.has_focus(),"committed text round trip "+query)
		if query=="皮卡丘":
			await capture("search-chinese")
			input.clear()
			await editor_frames()
			check(input.text.is_empty(),"delete search text")
	tap(KEY_ESCAPE)
	await editor_frames()
	check(not input.has_focus() and trip.mode==Trip.Mode.PREP and input.visible,"Esc releases input only")
	click(origin+Vector2(931,294)) # 配置
	await editor_frames()
	check(not input.visible,"hide search while configuring")
	click(origin+Vector2(949,74)) # 携带设置
	click(origin+Vector2(950,206)) # 搜索道具
	await editor_frames()
	check(panel.search_kind=="ITEM" and input.visible,"item search overlay")
	click(origin+Vector2(765,73))
	await process_frame
	root.push_text_input("生命宝珠")
	await editor_frames()
	check(input.text=="生命宝珠","Chinese item search")
	tap(KEY_ESCAPE) # 搜索焦点
	tap(KEY_ESCAPE) # 道具列表
	await editor_frames()
	check(not input.visible and trip.mode==Trip.Mode.PREP,"return to held settings")
	tap(KEY_ESCAPE)
	await editor_frames()
	check(not input.visible and trip.mode==Trip.Mode.PREP,"return to moves")
	tap(KEY_ESCAPE)
	await editor_frames()
	check(panel.search_kind=="BOX" and input.text=="＃０２５","return to filtered warehouse")
	click(origin+Vector2(410,240))
	await editor_frames()
	check(input.text.is_empty(),"clear through warehouse button")

func capture(label:String):
	var args:=OS.get_cmdline_user_args()
	if not args.size() or not args[0].is_absolute_path():return
	for i in 3:
		game.simulate(.033)
		await process_frame
		RenderingServer.force_draw(false)
	check(root.get_texture().get_image().save_png(args[0].path_join(label+".png"))==OK,"save "+label)

func run():
	game=preload("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	var aa:=[root.use_taa,root.screen_space_aa,root.msaa_3d]
	var original_aspect:=root.content_scale_aspect
	trip=game.journey
	var desk:=trip.desk
	desk.history_path="user://test-reception-%d-%d.cfg"%[OS.get_process_id(),Time.get_ticks_usec()]
	tap(KEY_J)
	check(game.hud.choosing and not trip.busy,"trainer required")
	tap(KEY_4)
	tap(KEY_ENTER)
	tap(KEY_J)
	for i in 700:
		game.simulate(1./30.)
		if game.waypoint<0:break
	check(Nav.can_board(game.foot) and trip.rail.docked(),"express walk ends at docked train")
	check(Nav.slide(game.foot,Vector2(0,-8)).z> -22.,"no walking on tracks")
	tap(KEY_F)
	tap(KEY_E)
	check(not trip.busy,"no boarding from gallery")
	tap(KEY_ESCAPE)
	trip.rail.preview(21.)
	var missed:=trip.rail.current
	var missed_x:=missed.body.position.x
	game.simulate(.03)
	tap(KEY_E)
	check(trip.mode==Trip.Mode.WAIT,"request next service")
	tap(KEY_ESCAPE)
	check(not trip.busy and not game.hud.menu.visible,"cancel while waiting without opening menu")
	game.simulate(.03)
	click(game.hud.prompt_rect().get_center())
	var deadline:=Time.get_ticks_msec()+23000
	while trip.mode==Trip.Mode.WAIT and Time.get_ticks_msec()<deadline:
		game.simulate(.033)
		await process_frame
	check(trip.mode==Trip.Mode.BOARD,"click and await next train")
	check(trip.rail.current!=missed and missed.body.position.x>missed_x,"cancel and retry do not recall a departing train")
	if trip.mode!=Trip.Mode.BOARD:
		push_error(game.hud.message)
		quit(1)
		return
	tap(KEY_R)
	tap(KEY_J)
	tap(KEY_E)
	tap(KEY_F)
	var open:=false
	var closed:=false
	var walking_right:=false
	var onboard:=true
	var black:=false
	var arena:=false
	var door_pixel:=-INF
	var forward:=true
	deadline=Time.get_ticks_msec()+19000
	while Time.get_ticks_msec()<deadline:
		game.simulate(1./30.,Vector2.DOWN,true)
		if trip.mode==Trip.Mode.BOARD:
			if game.foot.z< -22.5 and game.player.visible and trip.rail.docked():
				if absf(trip.rail.current.right.position.x-trip.rail.current.body.position.x)>.79:open=true
			if game.foot.x>.15 and game.foot.z< -23.4 and game.player.frame>=9:walking_right=true
			onboard=onboard and game.player.visible
			if trip.rail.current.body.position.x>0.:
				closed=trip.rail.current.right.position.x==trip.rail.current.body.position.x
			if trip.time>=Trip.Motion.EXPRESS_START:
				var x:=trip.rail.current.body.position.x-Trip.Motion.STOP_X
				var pixel:=game.camera.unproject_position(Vector3(x,10.63,-22.59)).x
				forward=forward and pixel>=door_pixel-.01
				door_pixel=pixel
			if trip.fade.modulate.a>.999:black=true
		if trip.mode==Trip.Mode.ARRIVE and not game.stage.visible and trip.fade.modulate.a==0.:arena=true
		if trip.mode==Trip.Mode.ROAM:break
		await process_frame
	check(open and closed and black and arena,"board through open doors, depart, fade, arrive")
	check(onboard and walking_right,"passenger turns right and remains aboard")
	check(forward and door_pixel>760.,"pullback never overtakes the train door")
	if trip.mode!=Trip.Mode.ROAM or trip.battle==null:
		push_error("No arena: "+trip.message+" "+game.hud.message)
		quit(1)
		return
	var venue:=trip.arena
	check(aa==[root.use_taa,root.screen_space_aa,root.msaa_3d],"arena keeps antialiasing")
	check(venue.clerk.key=="elesa" and venue.clerk.key not in game.Cast.PLAYERS,"non-playable receptionist")
	check(not venue.near_clerk() and venue.people.visible and not trip.battle.visible,"free movement before battle")
	tap(KEY_E)
	check(trip.desk.page==trip.Desk.FLOOR,"cannot interact from spawn")
	await check_roaming()
	for i in 360:
		var pos:=venue.solve(Vector2.from_angle(deg_to_rad(i))*60.)
		if absf(pos.x)>17.681 or absf(pos.y)>10.681 or absf(pos.x)+absf(pos.y)>25.549:
			check(false,"octagonal boundary")
	for i in 20:game.simulate(.033,Vector2.UP)
	check(venue.near_clerk(),"walk to centre")
	await capture("court")
	tap(KEY_ESCAPE)
	check(desk.page==Trip.Desk.EXIT and desk.speech.reading,"exit question types out")
	tap(KEY_2)
	check(desk.page==Trip.Desk.EXIT and not desk.speech.reading and desk.index==1,"number focuses return without leaving")
	tap(KEY_ESCAPE)
	click(desk.INTERACT.get_center())
	check(desk.page==Trip.Desk.SURPRISE and desk.count()==1,"click clerk prompt for the first time")
	check(desk.speech.visible_text=="啊","first character from the trainer")
	game.simulate(.1,Vector2.ZERO,true)
	check(desk.speech.visible_text.length()>4 and desk.speech.reading,"fast reading at the desk")
	click(desk.row(0).get_center())
	check(not desk.speech.reading and desk.page==Trip.Desk.SURPRISE,"click only reveals question")
	await capture("first-question")
	tap(KEY_2)
	check(desk.page==Trip.Desk.SURPRISE and not game.online.locked,"no premature entry or preparation")
	click(desk.row(0).get_center())
	check(desk.page==Trip.Desk.EXPLAIN and desk.count()==1,"click for explanation")
	check(desk.speech.reading and not desk.has_met("bianca"),"explanation starts fresh")
	for i in 30:game.simulate(.1)
	check(not desk.speech.reading and desk.page==Trip.Desk.EXPLAIN,"natural finish does not advance")
	await capture("first-explanation")
	tap(KEY_ESCAPE)
	check(desk.page==Trip.Desk.FLOOR and not desk.has_met("bianca"),"cancel before invitation")
	tap(KEY_E)
	check(desk.page==Trip.Desk.SURPRISE,"come back to unfinished introduction")
	tap(KEY_SPACE)
	tap(KEY_SPACE)
	click(game.hud.DIALOGUE.get_center())
	check(desk.page==Trip.Desk.EXPLAIN and not desk.has_met("bianca"),"reveal does not save early")
	click(game.hud.DIALOGUE.get_center())
	check(desk.page==Trip.Desk.INVITE and desk.has_met("bianca") and not game.online.locked,"invite only after explanation")
	tap(KEY_ENTER)
	check(desk.page==Trip.Desk.INVITE and not game.online.locked and not desk.speech.reading,"skip never starts battle")
	await capture("first-invitation")
	var reloaded:=Trip.Desk.new()
	reloaded.history_path=desk.history_path
	check(reloaded.has_met("bianca") and not reloaded.has_met("hilbert"),"saved per trainer across launches")
	DirAccess.remove_absolute(ProjectSettings.globalize_path(desk.history_path))
	tap(KEY_ESCAPE)
	tap(KEY_E)
	check(desk.page==Trip.Desk.TALK and desk.dialogue(venue.hero.key)=="嗨，白露。欢迎来星弧。你准备好了吗？","return visit")
	tap(KEY_DOWN)
	check(desk.speech.reading and desk.index==1,"focus preparation while greeting types")
	tap(KEY_UP)
	click(desk.row(1).get_center())
	check(desk.page==Trip.Desk.TALK and desk.index==1 and not desk.speech.reading,"click focuses preparation and reveals greeting")
	await capture("reception")
	click(desk.row(1).get_center())
	check(trip.desk.page==trip.Desk.PREP,"preparation menu")
	check(trip.desk.count()==4,"no grouping in solo battle")
	check(desk.speech.reading,"preparation prompt types out")
	click(desk.row(0).get_center())
	check(desk.page==Trip.Desk.PREP and not desk.speech.reading and trip.mode==Trip.Mode.ROAM,"first row above the two-choice area reveals without opening editor")
	await capture("prepare")
	for i in 4:
		click(trip.desk.row(i).get_center())
		await wait_mode(Trip.Mode.PREP)
		check(trip.mode==Trip.Mode.PREP and trip.battle.visible,"open "+trip.Desk.ACTIONS[i])
		if trip.mode!=Trip.Mode.PREP:break
		var bg:=trip.battle.backdrop
		check(bg!=null and bg.is_visible_in_tree() and bg.get_global_rect().encloses(root.get_visible_rect()),"menu covers the viewport")
		check(root.content_scale_aspect==Window.CONTENT_SCALE_ASPECT_EXPAND,"no black bars in team editor")
		await capture("editor-"+str(i))
		if i==0:await check_rules()
		elif i==1:await check_warehouse()
		else:tap(KEY_ESCAPE)
		tap(KEY_ESCAPE)
		await wait_mode(Trip.Mode.ROAM)
		check(trip.mode==Trip.Mode.ROAM and trip.desk.page==trip.Desk.PREP,"return from editor")
		check(root.content_scale_aspect==original_aspect and trip.battle.position==Vector2.ZERO,"restore camera aspect and input origin")
	tap(KEY_ESCAPE)
	tap(KEY_SPACE)
	tap(KEY_UP)
	tap(KEY_ENTER)
	await wait_mode(Trip.Mode.PLAY)
	if trip.mode!=Trip.Mode.PLAY:
		push_error("Cannot start: "+trip.desk.tip)
		quit(1)
		return
	var start:=Time.get_ticks_msec()
	while trip.mode==Trip.Mode.PLAY and trip.battle.frames<3 and Time.get_ticks_msec()-start<12000:
		await process_frame
	if trip.mode!=Trip.Mode.PLAY or trip.battle.frames<3:
		push_error("No Java frames: "+trip.message)
		quit(1)
		return
	check(trip.battle.texture.get_size()==Vector2(1280,720),"live Java canvas")
	check(trip.arena.camera.current and game.player.key=="bianca","stadium and original trainer")
	check_projection()
	# Skip the opening, ask to leave with the mouse, confirm on the keyboard.
	tap(KEY_ENTER)
	var frame:=trip.battle.frames
	while trip.mode==Trip.Mode.PLAY and trip.battle.frames<frame+3:await process_frame
	await capture("battle")
	click(Vector2(1236,41))
	tap(KEY_DOWN) # 设置 → 离开
	tap(KEY_ENTER)
	tap(KEY_RIGHT)
	tap(KEY_ENTER)
	start=Time.get_ticks_msec()
	while trip.busy and Time.get_ticks_msec()-start<5000:
		game.simulate(.033)
		await process_frame
	check(not trip.busy and game.stage.visible and game.camera.current,"return to original map")
	check(aa==[root.use_taa,root.screen_space_aa,root.msaa_3d],"return keeps antialiasing")
	check(game.player.visible and game.hud.trainer=="bianca" and game.hud.visible and Nav.can_board(game.foot),"restore at the platform")
	check(game.hud.shot<0 and game.waypoint<0 and not game.hud.menu.visible and not trip.rail.charter,"restore input and train")
	game.foot=Nav.support(Vector2(19.28,-5.51))
	tap(KEY_J)
	check(game.foot.x>19. and game.waypoint>=0,"join the route without teleporting")
	for i in 600:
		game.simulate(.033)
		if game.waypoint<0:break
	check(Nav.can_board(game.foot),"automatic path from east gate")
	print("EXPRESS ",checks," checks, ",failures," failures")
	game.free()
	for i in 8:await process_frame
	quit(1 if failures else 0)
