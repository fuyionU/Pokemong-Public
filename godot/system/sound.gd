## Map sounds and embedded match share one output. The Java game identifies
## each cue at the same playback step that produced its accompanying image.
extends Node
const Trip=preload("res://system/journey.gd")
const Battle=preload("res://arena/battle.gd")
const Offsets=preload("res://audio/loops.gd").START
const Nav=preload("res://map/walkways.gd")
signal played(key:String)
var game:Node
# An unattended import / geometry check has no playback device.
var output_enabled:=DisplayServer.get_name()!="headless" or "verify-audio" in OS.get_cmdline_user_args()
var muted:=false
var song:=""
var target:=0.
var current:AudioStreamPlayer
var outgoing:AudioStreamPlayer
var archive:ZIPReader
var loops:Dictionary={}
var samples:Dictionary={}
var voices:Array[AudioStreamPlayer2D]=[]
var ambient:Dictionary={}
var resume:Dictionary={}
var previous_mode:=-1
var previous_schedule:=-1.
var previous_time:=0.
var previous_foot:=Vector3.ZERO
var distance:=0.
var stair_wait:=0.
var blocked:=false
var splash_wait:=0.
var clock_wait:=0.
var duck:=0.
var piano:=0.
var day:=false
var day_set:=false
var old_selection:=0
var chat_option:=0
var old_help:=false
var gains:Dictionary={}

func _ready():
	game=get_parent()
	current=AudioStreamPlayer.new()
	outgoing=AudioStreamPlayer.new()
	add_child(current)
	add_child(outgoing)
	for key in ["water","breeze","embers"]:
		var layer:=AudioStreamPlayer.new()
		add_child(layer)
		layer.stream=_stream(key,0)
		layer.volume_linear=0.
		ambient[key]=layer
	play_title()

func play_title():
	previous_foot=game.foot
	previous_schedule=-1.
	distance=0.
	piano=0.
	for layer in ambient.values():
		layer.stop()
		layer.volume_linear=0.
	_set_song("title",.32)

func _exit_tree():
	if archive:archive.close()

func toggle():
	muted=not muted
	if muted:
		current.volume_linear=0.
		outgoing.volume_linear=0.
		for player in ambient.values():player.volume_linear=0.
		for v in voices:v.stop()

func _open_archive():
	if archive:return
	var path:=Battle.jar_path()
	if path.is_empty():return
	var zip:=ZIPReader.new()
	if zip.open(path)!=OK:return
	archive=zip
	if not archive.file_exists("audio/music.tsv"):return
	for line in archive.read_file("audio/music.tsv").get_string_from_utf8().split("\n",false):
		var parts:=line.split("\t")
		if parts.size()==2:loops["music/"+parts[0]]=int(parts[1])

func _stream(key:String,loop_at:=-1) -> AudioStreamWAV:
	if samples.has(key):return samples[key]
	var stream:AudioStreamWAV
	if key.contains("/"):
		_open_archive()
		var path:="audio/"+key+".wav"
		if not archive or not archive.file_exists(path):return null
		stream=AudioStreamWAV.load_from_buffer(archive.read_file(path))
	else:
		stream=load("res://audio/"+key+".wav") as AudioStreamWAV
	if stream==null:return null
	if loop_at>=0:
		stream.loop_mode=AudioStreamWAV.LOOP_FORWARD
		stream.loop_begin=loop_at
		stream.loop_end=roundi(stream.get_length()*stream.mix_rate)
	samples[key]=stream
	return stream

func _set_song(key:String,level:float):
	target=level
	if key==song:return
	var next:AudioStreamWAV
	if not key.is_empty():
		next=_stream(key,Offsets.get(key,loops.get(key,-1)))
		if next==null:return
	if current.playing and song in ["day","night"]:
		resume[song]=current.get_playback_position()
	outgoing.stop()
	var old:=outgoing
	outgoing=current
	current=old
	song=key
	if next:
		current.stream=next
		current.volume_linear=0.
		if output_enabled:current.play(float(resume.get(key,0.)))
		played.emit(key)

func _mix(dt:float):
	duck=maxf(0.,duck-dt)
	var goal:=0. if muted else target*(.60 if duck>0. else 1.)
	if outgoing.playing:
		outgoing.volume_linear=move_toward(outgoing.volume_linear,0.,dt*.50)
		if outgoing.volume_linear<.001:outgoing.stop()
		else:goal*=.22
	if current.playing:
		current.volume_linear=move_toward(current.volume_linear,goal,dt*(1.35 if goal<current.volume_linear else .48))

func one(key:String,gain:=.3,pan:=0.,limit:=0):
	if muted or gain<.004:return
	var stream:=_stream(key)
	if stream==null:return
	if not output_enabled:
		played.emit(key)
		return
	var v:AudioStreamPlayer2D
	for channel in voices:
		if not channel.playing:
			v=channel
			break
	if v==null:
		if voices.size()>=24:return
		v=AudioStreamPlayer2D.new()
		v.max_distance=6400.
		add_child(v)
		voices.append(v)
	v.position=Vector2(640.+pan*590.,360.)
	v.stream=stream
	v.volume_linear=gain
	v.pitch_scale=1.
	v.play()
	if key.begins_with("cry/"):duck=minf(stream.get_length(),1.3)
	var tween:Tween=gains.get(v)
	if tween and tween.is_valid():tween.kill()
	if limit>0 and stream.get_length()>limit*.001:
		tween=create_tween()
		tween.tween_interval(maxf(0.,limit*.001-.055))
		tween.tween_property(v,"volume_linear",0.,.055)
		tween.tween_callback(v.stop)
		gains[v]=tween
	played.emit(key)

func _release_fx():
	for v in voices:v.stop()
	duck=0.

func match_cues(batch:String):
	if game.journey.mode not in [Trip.Mode.PLAY,Trip.Mode.PREP]:return
	for line in batch.split("\n",false):
		var fields:=line.split(" ")
		if fields.size()!=5:continue
		var key:=fields[0]
		if key.contains("..") or key.contains("\\"):continue
		match key:
			"clear":
				_release_fx()
				_set_song("",0.)
			"stop":_set_song("",0.)
			_:
				if key.begins_with("music/"):
					loops[key]=int(fields[4])
					_set_song(key,float(fields[1]))
				elif key.begins_with("fx/") or key.begins_with("cry/"):
					one(key,clampf(float(fields[1]),0.,1.),clampf(float(fields[2]),-1.,1.),clampi(int(fields[3]),0,5000))

func _layer(key:String,gain:float,dt:float):
	var p:AudioStreamPlayer=ambient[key]
	var level:=0. if muted else gain
	if output_enabled and level>.001 and not p.playing:p.play()
	p.volume_linear=move_toward(p.volume_linear,level,dt*.28)
	if level<=.001 and p.volume_linear<=.001:p.stop()

func _near(pos:Vector2,r:float) -> float:
	return 1.-smoothstep(r*.22,r,Nav.xz(game.foot).distance_to(pos))

func _town(dt:float):
	var h:float=game.clock.hour
	var night:=h>=18.75 or h<5.
	if not day_set or game.clock.rate_index<=1 or game.clock.paused:
		day=not night
		day_set=true
	var level:=.34 if day else .42
	if game.clock.phase==2:level*=.79
	if game.clock.phase==4:level*=.63
	if game.hud.speaker!="":level*=.60
	var in_gallery:bool=game.hud.shot>=0
	var step:float=game.foot.distance_to(previous_foot)
	var still:bool=step<.001 and not in_gallery and game.hud.speaker==""
	if still and not day and _near(Vector2(-12.3,-5.8),3.8)>.20:piano+=dt
	else:piano=0.
	_set_song("piano" if piano>=2. else ("day" if day else "night"),level)
	var water:float=(1.-smoothstep(3.,13.,absf(game.foot.x)))*(1.-smoothstep(0.,10.,game.foot.y)*.82)
	var fire:=maxf(_near(Vector2(-10.4,-6.),4.),_near(Vector2(-23.,12.),5.5))
	_layer("water",water*.105,dt)
	_layer("embers",fire*.042,dt)
	_layer("breeze",(.025+.036*water) if game.foot.y>4 else .008,dt)
	if in_gallery or step>1.2:
		previous_schedule=game.stage.props.rail.schedule
		return
	var rail=game.stage.props.rail
	var schedule:float=rail.schedule
	var near_rail:=_near(Vector2(0.,-19.),20.)
	if previous_schedule>=0 and previous_schedule<8.60 and schedule>=8.60 and schedule<=12.:
		one("dp_train03",.44*near_rail,-.23)
	elif previous_schedule>=10. and previous_schedule<=18. and schedule>18.:
		one("dp_train02",.27*near_rail,.29)
	previous_schedule=schedule
	if step>.001:
		distance+=step
		if absf(game.foot.y-previous_foot.y)>.09 and stair_wait<=0.:
			one("dp_kaidan2",.17,0.,720)
			stair_wait=1.22
		if distance>=.735:
			distance=fmod(distance,.735)
			if stair_wait<.4:one("stone"+str(int(game.player.frame)%3),.145)
	elif game.velocity.length()>1. and not blocked:
		one("dp_wall_hit",.17)
		blocked=true
	if step>.001 or game.velocity.length()<.2:blocked=false
	var mill:=_near(Vector2(5.,10.8),8.)
	var jetty:=_near(Vector2(0.,14.),4.)
	if splash_wait<=0. and maxf(mill,jetty)>.18:
		one("pl_water" if mill>jetty else "dp_nami",.088*maxf(mill,jetty),.20,950)
		splash_wait=6.4
	var clock:=_near(Vector2(17.35,-7.33),5.)
	if clock_wait<=0. and clock>.14:
		one("pl_tokei21",clock*.13,.1,1800)
		clock_wait=9.

func _cross(t:float,at:float) -> bool:
	return previous_time<at and t>=at

func tick(dt:float):
	if game.hud.choosing:
		if old_selection!=game.hud.selection:one("se_confirm")
		old_selection=game.hud.selection
		_mix(dt)
		return
	var mode:int=game.journey.mode
	var t:float=game.journey.time
	var entering:=mode!=previous_mode
	if entering:previous_time=-.01
	stair_wait-=dt
	clock_wait-=dt
	splash_wait-=dt
	if old_help!=game.hud.help:one("dp_open2" if game.hud.help else "dp_close2")
	old_help=game.hud.help
	if game.hud.speaker!="" and chat_option!=game.hud.chat.selected:one("se_confirm",.21)
	chat_option=game.hud.chat.selected
	if mode not in [Trip.Mode.WALK,Trip.Mode.WAIT,Trip.Mode.READY,Trip.Mode.RETURN]:
		for key in ambient:_layer(key,0.,dt)
	match mode:
		Trip.Mode.WALK,Trip.Mode.WAIT,Trip.Mode.READY,Trip.Mode.RETURN:
			if entering and mode==Trip.Mode.RETURN:
				previous_schedule=12.
				day_set=false
				piano=0.
			_town(dt)
		Trip.Mode.BOARD:
			if entering:
				one("dp_train04",.51)
				_open_archive()
			if _cross(t,.43):one("dp_door_open",.33)
			if _cross(t,5.):one("dp_door_close",.33)
			if _cross(t,Trip.Motion.EXPRESS_START):one("dp_train02",.49,.24)
			if t>=Trip.Motion.EXPRESS_START:target=move_toward(target,0.,dt*.145)
			if _cross(t,8.85):_stream("music/lobby",loops.get("music/lobby",-1))
		Trip.Mode.ARRIVE:
			if entering:
				_release_fx()
				_set_song("music/lobby",.31)
		Trip.Mode.ROAM:
			if entering:_set_song("music/lobby",.31)
		Trip.Mode.LEAVE:
			if entering:
				_release_fx()
				_set_song("",0.)
				previous_schedule=12.
	_mix(dt)
	previous_time=t
	previous_mode=mode
	previous_foot=game.foot
