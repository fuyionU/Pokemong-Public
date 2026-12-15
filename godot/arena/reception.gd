## Drawn by the town HUD so the same fonts, wind pattern and input bounds
## apply in both the market and the arena.
extends RefCounted
enum { FLOOR, TALK, PREP, EXIT }
const ACTIONS:=["选择规则","精灵仓库","队伍配置","训练"]
const CODES:=["RULES","BOX","PARTY","TRAIN"]
const LEAVE:=Rect2(1042,32,206,54)
const INTERACT:=Rect2(928,604,320,84)
const BACK:=Rect2(706,524,150,48)
var page:=FLOOR
var index:=0
var tip:=""
var until:=0
var game:Node

func say(text:String) -> void:
	tip=text
	until=Time.get_ticks_msec()+3600

func go(to:int,focus:=0) -> void:
	page=to
	index=focus
	game.sound.one("dp_button3" if page==FLOOR else "dp_open2")

func back() -> void:
	if page==PREP:go(TALK,1)
	elif page==FLOOR:go(EXIT)
	else:go(FLOOR)

func count() -> int:
	return 4 if page==PREP else 2

func row(i:int) -> Rect2:
	return Rect2(908,538-(count()-2)*70+i*70,324,64)

func choose() -> void:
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
	if page==FLOOR:go(TALK)
	elif page==TALK and index==0:
		net.bridge.command("START")
		game.sound.one("dp_decide")
	elif net.locked:say("先取消开始，再调整队伍或规则。")
	elif page==TALK:go(PREP)
	else:
		net.bridge.command("OPEN "+CODES[index])
		game.sound.one("dp_decide")

func handle(event:InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo:
		var k:int=event.keycode
		if k==KEY_ESCAPE:back()
		elif k in [KEY_E,KEY_ENTER,KEY_KP_ENTER,KEY_SPACE]:choose()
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
			else:
				for i in count():
					if row(i).has_point(event.position):
						index=i
						choose()
						break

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
		var point:Vector2=stage.camera.unproject_position(stage.clerk.position+Vector3.UP*1.78)
		if Rect2(93,140,1094,460).has_point(point):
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
		var first:="想好了吗？准备好就选「开始！」吧。"
		var second:="你可以先调整阵容和训练计划。"
		if net.locked:
			first="已确认参赛，正在等其他训练家。"
			second="本班列车已有 %d / %d 人确认。"%[net.ready_count,crowd]
		elif crowd>1:second="同班的 %d 位训练家都确认后就开战。"%crowd
		else:second="这场由电脑训练家陪你练习。"
		if page==PREP:
			labels=ACTIONS
			first="要为这场比赛做什么准备？"
			second="你是本场房主，可以选择规则。" if net.host else "规则由本场房主选择，你可以查看详情。"
		elif page==EXIT:
			labels=["留在这里","返回车站"]
			first="现在要回星涧驿吗？"
			second="已保存的配置会保留，同行的训练家可以继续比赛。"
		ui.draw_texture_rect(ui.guests[stage.HOST],Rect2(37,198,384,384),false)
		ui.panel(ui.DIALOGUE)
		ui.panel(Rect2(52,486,320,48))
		ui.star(79,510)
		ui.word(host_name+"  ·  接待员",102,519)
		ui.word("Esc  返回",839,554,18,ui.SUB,HORIZONTAL_ALIGNMENT_RIGHT)
		ui.word(first,66,598,24)
		ui.word(second,66,642,22,ui.PINE)
		ui.wind(Rect2(706,601,152,72),true)
		ui.panel(Rect2(892,row(0).position.y-16,356,count()*70+26))
		for i in count():
			var r:=row(i)
			if index==i:
				ui.draw_rect(r,ui.BLACK)
				ui.arrow(926,r.get_center().y)
			ui.word(labels[i],952,r.get_center().y+8,24,ui.WHITE if i==index else ui.BLACK)
	if until>Time.get_ticks_msec():
		ui.panel(Rect2(205,106,870,54))
		ui.word(tip,640,142,22,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER,832)
