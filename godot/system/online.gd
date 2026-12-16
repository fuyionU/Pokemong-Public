## Godot owns the map. The embedded Java client keeps the same TCP connection
## from the invitation screen through the trip, team editor and match.
extends RefCounted
const Battle=preload("res://arena/battle.gd")
const Resident=preload("res://actors/resident.gd")
const Motion=preload("res://map/train_motion.gd")
const Boarding=preload("res://map/boarding.gd")
const Nav=preload("res://map/walkways.gd")
const BTN:=Rect2(944,32,304,54)
const CREATE:=Rect2(386,456,244,60)
const JOIN:=Rect2(650,456,244,60)
const CLOSE:=Rect2(772,166,122,48)
var game:Node
var bridge:Battle
var dialog:=false
var boxes:Array[LineEdit]=[]
var room:=""
var solo:=false
var me:=-1
var group:=0
var zone:=0
var riders:Dictionary={}
var avatars:Dictionary={}
var train:=0
var elapsed:=-1.
var received:=0
var train_time:float:
	get:return -1. if train==0 else elapsed+(Time.get_ticks_msec()-received)*.001
# Registration time is separate from the door clock. A late registration
# never shortens anyone's walk. Sample once per frame for all avatars.
var delay:=-1.
var service_time:=0.
var queue:Boarding
var waiting:Dictionary={}
var yielding:=false
var boarding:bool:
	get:return train==0 or delay<0.
var departure_host:=false
var station_ready:int:
	get:
		var total:=0
		for p in riders.values():
			if p.zone==1 and p.group==train:total+=1
		return total
var station_total:int:
	get:
		var total:=0
		for p in riders.values():
			if p.zone==0 or (p.zone==1 and p.group==train):total+=1
		return total
var cooldown:=0.
var last_position:=""
var status:=""
var format:=""
var phase:=""
var round_number:=0
var locked:=false
var ready_count:=0
var host:=false
# Seats A1, B1, A2, B2 are independent of both lobby IDs and boarding order.
var seats:=PackedStringArray()
var seat:=-1
var doubles:bool:
	get:return seats.size()==4
var connected:bool:
	get:return not room.is_empty()
var crowd:int:
	get:
		var total:=0
		for p in riders.values():
			if p.group==group:total+=1
		return total

func setup(owner:Node) -> void:
	game=owner
	for i in 3:
		var box:=LineEdit.new()
		box.position=[Vector2(386,275),Vector2(746,275),Vector2(386,379)][i]
		box.size=Vector2([340,148,508][i],50)
		box.max_length=120 if i==0 else 5
		box.text=["127.0.0.1","24680",""][i]
		box.placeholder_text="输入五位房号，创建时留空" if i==2 else ""
		box.add_theme_font_override("font",game.hud.PIXELS)
		box.add_theme_font_size_override("font_size",22)
		var style:=StyleBoxFlat.new()
		style.bg_color=Color("f1f5ef")
		style.content_margin_left=14
		style.border_width_bottom=2
		style.border_color=Color("829888")
		box.add_theme_stylebox_override("normal",style)
		box.add_theme_color_override("font_color",Color.BLACK)
		box.add_theme_color_override("font_placeholder_color",Color("65736b"))
		box.add_theme_color_override("caret_color",Color.BLACK)
		box.text_submitted.connect(func(_value):submit(not boxes[2].text.is_empty()))
		box.hide()
		game.hud.add_child(box)
		boxes.append(box)

func toggle() -> void:
	dialog=not dialog
	status=""
	game.stop_demo()
	game.sound.one("dp_open2" if dialog else "dp_close2")
	for box in boxes:box.visible=dialog and not connected
	if not dialog and bridge and not connected:disconnect_room()

func submit(join:bool) -> void:
	if bridge:return
	var addr:=boxes[0].text.strip_edges()
	var port:=boxes[1].text.to_int()
	var code:=boxes[2].text.strip_edges() if join else "NEW"
	if addr.is_empty() or port<1 or port>65535:
		status="请填写服务器地址和有效端口"
		return
	if join and (code.length()!=5 or not code.is_valid_int() or code.to_int()<10000):
		status="请填写五位房号"
		return
	open(addr,port,code)

func open(addr:String,port:int,code:String) -> void:
	if bridge:return
	if Battle.jar_path().is_empty():
		status="找不到 StarIsles.jar，请先构建对战包"
		return
	solo=code=="SOLO"
	status="正在连接…"
	bridge=Battle.new()
	game.journey.add_child(bridge)
	bridge.snapshot.connect(_snapshot)
	bridge.ended.connect(_failed)
	bridge.audio_batch.connect(game.sound.match_cues)
	bridge.start(game.player.key,addr,port,code)

func disconnect_room() -> void:
	if bridge:
		bridge._shutdown()
		bridge.queue_free()
		bridge=null
	for actor in avatars.values():
		if is_instance_valid(actor):actor.queue_free()
	avatars.clear()
	riders.clear()
	room=""
	me=-1
	zone=0
	group=0
	departure_host=false
	_sync_train(0,-1.)
	locked=false
	seats.clear()
	seat=-1
	last_position=""
	game.stage.props.rail.charter=false
	game.stage.shared_platform=false

# Adopt the shared service only on entry or under the return fade.
func place_service() -> void:
	if solo or not connected:return
	var rail:Motion=game.stage.props.rail
	game.stage.shared_platform=true
	rail.charter=false
	rail.preview(12.)
	if train!=0 and delay>=0.:
		rail.express(0.,0.)
		rail.express(service_time,opening(service_time))

func _failed(reason:String) -> void:
	if reason.is_empty():reason="大厅连接已断开"
	disconnect_room()
	status=reason
	if game.journey.busy:game.journey.failed(reason)
	elif not dialog:game.hud.say(reason)

func _snapshot(data:String) -> void:
	var lines:=data.split("\n")
	var info:=lines[0].split("\t")
	if info.size()<8:return
	phase=info[6]
	round_number=int(info[7])
	format=info[1]
	locked=info[2]=="1"
	ready_count=int(info[3])
	host=info[4]=="1"
	seat=int(info[8]) if info.size()>=13 else -1
	seats=info.slice(9,13) if seat>=0 else PackedStringArray()
	game.journey.desk.sync_seats()
	if info[0]=="CLOSED":
		bridge.error=info[5]
		return
	if lines.size()>1:
		var fields:=lines[1].split("\t")
		var fresh:=not connected
		room=fields[1]
		me=int(fields[2])
		_sync_train(int(fields[4]),float(fields[3])*.001)
		riders.clear()
		for i in range(5,fields.size()):
			var row:=fields[i].split(",")
			if row.size()<12:
				_failed("请使用同一版本的星涧驿服务器")
				return
			delay=float(row[9])*.001
			riders[int(row[0])]={"key":row[1],"group":int(row[2]),"zone":int(row[3]),"rank":int(row[10]),"leader":row[11]=="1",
				"point":Vector3(float(row[4]),float(row[5]),float(row[6])),
				"frame":int(row[7]),"since":float(row[8])*.001}
		if not riders.has(me):return
		zone=riders[me].zone
		group=riders[me].group
		departure_host=riders[me].leader
		if train!=0 and delay>=0. and not queue:_plan()
		if fresh:
			place_service()
			if dialog:toggle()
			if not solo:game.hud.say("已进入大厅  "+room+"    J 前往站台")
	game.journey.server_view(info[0],info[5])

func send_position(point:Vector3,frame:int,force:=false) -> void:
	if not connected or zone==1:return
	var line:="POS %.4f %.4f %.4f %d"%[point.x,point.y,point.z,frame]
	if force or last_position!=line:
		bridge.command(line)
		last_position=line

# A late snapshot for the same service cannot roll back the door, camera
# or train clock. Only a new service gets a new time origin.
func _sync_train(id:int,seconds:float) -> void:
	var now:=Time.get_ticks_msec()
	if id==train and id!=0:
		seconds=maxf(seconds,elapsed+(now-received)*.001)
	if train!=id:
		queue=null
		waiting.clear()
		delay=-1.
		service_time=0.
		yielding=false
	train=id
	elapsed=seconds
	received=now

func _plan() -> void:
	var people:Dictionary={}
	var line:=[]
	for id in riders:
		var p:Dictionary=riders[id]
		if p.zone==1 and p.group==train:
			line.append(id)
		elif p.zone!=0 or not Nav.can_board(p.point):continue
		people[id]=p.point
	waiting=people
	line.sort_custom(func(a,b):return riders[a].rank<riders[b].rank)
	queue=Boarding.new(people,line)
	service_time=maxf(0.,train_time-delay)

# Approaching travellers must not walk back through a queue or through
# somebody that just made space for them. Always allow motion away.
func blocked(origin:Vector3,next:Vector3,automatic:bool) -> bool:
	if not connected or next.z>Nav.BOARD_LIMIT or absf(next.x)>4.8:return false
	# A traveller waiting at the edge must not block access to the E prompt.
	if not Nav.can_board(origin):return false
	for id in avatars:
		if not is_instance_valid(avatars[id]) or riders.get(id,{}).get("zone",2)==2:continue
		var p:Vector3=avatars[id].position
		var before:=Nav.xz(origin-p).length()
		var after:=Nav.xz(next-p).length()
		if after>=Boarding.CLEARANCE or after>=before:continue
		# Coincident automatic walks break ties by lobby id at the stairs.
		if automatic and me<id and before<.55:continue
		return true
	return false

func _on_path(id:int) -> bool:
	if not queue or not queue.paths.has(id):return false
	# A newly connected traveller may reuse a disconnected rider's lobby id.
	if id in queue.order:return riders[id].zone==1 and riders[id].group==train
	# A bystander only gives up control until the last necessary sidestep.
	return service_time<=Boarding.ALIGN+queue.paths[id].back().z

func tick(dt:float) -> void:
	if not connected:return
	var trip=game.journey
	var rail:Motion=game.stage.props.rail
	service_time=maxf(0.,train_time-delay) if delay>=0. else 0.
	if zone==0:
		if train!=0 and delay>=0.:
			rail.express(service_time,opening(service_time))
		elif rail.charter:
			rail.express(Motion.NEXT_SERVICE,0.)
			rail.charter=false
		var steer:bool=_on_path(me) and game.hud.shot<0
		if steer or yielding:
			if not yielding:game.stop_demo()
			game.foot=queue.walk(game.player,me,service_time,game.foot)
			if not steer:send_position(game.foot,game.player.frame,true)
		yielding=steer
	cooldown-=dt
	if cooldown<=0.:
		cooldown=.08
		if zone==0 and not yielding and game.hud.shot<0 and (not trip.busy or trip.mode==trip.Mode.WAIT):
			send_position(game.foot,game.player.frame)
		elif zone==2 and trip.mode==trip.Mode.ROAM:
			send_position(trip.arena.hero.position,trip.arena.hero.frame)
	_update_people(dt)

static func opening(t:float) -> float:
	return smoothstep(.25,.84,t)*(1.-smoothstep(5.,5.64,t))

func _update_people(dt:float) -> void:
	var arena=game.journey.arena
	var visible_ids:=[]
	for id in riders:
		if id==me:continue
		var p:Dictionary=riders[id]
		var court:bool=p.zone==2
		if court:
			if zone!=2 or not is_instance_valid(arena) or group!=p.group:continue
		elif zone==2 or (p.zone==1 and train!=p.group):continue
		var parent:Node=arena.people if court else game.stage
		var actor:Resident=avatars.get(id) if is_instance_valid(avatars.get(id)) else null
		if actor and (actor.key!=p.key or actor.get_parent()!=parent):
			actor.queue_free()
			actor=null
		if not actor:
			actor=Resident.new()
			parent.add_child(actor)
			actor.build(p.key,p.point,true)
			actor.paint.set_shader_parameter("hero",0.)
			avatars[id]=actor
		visible_ids.append(id)
		if _on_path(id):
			actor.position=queue.walk(actor,id,service_time,actor.position)
		elif queue and queue.paths.has(id) and id not in queue.order and p.zone==0 and p.point==waiting.get(id):
			# Keep the final sidestep until the new POS arrives, even on a
			# slow connection. The old platform snapshot predates the walk.
			actor.position=queue.point(id,service_time)
			actor.walk(0.,Vector2.UP)
		elif p.zone==1:
			actor.position=waiting.get(id,p.point)
			actor.walk(0.,Vector2.UP)
		else:
			actor.frame=p.frame
			actor.position=actor.position.lerp(p.point,1.-exp(-dt*18.))
		var pose:=Vector3.ZERO if court else Nav.stair_pose(Nav.xz(actor.position))
		actor.face_camera(arena.camera if court else game.camera,0. if court else game.lights.night,0.,pose)
	for id in avatars.keys():
		if id not in visible_ids:
			if is_instance_valid(avatars[id]):avatars[id].queue_free()
			avatars.erase(id)

func handle(event:InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo:
		match event.keycode:
			KEY_ESCAPE:toggle()
			KEY_ENTER,KEY_KP_ENTER:
				if not connected:submit(not boxes[2].text.is_empty())
				else:toggle()
	elif event is InputEventMouseButton and event.pressed and event.button_index==MOUSE_BUTTON_LEFT:
		if CLOSE.has_point(event.position):toggle()
		elif CREATE.has_point(event.position):
			if connected:toggle()
			else:submit(false)
		elif JOIN.has_point(event.position):
			if connected:
				toggle()
				disconnect_room()
				game.hud.say("已离开联机大厅")
			else:submit(true)

func paint(ui:Control) -> void:
	if not dialog:
		ui.panel(BTN)
		ui.icon("train",962,46,26,ui.PINE)
		ui.word("大厅  %s     %d / 4"%[room,riders.size()] if connected and not solo else "O    联机大厅",1005,67,22,ui.PINE)
		return
	ui.draw_rect(Rect2(0,0,1280,720),Color("0a0b0ca8"))
	ui.panel(Rect2(344,130,592,460))
	ui.wind(Rect2(596,130,310,320))
	ui.word("联机大厅",386,207,36)
	ui.word("Esc  返回",894,197,20,ui.SUB,HORIZONTAL_ALIGNMENT_RIGHT)
	ui.rule(386,230,508)
	if connected:
		ui.word("房号   "+room,386,279,26,ui.PINE)
		ui.word("%d / 4"%riders.size(),894,279,22,ui.PINE,HORIZONTAL_ALIGNMENT_RIGHT)
		for id in riders:
			var r:Dictionary=riders[id]
			ui.walker(r.key,386+id*126,309,64)
			ui.word(Resident.Cast.PLAYERS[r.key]+(" · 你" if id==me else ""),386+id*126,406,20)
	else:
		ui.word("服务器地址",386,264,18,ui.PINE)
		ui.word("端口",746,264,18,ui.PINE)
		ui.word("房号",386,368,18,ui.PINE)
	for i in 2:
		var rect:=CREATE if i==0 else JOIN
		if i==0:ui.draw_rect(rect,Color.BLACK)
		else:ui.draw_rect(rect,ui.LINE,false,2)
		ui.word((["继续旅行","退出大厅"] if connected else ["创建大厅","加入大厅"])[i],rect.get_center().x,495,24,Color.WHITE if i==0 else Color.BLACK,HORIZONTAL_ALIGNMENT_CENTER)
	ui.word(status if status else ("每班最多 4 人。按 E 准备，人齐或房主确认后出发。" if connected else "请先启动 Java 局域网服务器，最多 4 人。"),386,558,19,ui.PINE,HORIZONTAL_ALIGNMENT_LEFT,508)
