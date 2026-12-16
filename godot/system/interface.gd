## Map, character selection and dialogue in the 1280 × 720 logical viewport.
extends Control

const TRAINER_ORBIT=preload("res://art/menu/orbit-trainer.svg")
const PIXELS=preload("res://art/fonts/fusion-pixel-12px-monospaced-zh_hans.ttf")
const Clock=preload("res://system/day_cycle.gd")
const Cast=preload("res://actors/cast.gd")
const Resident=preload("res://actors/resident.gd")
const Conversation=preload("res://actors/conversation.gd")
const Menu=preload("res://system/travel_menu.gd")
const TITLES:=["西桥门","灯石桥","水岸灯台","星纹夜市","双段石阶","琴手街","站钟前庭","听车步道","水车磨坊","两岸全景","原稿全景"]
const GALLERY=preload("res://system/camera_rig.gd").GALLERY
const GUIDE:=[
	["Esc","打开旅行菜单 / 返回上一级"],["WASD / 方向键","行走或选择"],["Shift","快步 / 对话中按住快读"],
	["E / 空格 / 回车","交谈、显示全文、登车或确认"],["1  2  3  4  5","清晨、正午、黄昏、入夜、深夜"],
	["T  /  P","时钟倍率 / 暂停或继续时钟"],["F  /  ←  →","定点取景 / 切换地点"],
	["C   L   M","切换景深、灯火、雾气"],["J","前往站台"],["G  N  B","演示主路、北环、南环"],
	["R","回到夜市"],["H  /  I","隐藏画面文字 / 操作说明"],["0  /  V  /  F8","原稿机位 / 原稿光照 / 静音"]
]
const WHITE:=Color.WHITE
const BLACK:=Color.BLACK
const PINE:=Color("284c34")
const SUB:=Color("50564f")
const LINE:=Color("d4dad2")
const CONFIRM:=Rect2(922,536,208,56)
const CONFIRM_LABEL:="Press Enter"
const CONFIRM_SIZE:=24
const REPLIES:=Rect2(892,522,356,166)
const DIALOGUE:=Rect2(32,522,840,166)
const EXIT_CHAT:=Rect2(734,524,126,46)
const DEPART:=Rect2(994,628,254,60)
const MENU_BTN:=Rect2(32,636,162,52)
const HELP_BACK:=Rect2(740,619,220,60)
var clock:Clock
var help:=false
var clean:=false
var shot:=-1
var seconds:=0.
var started:=0.
var message:=""
var message_until:=0.
var nearby:=""
var chat:=Conversation.new()
var speaker:String:
	get:return Cast.GUESTS.get(chat.guest,"")
var trainer:=""
var choosing:bool:
	get:return trainer.is_empty()
var selection:=0
var menu_time:=0.
var portraits:Array[Texture2D]=[]
var guests:Dictionary={}
var walkers:Dictionary={}
var sprites:Dictionary={}
var contact:Resident
var anchor:=Vector2.ZERO
var walking:=false
var source_lighting:=false
var station:=false
var waiting:=false
var patterned:=true
var menu:=Menu.new()

func init(c:Clock):
	clock=c
	for id in Cast.PLAYERS:
		portraits.append(load("res://art/cast/%s.png"%id))
		walkers[id]=load("res://art/cast/%s_sheet.png"%id)
	for id in Cast.GUESTS:
		if id!="professor_juniper":guests[id]=load("res://art/cast/%s.png"%id)
	walkers.professor_juniper=load("res://art/cast/professor_juniper_sheet.png")
	for id in Menu.ICONS+["pin","sun","moon","train","clock","wind","breeze","dex","check"]:
		sprites[id]=load("res://art/menu/%s.png"%id)
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter=Control.MOUSE_FILTER_IGNORE
	texture_filter=CanvasItem.TEXTURE_FILTER_NEAREST

func say(label:String):
	message=label
	message_until=seconds+1.86

func width_of(text:String,px:int)->float:
	return PIXELS.get_string_size(text,HORIZONTAL_ALIGNMENT_LEFT,-1,px).x

func word(text:String,x:float,y:float,px:=24,col:=BLACK,align:=HORIZONTAL_ALIGNMENT_LEFT,max_w:=0):
	while max_w>0 and px>12 and width_of(text,px)>max_w:px-=1
	if align!=HORIZONTAL_ALIGNMENT_LEFT:
		x-=width_of(text,px)*(.5 if align==HORIZONTAL_ALIGNMENT_CENTER else 1.)
	draw_string(PIXELS,Vector2(x,y).round(),text,HORIZONTAL_ALIGNMENT_LEFT,-1,px,col)

func slab(r:Rect2,color:Color):
	var p:=r.position
	var s:=r.size
	draw_rect(Rect2(p+Vector2(8,0),s-Vector2(16,0)),color)
	for dx in [0.,s.x-8.]:
		draw_rect(Rect2(p+Vector2(dx,8),Vector2(8,s.y-16)),color)
		draw_rect(Rect2(p+Vector2(dx+(4 if dx==0 else 0),4),Vector2(4,s.y-8)),color)

func panel(r:Rect2):
	slab(Rect2(r.position+Vector2(0,3),r.size),Color("0000004d"))
	slab(r,WHITE)
	draw_rect(Rect2(r.position.x+8,r.end.y-2,r.size.x-16,2),LINE)

func icon(id:String,x:int,y:int,size:=32,col:=WHITE):
	draw_texture_rect(sprites[id],Rect2(x,y,size,size),false,col)

func wind(r:Rect2,wide:=false):
	if patterned:draw_texture_rect(sprites["breeze" if wide else "wind"],r,false)

func walker(id:String,x:int,y:int,size:=64):
	draw_texture_rect_region(walkers[id],Rect2(x,y,size,size),Rect2(96,0,32,32))

func arrow(x:int,y:int):
	for i in 4:draw_rect(Rect2(x+3*i,y-10+i*3,3,21-6*i),WHITE)

func star(x:int,y:int):
	for i in 3:
		draw_rect(Rect2(x-2-i*3,y-8+3*i,4+i*6,16-i*6),PINE)

func rule(x:int,y:int,w:int):
	draw_rect(Rect2(x,y,w,1),LINE)

func card_rect(i:int)->Rect2:
	return Rect2(634,220+i*70,496,70)

func response_rect(i:int)->Rect2:
	return Rect2(908,538+i*70,324,64)

func prompt_rect()->Rect2:
	if station:return Rect2(812,604,436,84)
	var w:=66+nearby.length()*22
	return Rect2(clampf(anchor.x-roundf(w*.5),8,1272-w),clampf(anchor.y-54,98,564),w,44)

func _draw():
	if not clock:return
	var game:=get_parent()
	if game.departure and game.departure.playing:
		if modulate.a>0.:draw_selection()
		return
	if choosing:
		if game.title and game.title.visible and not game.title.revealing:
			if help:draw_help()
			elif menu.visible:menu.paint(self,game)
			else:game.title.paint(self)
		else:draw_selection()
		return
	if game.journey.mode==game.journey.Mode.ROAM:
		game.journey.desk.paint(self)
		return
	if game.online.dialog:
		game.online.paint(self)
		return
	if help:
		draw_help()
		return
	if menu.visible:
		if menu.page==Menu.HOME:
			draw_location()
			if not game.saves.warning.is_empty():
				panel(Rect2(32,106,838,59))
				word(game.saves.warning,54,143,20,PINE)
		menu.paint(self,get_parent())
		return
	if speaker!="":
		draw_dialogue()
		return
	if clean:return
	draw_location()
	if shot<0:game.online.paint(self)
	if game.online.train!=0 and shot<0:
		var net=game.online
		if net.delay<0.:
			var label:="星涧驿内的玩家%d / %d个已准备"%[net.station_ready,net.station_total]
			var w:=width_of(label,20)+32
			slab(Rect2(640-w*.5,490,w,38),Color("0a151dd9"))
			word(label,640,516,20,WHITE,HORIZONTAL_ALIGNMENT_CENTER)
			if net.zone==1:
				hint("Esc  取消准备")
				if net.departure_host:
					panel(DEPART)
					word("Enter   直接出发",DEPART.get_center().x,666,24,PINE,HORIZONTAL_ALIGNMENT_CENTER)
				return
		else:
			panel(Rect2(456,32,368,54))
			var state:="正在登车" if net.service_time<net.Motion.EXPRESS_START else "列车已发车"
			var label:="%s    下班车 %d 秒"%[state,maxi(0,ceili(net.Motion.NEXT_SERVICE-net.service_time))]
			word(label,640,68,22,PINE,HORIZONTAL_ALIGNMENT_CENTER)
	if message_until>seconds:
		var w:=clampf(width_of(message,21)+54,170,786)
		var cx:=410 if station else 640
		panel(Rect2(cx-w*.5,571 if station else 628,w,52))
		word(message,cx,604 if station else 661,21,PINE,HORIZONTAL_ALIGNMENT_CENTER,w-24)
	elif shot>=0:
		hint("← → 机位    1–5 时段    V 光照 · %s    P 暂停    F 返回"%("Blender" if source_lighting else "经典"))
	elif waiting:
		var eta:=ceili(game.journey.rail.time_to_stop())
		if game.journey.requested:hint("正在确认登车…")
		elif eta>0:hint("下班车还有 %d 秒到站     Esc 取消候车"%eta)
		else:hint("列车已停稳     Esc 取消候车")
	elif walking:hint("Esc  停止自动行走")
	elif seconds-started<7. and not station:hint("Esc  菜单     WASD 行走     E 交谈     J 前往站台     I 帮助")
	else:hint("Esc  菜单" if station else "Esc  菜单      J  前往站台")
	if nearby!="" and shot<0 and not walking and not waiting:
		var r:=prompt_rect()
		panel(r)
		if station:
			icon("train",838,629,32,PINE)
			word("星弧竞技场",886,641)
			word("竞技场专列 · 联机" if game.online.connected and not game.online.solo else "竞技场专列 · 单人",886,668,16,SUB)
			wind(Rect2(1052,644,52,42),true)
			draw_rect(Rect2(1108,621,122,50),BLACK)
			word("E 登车",1169,654,24,WHITE,HORIZONTAL_ALIGNMENT_CENTER)
		else:
			word("E",r.position.x+17,r.position.y+30,24,PINE)
			word(nearby,r.position.x+46,r.position.y+29,21)

func hint(label:String):
	panel(Rect2(32,636,maxf(MENU_BTN.size.x,width_of(label,20)+42),52))
	word(label,53,669,20)

func draw_location():
	var title:String="星涧驿站台" if station else "星涧驿"
	if shot>=0:title="%02d / %s"%[shot+1,TITLES[shot]]
	var divider:=104+int(width_of(title,24))
	var suffix:="暂停" if clock.paused else ("× %d"%Clock.RATES[clock.rate_index] if clock.rate_index!=0 else "")
	panel(Rect2(32,32,divider+128+(72 if suffix else 0),54))
	icon("pin",49,47,24,PINE)
	word(title,84,67)
	draw_rect(Rect2(divider,45,1,28),LINE)
	icon("moon" if clock.phase>=3 else "sun",divider+17,47,24,PINE)
	word(clock.label(),divider+54,67)
	if suffix:word(suffix,divider+136,66,19,PINE)

func draw_selection():
	draw_rect(Rect2(0,0,1280,720),Color("0a0b0c92"))
	var nameplate:String=Cast.PLAYERS.values()[selection]
	# All restored PNGs are 128 square. Align the lower cut line at y=96.
	var cx:int=[47,64,64,64][selection]
	draw_texture_rect(portraits[selection],Rect2(331-4*cx,82,512,512),false)
	panel(Rect2(96,466,468,84))
	star(189,508)
	star(470,508)
	word(nameplate,330,522,36,BLACK,HORIZONTAL_ALIGNMENT_CENTER)
	var sheet:=Rect2(590,90,584,540)
	panel(sheet)
	if patterned:draw_texture(TRAINER_ORBIT,sheet.position)
	word("TRAINER",634,141,18,PINE)
	word("%02d  /  04"%(selection+1),1130,141,18,PINE,HORIZONTAL_ALIGNMENT_RIGHT)
	word("选择训练家",634,194,36)
	for i in portraits.size():
		var r:=card_rect(i)
		var on:=selection==i
		if on:
			draw_rect(r,BLACK)
			arrow(1096,r.get_center().y)
		else:rule(634,r.end.y-1,181)
		walker(Cast.PLAYERS.keys()[i],652,r.position.y+3)
		word(Cast.PLAYERS.values()[i],738,r.position.y+43,24,WHITE if on else BLACK)
	var continued:bool=get_parent().saves.trips.has(Cast.PLAYERS.keys()[selection])
	word("继续上次旅行" if continued else "↑ ↓  选择",634,568,20,SUB)
	draw_rect(CONFIRM,LINE,false,1)
	word(CONFIRM_LABEL,CONFIRM.get_center().x,CONFIRM.get_center().y+8,CONFIRM_SIZE,BLACK,HORIZONTAL_ALIGNMENT_CENTER)
	word("1 – 4  快选",634,600,16,SUB)

func end_conversation():
	if contact:contact.frame=contact.front_frame
	contact=null
	chat.finish()

func reading_prompt():
	panel(REPLIES)
	draw_rect(response_rect(0),BLACK)
	arrow(926,570)
	word("E  显示全文",952,578,24,WHITE)
	word("按住 Shift 快读",1070,650,20,SUB,HORIZONTAL_ALIGNMENT_CENTER)

func draw_dialogue():
	var id:=chat.guest
	# Never apply the old 64-row mask. The extra 32 rows include the restored hair and hats.
	if guests.has(id):draw_texture_rect(guests[id],Rect2(37,198,384,384),false)
	else:walker(id,61,341,144)
	panel(DIALOGUE)
	panel(Rect2(52,486,320,48))
	star(79,510)
	word(speaker,102,519)
	word("Esc  离开",839,554,18,SUB,HORIZONTAL_ALIGNMENT_RIGHT)
	var lines:=chat.speech.visible_text.split("\n")
	var longest:=0.
	for line in chat.line.split("\n"):longest=maxf(longest,width_of(line,24))
	var room:=minf(190.,770.-longest)
	if room>=76.:wind(Rect2(866-room,680-room*.48,room,room*.48),true)
	for i in lines.size():word(lines[i],66,600+41*i,24,BLACK,HORIZONTAL_ALIGNMENT_LEFT,772)
	if chat.speech.reading:
		reading_prompt()
		return
	panel(REPLIES)
	if chat.options.is_empty():
		draw_rect(Rect2(908,571,324,68),BLACK)
		arrow(930,605)
		word("E  结束交谈",965,613,24,WHITE)
	for i in chat.options.size():
		var r:=response_rect(i)
		var on:=i==chat.selected
		if on:
			draw_rect(r,BLACK)
			arrow(926,r.get_center().y)
		word(chat.options[i],952,r.get_center().y+8,24,WHITE if on else BLACK,HORIZONTAL_ALIGNMENT_LEFT,268)

func draw_help():
	draw_rect(Rect2(0,0,1280,720),Color("080b1680"))
	panel(Rect2(300,44,680,632))
	word("星涧驿",340,101,36)
	word("操作说明",942,101,20,PINE,HORIZONTAL_ALIGNMENT_RIGHT)
	rule(340,126,602)
	for i in GUIDE.size():
		word(GUIDE[i][0],342,161+35*i,20,PINE)
		word(GUIDE[i][1],568,161+35*i,20)
	rule(340,613,602)
	wind(Rect2(350,619,134,55),true)
	word("I  /  Esc   收起",942,652,20,SUB,HORIZONTAL_ALIGNMENT_RIGHT)
