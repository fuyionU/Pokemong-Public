## Drawn by the town HUD so the same fonts, wind pattern and input bounds
## apply in both the market and the arena.
extends RefCounted
const Cast=preload("res://actors/cast.gd")
enum { FLOOR, TALK, PREP, EXIT, PAIR, MATE, SURPRISE, EXPLAIN, INVITE }
const ACTIONS:=["选择规则","精灵仓库","队伍配置","训练"]
const CODES:=["RULES","BOX","PARTY","TRAIN"]
const FIRST_MEETING:={
	"hilbert":{
		"player":"小菊儿？还真是你！\n你怎么会在星弧的接待处？",
		"elesa":"星弧请我来拍海报。拍完我就留下来帮忙登记了。\n站在这儿，说不定能碰上几个老对手。瞧，这不就来了？"
	},
	"hilda":{
		"player":"咦，小菊儿？我还以为那是你的立牌呢！\n你怎么跑来当接待员了？",
		"elesa":"立牌可不会替你报名。拍完海报，我看这儿比摄影棚热闹，\n就问他们，接待处还缺不缺人。"
	},
	"cheren":{
		"player":"小菊儿小姐？……等一下。\n我知道您给星弧拍了海报。怎么连报名也归您管了？",
		"elesa":"拍海报是他们请我来的。坐在这儿，可是我自己争取的。\n有谁来参赛，我比解说员还早知道。"
	},
	"bianca":{
		"player":"啊，小菊儿！我还以为自己认错人了。\n你怎么会在这儿呀？",
		"elesa":"我来给星弧拍海报，拍完就留下来帮忙接待了。\n这样你一进门，我就能第一个跟你打招呼呀。"
	}
}
const INVITATION:="那么，%s，要来竞技吗？"
const WELCOME:="嗨，%s。欢迎来星弧。你准备好了吗？"
const LEAVE:=Rect2(1042,32,206,54)
const INTERACT:=Rect2(928,604,320,84)
const BACK:=Rect2(706,524,150,48)
var speech:=preload("res://system/typewriter.gd").new()
var page:=FLOOR
var index:=0
var tip:=""
var until:=0
var game:Node
# The arena introduction is independent of the town's conversation journal.
var history_path:="user://arena-reception.cfg"
var _history:=ConfigFile.new()
signal changed

func restore_visits(trainers:Array) -> void:
	_history.clear()
	for trainer in trainers:_history.set_value("elesa",trainer,true)

func visits() -> Array:
	return Cast.PLAYERS.keys().filter(has_met)

func has_met(trainer:String) -> bool:
	if _history.has_section_key("elesa",trainer):return true
	if not history_path.is_empty() and FileAccess.file_exists(history_path):
		_history.load(history_path)
	return _history.get_value("elesa",trainer,false)

func _remember(trainer:String) -> void:
	_history.set_value("elesa",trainer,true)
	changed.emit()
	if not history_path.is_empty() and _history.save(history_path)!=OK:
		push_warning("无法保存星弧接待记录，本次游戏仍会记住。")

func dialogue(trainer:String) -> String:
	match page:
		SURPRISE:return FIRST_MEETING[trainer].player
		EXPLAIN:return FIRST_MEETING[trainer].elesa
		INVITE:return INVITATION%Cast.PLAYERS[trainer]
		TALK:return WELCOME%Cast.PLAYERS[trainer]
		PREP:
			var rules:="你是房主，这场的规则你来定。" if game.online.host else "规则由房主定，你可以先看一眼。"
			return "还想换谁上场？名单现在改还来得及。\n"+rules
		PAIR:return "有想搭档的人吗？还是交给抽签？\n有人选了「开始！」就不能再换搭档了。"
		MATE:return "你想和谁站在场地的同一边？\n剩下的两位就是你们的对手。"
		EXIT:return "要赶回星涧驿了？\n保存过的配置还在，其他人可以接着打。"
	return ""

func say(text:String) -> void:
	tip=text
	until=Time.get_ticks_msec()+3600

func set_page(to:int,focus:=0) -> void:
	page=to
	index=focus
	speech.start(dialogue(game.player.key))

func go(to:int,focus:=0) -> void:
	set_page(to,focus)
	game.sound.one("dp_button3" if page==FLOOR else "dp_open2")

func back() -> void:
	if page==MATE:go(PAIR)
	elif page==PAIR:go(PREP,ACTIONS.size())
	elif page==PREP:go(TALK,1)
	elif page==FLOOR:go(EXIT)
	else:go(FLOOR)

func count() -> int:
	if page in [SURPRISE,EXPLAIN]:return 1
	if page==PREP:return ACTIONS.size()+int(game.online.doubles)
	if page==MATE:return 3
	return 2

func sync_seats() -> void:
	# A passenger can leave while another player is choosing a partner.
	if not game.online.doubles and page in [PAIR,MATE,PREP]:
		if page!=PREP:set_page(PREP,mini(index,ACTIONS.size()-1))
		else:index=mini(index,ACTIONS.size()-1)
	# A host change can alter the instructions while the menu stays open.
	if page==PREP and speech.text!=dialogue(game.player.key):
		set_page(PREP,index)

func candidates() -> PackedStringArray:
	var net=game.online
	var names:PackedStringArray=net.seats.duplicate()
	names.remove_at(net.seat)
	# Keep keyboard focus on the same trainer when another client shuffles.
	names.sort()
	return names

func display_name(trainer:String) -> String:
	return trainer.replace("_"," ") if "_" in trainer else trainer+" · 电脑"

func row(i:int) -> Rect2:
	if page in [SURPRISE,EXPLAIN]:return Rect2(908,573,324,64)
	return Rect2(908,538-(count()-2)*70+i*70,324,64)

func choose() -> void:
	if speech.reveal():return
	var net=game.online
	var stage=game.journey.arena
	if page==EXIT:
		if index==0:go(FLOOR)
		else:net.bridge.command("RETURN")
		return
	if not stage.near_clerk():return
	var p:Vector3=stage.hero.position
	stage.hero.walk(0.,-Vector2(p.x,p.z).normalized())
	net.send_position(p,stage.hero.frame,true)
	if page==FLOOR:
		go(TALK if has_met(stage.hero.key) else SURPRISE)
	elif page==SURPRISE:go(EXPLAIN)
	elif page==EXPLAIN:
		_remember(stage.hero.key)
		go(INVITE)
	elif page in [INVITE,TALK] and index==0:
		net.bridge.command("START "+net.seats[net.seat^2] if net.doubles and not net.locked else "START")
		game.sound.one("dp_decide")
	elif net.locked:say("先选「取消开始」，就能改队伍和规则。")
	elif page in [INVITE,TALK]:go(PREP)
	elif page==PREP and index==ACTIONS.size():go(PAIR)
	elif page in [PAIR,MATE]:
		if net.ready_count>0:
			say("想换搭档？得先让确认过的人都选「取消开始」。")
		elif page==PAIR and index==0:go(MATE)
		else:
			net.bridge.command("PAIR "+("RANDOM" if page==PAIR else candidates()[index]))
			if page==MATE:go(PAIR)
			game.sound.one("dp_decide")
	else:
		net.bridge.command("OPEN "+CODES[index])
		game.sound.one("dp_decide")

func handle(event:InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo:
		var k:int=event.keycode
		if k==KEY_ESCAPE:back()
		elif k in [KEY_E,KEY_ENTER,KEY_KP_ENTER,KEY_SPACE]:choose()
		elif speech.reading:
			if k>=KEY_1 and k<KEY_1+count():speech.reveal()
		elif page!=FLOOR:
			var step:=int(k in [KEY_DOWN,KEY_S,KEY_RIGHT,KEY_D])-int(k in [KEY_UP,KEY_W,KEY_LEFT,KEY_A])
			if step:
				index=posmod(index+step,count())
				game.sound.one("se_confirm")
			elif k>=KEY_1 and k<KEY_1+count():
				index=k-KEY_1
				choose()
	elif event is InputEventMouseButton and event.pressed:
		if event.button_index==MOUSE_BUTTON_RIGHT:back()
		elif event.button_index==MOUSE_BUTTON_LEFT:
			if page==FLOOR:
				if INTERACT.has_point(event.position):choose()
				elif LEAVE.has_point(event.position):go(EXIT)
			elif BACK.has_point(event.position):back()
			elif speech.reading:
				if game.hud.DIALOGUE.has_point(event.position) or game.hud.REPLIES.has_point(event.position):
					speech.reveal()
			elif page in [SURPRISE,EXPLAIN] and game.hud.DIALOGUE.has_point(event.position):choose()
			else:
				for i in count():
					if row(i).has_point(event.position):
						index=i
						choose()
						break

func paint_teams(ui:Control) -> void:
	var net=game.online
	var y:=row(0).position.y-154
	ui.panel(Rect2(892,y,356,122))
	ui.rule(908,y+61,324)
	for side in 2:
		var top:=y+12+side*60
		var own:bool=side==net.seat%2
		if own:ui.slab(Rect2(908,top,58,38),ui.PINE)
		ui.word("A 队" if side==0 else "B 队",937,top+26,20,ui.WHITE if own else ui.SUB,HORIZONTAL_ALIGNMENT_CENTER)
		for col in 2:
			var seat:=side+col*2
			var label:=display_name(net.seats[seat])+(" (你)" if seat==net.seat else "")
			ui.word(label,1034+col*132,top+26,20,ui.PINE if seat==net.seat else ui.BLACK,HORIZONTAL_ALIGNMENT_CENTER,126)

func paint(ui:Control) -> void:
	var stage=game.journey.arena
	var net=game.online
	var host_name:String=stage.clerk.nameplate
	var crowd:int=net.crowd
	var format:String=net.format
	var summary:="%s  ·  %d 人%s"%[format,crowd," + 电脑" if crowd%2 else ""]
	ui.panel(Rect2(32,32,518,54))
	ui.icon("pin",51,47,24,ui.PINE)
	ui.word("星弧竞技场",85,67)
	ui.rule(231,58,20)
	ui.word(summary,277,66,20,ui.PINE,HORIZONTAL_ALIGNMENT_LEFT,252)
	if page==FLOOR:
		ui.panel(LEAVE)
		ui.word("Esc  返回车站",1145,67,22,ui.BLACK,HORIZONTAL_ALIGNMENT_CENTER)
		var head:Vector3=stage.clerk.art.to_global(Vector3.UP*.84)
		var point:=Vector2.ZERO
		if not stage.camera.is_position_behind(head):
			point=stage.camera.unproject_position(head)
		if Rect2(93,140,1094,460).has_point(point):
			# Keep the nameplate off the player's head when passing behind the desk.
			if stage.hero.position.z<0.:
				var hat:Vector2=stage.camera.unproject_position(stage.hero.position+Vector3.UP*1.7)
				if absf(hat.x-point.x)<160.:point.y=minf(point.y,hat.y)
			ui.panel(Rect2(point.x-88,point.y-46,176,38))
			ui.word("接待员  "+host_name,point.x,point.y-20,19,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER)
		else:
			var vector:Vector3=stage.hero.position
			var dir:=("东" if vector.x<0 else "西") if absf(vector.x)>absf(vector.z) else ("南" if vector.z<0 else "北")
			ui.panel(Rect2(562,32,278,54))
			ui.word("接待处在"+dir+"侧  %d m"%roundi(vector.length()),701,67,20,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER)
		ui.hint("WASD  行走    Shift  快步    靠近中央接待员开始对战")
		if stage.near_clerk():
			ui.panel(INTERACT)
			ui.word(host_name,964,655,24)
			ui.draw_rect(Rect2(1108,621,122,50),ui.BLACK)
			ui.word("E 交谈",1169,654,24,ui.WHITE,HORIZONTAL_ALIGNMENT_CENTER)
	else:
		var labels:=["取消开始" if net.locked else "开始！","准备"]
		var lines:=speech.visible_text.split("\n")
		var first:=lines[0]
		var second:=lines[1] if lines.size()>1 else ""
		var intro:=page in [SURPRISE,EXPLAIN]
		if intro:
			labels=["E  继续"]
		elif page in [INVITE,TALK] and not speech.reading:
			# Match status belongs with the format, outside the spoken greeting.
			var status:="选「开始！」就能和电脑训练家练一场。"
			if net.locked:status="已确认参赛  ·  同车训练家 %d / %d 人已确认"%[net.ready_count,crowd]
			elif crowd>1:status="同车的 %d 人都选「开始！」就开场。"%crowd
			ui.panel(Rect2(824,32,424,54))
			ui.word(status,1036,67,20,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER,392)
		elif page==PREP:
			labels=ACTIONS+["分队"] if net.doubles else ACTIONS
		elif page==PAIR:
			labels=["自由分队","随机分队"]
		elif page==MATE:
			labels=[]
			for trainer in candidates():
				labels.append(display_name(trainer)+("  ·  当前搭档" if trainer==net.seats[net.seat^2] else ""))
		elif page==EXIT:
			labels=["留在这里","返回车站"]
		var portrait:Texture2D=ui.guests[stage.HOST]
		var speaker:=host_name+"  ·  接待员"
		if page==SURPRISE:
			portrait=ui.portraits[Cast.PLAYERS.keys().find(stage.hero.key)]
			speaker=stage.hero.nameplate
		ui.draw_texture_rect(portrait,Rect2(37,198,384,384),false)
		ui.panel(ui.DIALOGUE)
		ui.panel(Rect2(52,486,320,48))
		ui.star(79,510)
		ui.word(speaker,102,519)
		ui.word("Esc  返回",839,554,18,ui.SUB,HORIZONTAL_ALIGNMENT_RIGHT)
		ui.word(first,66,598,24)
		if intro:
			ui.word(second,66,642,24)
		else:
			ui.word(second,66,642,22,ui.PINE)
			ui.wind(Rect2(706,601,152,72),true)
		if speech.reading:
			ui.reading_prompt()
		else:
			if net.doubles and page!=EXIT and not intro:paint_teams(ui)
			ui.panel(Rect2(892,row(0).position.y-16,356,count()*70+26))
			for i in count():
				var r:=row(i)
				if index==i:
					ui.draw_rect(r,ui.BLACK)
					ui.arrow(926,r.get_center().y)
				ui.word(labels[i],952,r.get_center().y+8,24,ui.WHITE if i==index else ui.BLACK,HORIZONTAL_ALIGNMENT_LEFT,266)
	if until>Time.get_ticks_msec():
		ui.panel(Rect2(205,106,870,54))
		ui.word(tip,640,142,22,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER,832)
