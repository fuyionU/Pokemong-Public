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

func click(point:Vector2):
	var event:=InputEventMouseButton.new()
	event.position=point
	event.button_index=MOUSE_BUTTON_LEFT
	event.pressed=true
	root.push_input(event,true)

func check_projection():
	var arena:=trip.arena
	var camera:=arena.camera
	var floor_present:=false
	var markings:=0
	for piece in arena.get_child(0).get_children():
		if "细砂面" in piece.name:floor_present=true
		if "对阵位" in piece.name or "红白精灵球" in piece.name:markings+=1
	check(floor_present and markings==0,"continuous floor with no painted battle discs")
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
	for i in 360:
		var pos:=venue.solve(Vector2.from_angle(deg_to_rad(i))*60.)
		if absf(pos.x)>17.681 or absf(pos.y)>10.681 or absf(pos.x)+absf(pos.y)>25.549:
			check(false,"octagonal boundary")
	for i in 20:game.simulate(.033,Vector2.UP)
	check(venue.near_clerk(),"walk to centre")
	await capture("court")
	click(trip.desk.INTERACT.get_center())
	check(trip.desk.page==trip.Desk.TALK,"click clerk prompt")
	await capture("reception")
	tap(KEY_DOWN)
	tap(KEY_ENTER)
	check(trip.desk.page==trip.Desk.PREP,"preparation menu")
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
		if i!=1:tap(KEY_ESCAPE)
		tap(KEY_ESCAPE)
		await wait_mode(Trip.Mode.ROAM)
		check(trip.mode==Trip.Mode.ROAM and trip.desk.page==trip.Desk.PREP,"return from editor")
		check(root.content_scale_aspect==original_aspect and trip.battle.position==Vector2.ZERO,"restore camera aspect and input origin")
	tap(KEY_ESCAPE)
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
