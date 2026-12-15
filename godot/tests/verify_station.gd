## Launch four separate clients through tools/starbrook/check_station.py.
extends SceneTree
const Game=preload("res://main.gd")
const Trip=preload("res://system/journey.gd")
const Nav=preload("res://map/walkways.gd")
var game:Game
var trip:Trip
var n:int
var path:String
var shots:bool
var checks:=0

func _initialize():run.call_deferred()

func tap(k:Key):
	var e:=InputEventKey.new()
	e.pressed=true
	e.keycode=k
	root.push_input(e,true)

func click(at:Vector2):
	# 对战面板使用居中的 1280 × 720 坐标，外层视口会随窗口扩展。
	if trip.mode==Trip.Mode.PREP:at+=trip.battle.position
	for down in [true,false]:
		var e:=InputEventMouseButton.new()
		e.position=at
		e.button_index=MOUSE_BUTTON_LEFT
		e.pressed=down
		root.push_input(e,true)

func capture(label:String):
	if not shots:return
	for i in 3:
		await process_frame
		RenderingServer.force_draw(false)
	root.get_texture().get_image().save_png(path.path_join(label+".png"))

func check(ok:bool,what:String):
	if not ok:
		push_error("%s | %s %s %s %s %s"%[what,game.online.status,game.hud.message,trip.mode,trip.desk.tip,game.online.phase])
		quit(1)
	checks+=1

func wait_for(predicate:Callable,what:String,limit:=10000):
	var until:=Time.get_ticks_msec()+limit
	while not predicate.call() and Time.get_ticks_msec()<until:
		game.simulate(.033)
		await process_frame
	check(predicate.call(),what)

func announce(file:String,content:="1"):
	var f:=FileAccess.open(path.path_join(file),FileAccess.WRITE)
	f.store_string(content)
	f.close()

func barrier(label:String):
	announce(label+str(n))
	await wait_for(func():
		for i in 4:
			if not FileAccess.file_exists(path.path_join(label+str(i))):return false
		return true,label)

func run():
	var args:=OS.get_cmdline_user_args()
	n=int(args[0])
	path=args[2]
	shots=DisplayServer.get_name()!="headless"
	game=preload("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	trip=game.journey
	var net:=game.online
	tap(KEY_1+n)
	tap(KEY_ENTER)
	tap(KEY_O)
	check(net.dialog,"open connection dialog")
	net.boxes[1].text=args[1]
	if n==0:
		await capture("connect")
		tap(KEY_ENTER)
		check(game.hud.speaker.is_empty(),"create without talking to nearby guest")
		await wait_for(func():return net.connected,"create")
		announce("code",net.room)
	else:
		await wait_for(func():return FileAccess.file_exists(path.path_join("code")),"invite")
		net.boxes[2].text=FileAccess.get_file_as_string(path.path_join("code"))
		click(net.JOIN.get_center())
	await wait_for(func():return net.riders.size()==4 and net.avatars.size()==3,"see three travellers",16000)
	check(not net.dialog,"close dialog on success")
	var starts:=[Vector2(-3.08,-21.56),Vector2(0,-19.92),Vector2(1.54,-21.56),Vector2(0,-21.56)]
	game.foot=Nav.support(starts[n])
	game.camera.follow(game.foot,0.,true)
	check(trip.rail.docked(),"use the shared platform schedule")
	game.simulate(.033)
	check(game.hud.station,"boarding prompt on landing and stairs")
	net.send_position(game.foot,game.player.frame,true)
	await barrier("platform")
	if n!=0:
		await wait_for(func():return net.train_time>n*.68,"observe boarding")
		check(game.hud.station,"window still open")
		await capture("boarding")
	if "late" in args:
		await missed_train()
		return
	tap(KEY_E)
	await wait_for(func():return trip.mode==Trip.Mode.BOARD,"board")
	await wait_for(func():return net.queue!=null,"queue assignment")
	var keys:=[]
	for id in net.queue.order:keys.append(net.riders[id].key)
	var cast:=game.Cast.PLAYERS.keys()
	check(keys==[cast[3],cast[2],cast[1],cast[0]],"nearest first regardless of request order")
	await wait_for(func():return net.service_time>4.95,"everyone through door")
	check(game.player.visible and net.avatars.size()==3 and game.foot.x>1.,"all four remain on board")
	await capture("windows")
	await wait_for(func():return trip.mode==Trip.Mode.ROAM,"arrive",20000)
	await wait_for(func():return net.avatars.size()==3 and net.crowd==4,"same arena")
	check(net.host==(n==0),"first rider hosts")
	await capture("four")
	for i in 18:
		var pos:=trip.arena.hero.position
		game.simulate(.033,-Vector2(pos.x,pos.z).normalized(),true)
		if trip.arena.near_clerk():break
	tap(KEY_E)
	tap(KEY_2)
	if n==0:
		tap(KEY_1)
		await wait_for(func():return trip.mode==Trip.Mode.PREP,"rules")
		click(Vector2(240,547)) # FLASH
		click(Vector2(986,623))
	await wait_for(func():return net.format=="闪电双打","format synchronized")
	if n!=0:
		tap(KEY_2)
		await wait_for(func():return trip.mode==Trip.Mode.PREP,"team editor")
	await capture("before-team")
	click(Vector2(1018,248)) # Temporary per-seat example registration.
	await create_timer(.55).timeout
	await capture("after-team")
	tap(KEY_ESCAPE)
	await wait_for(func():return trip.mode==Trip.Mode.ROAM,"back to reception")
	tap(KEY_ESCAPE)
	await barrier("registered")
	tap(KEY_1)
	await wait_for(func():return net.phase=="SELECT" and trip.mode==Trip.Mode.PLAY,"all ready")
	tap(KEY_1)
	tap(KEY_ENTER)
	await wait_for(func():return net.phase=="BATTLE","four-player doubles")
	tap(KEY_ENTER)
	await create_timer(.4).timeout
	await capture("doubles")
	await barrier("match")
	# Two players leave first. The others receive the retirement replay
	# at the same time as they try to leave the court.
	if n%2==1:await create_timer(.35).timeout
	tap(KEY_ESCAPE)
	tap(KEY_RIGHT)
	tap(KEY_ENTER)
	await wait_for(func():return trip.mode==Trip.Mode.WALK,"return to platform")
	check(net.connected and Nav.can_board(game.foot),"keep lobby on return")
	await barrier("return")
	if n==0:
		tap(KEY_ESCAPE)
		tap(KEY_6)
		tap(KEY_ENTER)
		tap(KEY_5)
		tap(KEY_ENTER)
		game.simulate(.033)
		check(game.hud.menu.page==game.hud.menu.RETURN_TITLE,"prompt before leaving lobby")
		await capture("return-title-online")
		tap(KEY_ESCAPE)
		check(net.connected and not game.hud.choosing,"cancel keeps lobby")
		tap(KEY_ENTER)
		tap(KEY_RIGHT)
		tap(KEY_ENTER)
		check(game.hud.choosing and game.title.visible and not net.bridge and net.avatars.is_empty(),"return closes lobby")
	else:
		tap(KEY_O)
		click(net.JOIN.get_center())
	check(not net.connected and not net.dialog,"exit lobby")
	print("STATION ",n," · ",checks," checks")
	game.free()
	for i in 8:await process_frame
	quit()


func missed_train():
	var net:=game.online
	if n<3:
		tap(KEY_E)
		await wait_for(func():return trip.mode==Trip.Mode.ROAM,"three arrivals",24000)
		check(net.crowd==3,"late player not in this match")
	else:
		await wait_for(func():return net.train_time>5.15,"boarding deadline")
		game.simulate(.033)
		check(not game.hud.station and game.hud.nearby.is_empty(),"hide interaction")
		tap(KEY_E)
		click(Vector2(1169,649))
		check(not trip.busy and net.zone==0,"block both keyboard and mouse")
		await wait_for(func():return net.service_time>7.,"observe departure")
		check(not trip.rail.docked() and not game.hud.station,"train has gone")
		check(absf(game.foot.x)>1.4,"step out of the way even when staying behind")
		await capture("missed")
		await wait_for(func():return net.train==0 and game.hud.station,"next service",15000)
		check(trip.rail.docked(),"next train at platform")
	await barrier("late")
	print("STATION ",n," · late · ",checks," checks")
	game.free()
	for i in 8:await process_frame
	quit()
