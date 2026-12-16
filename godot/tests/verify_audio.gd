## Run with --headless --max-fps 60 --script res://tests/verify_audio.gd -- verify-audio [output.wav]
extends SceneTree
const Trip=preload("res://system/journey.gd")
const Nav=preload("res://map/walkways.gd")
var game:Node
var heard:Array[String]=[]
var bad:=0
var count:=0
var epoch:=0
var recorder:=AudioEffectRecord.new()

func _initialize():run.call_deferred()

func check(ok:bool,what:String):
	count+=1
	if not ok:
		push_error(what)
		bad+=1

func tap(key:Key):
	var e:=InputEventKey.new()
	e.pressed=true
	e.keycode=key
	root.push_input(e,true)

func play_for(seconds:float):
	var began:=Time.get_ticks_msec()
	var last:=began
	while (Time.get_ticks_msec()-began)<seconds*1000.:
		await process_frame
		var time:=Time.get_ticks_msec()
		game.simulate(minf(.12,(time-last)*.001))
		last=time

func run():
	game=load("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	var sound=game.sound
	var trip=game.journey
	trip.desk.history_path=""
	check(sound.output_enabled,"pass -- verify-audio")
	epoch=Time.get_ticks_msec()
	sound.played.connect(func(key:String):
		print("SOUND ",Time.get_ticks_msec()-epoch," ",key)
		heard.append(key))
	check(sound.song=="title" and sound.current.stream.loop_begin==0 and absf(sound.current.stream.get_length()-44.57138)<.01,"Jubilife trainer selection")
	tap(KEY_ENTER)
	game.simulate(.04)
	check(sound.song=="night","default night")
	for key in [KEY_1,KEY_2,KEY_3,KEY_4,KEY_5]:
		tap(key)
		game.simulate(.04)
		check(sound.song==("day" if key<=KEY_3 else "night"),"five presets")
	for hour in [4.99,5.,16.25,18.749,18.75,21.,0.]:
		game.clock.seek(hour)
		game.simulate(.04)
		check(sound.song==("day" if hour>=5. and hour<18.75 else "night"),"phase boundary "+str(hour))
	tap(KEY_F8)
	check(sound.muted,"mute")
	tap(KEY_F8)
	check(not sound.muted,"unmute")
	tap(KEY_2)
	game.simulate(.04)
	await play_for(1.)
	check(sound.current.playing and sound.current.stream.mix_rate==44100 and sound.current.stream.loop_begin==334278,"daytime master")
	check(absf(sound.current.stream.get_length()-61.41397)<.01,"trimmed MP3")
	AudioServer.add_bus_effect(0,recorder)
	recorder.set_recording_active(true)
	await play_for(6.)
	tap(KEY_4)
	await play_for(3.8)
	check(sound.song=="night" and sound.current.stream.loop_begin==250914 and not sound.outgoing.playing,"night after crossfade")
	game.foot=Nav.support(Nav.PLATFORM)
	trip.rail.schedule=6.0
	game.simulate(.03)
	await play_for(1.75)
	tap(KEY_E)
	var limit:=Time.get_ticks_msec()+25000
	while trip.mode!=Trip.Mode.ROAM and Time.get_ticks_msec()<limit:await play_for(.05)
	if trip.mode!=Trip.Mode.ROAM:
		push_error("No arena")
		quit(1)
		return
	for i in 20:game.simulate(.033,Vector2.UP)
	tap(KEY_E)
	for i in 2:
		tap(KEY_SPACE)
		tap(KEY_ENTER)
	tap(KEY_SPACE)
	check(trip.desk.page==Trip.Desk.INVITE,"invited to battle")
	tap(KEY_ENTER)
	await play_for(.7)
	check(trip.mode==Trip.Mode.PLAY,"connected Java match")
	var until:=Time.get_ticks_msec()+11000
	while trip.mode==Trip.Mode.PLAY and not heard.has("cry/448") and Time.get_ticks_msec()<until:
		await play_for(.05)
	await play_for(1.13)
	for key in ["dp_train04","dp_door_open","dp_door_close","dp_train02","music/trainer","cry/059","cry/448","fx/DP_TB_START"]:
		check(heard.count(key)==1,key+" once")
	check(heard.count("fx/DP_NAGERU")==2,"two throws")
	tap(KEY_2)
	await play_for(.2)
	tap(KEY_ENTER)
	await play_for(.2)
	tap(KEY_ENTER)
	await play_for(6.)
	check(heard.has("fx/DP_W013B") and heard.has("fx/DP_030") and heard.has("fx/DP_W104"),"Extreme Speed")
	check(heard.has("fx/DP_KOUKA_M"),"neutral damage")
	recorder.set_recording_active(false)
	var stream:=recorder.get_recording()
	check(stream!=null and stream.get_length()>20.,"live mixer record")
	var args:=OS.get_cmdline_user_args()
	if args.size()>1 and stream:check(stream.save_to_wav(args[1])==OK,"save audio")
	AudioServer.remove_bus_effect(0,0)
	# Scroll through the queued actions after the first exchange, then return.
	await play_for(10.)
	tap(KEY_ESCAPE)
	await play_for(.12)
	tap(KEY_DOWN) # 设置 → 离开
	tap(KEY_ENTER)
	tap(KEY_RIGHT)
	await play_for(.12)
	tap(KEY_ENTER)
	await play_for(2.)
	check(trip.mode==Trip.Mode.WALK and sound.song=="night","return to platform")
	tap(KEY_ESCAPE)
	tap(KEY_6)
	tap(KEY_ENTER)
	tap(KEY_5)
	tap(KEY_ENTER)
	tap(KEY_RIGHT)
	tap(KEY_ENTER)
	sound.tick(1.)
	check(sound.song=="title" and sound.current.playing and not sound.outgoing.playing,"return to title music")
	for layer in sound.ambient.values():
		check(not layer.playing,"stop town ambience on title")
	print("AUDIO ",count," checks, ",bad," failures")
	game.free()
	await create_timer(.25).timeout
	quit(1 if bad else 0)
