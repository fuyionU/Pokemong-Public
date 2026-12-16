## Local exploration menu. It displays the supplied practice party without opening a match.
extends RefCounted
const TRAVEL_ORBIT=preload("res://art/menu/orbit-travel.svg")
const Data=preload("res://system/menu_data.gd")
const Nav=preload("res://map/walkways.gd")
const Cast=preload("res://actors/cast.gd")
const Stories=preload("res://actors/stories.gd").STORIES
const AA=preload("res://system/antialiasing.gd")
enum {CLOSED=-2,HOME=-1,PARTY,DEX,BAG,MAP,JOURNAL,SETTINGS,GRAPHICS,ANTIALIASING,RETURN_TITLE,SAVES,IMPORT_CONFIRM,QUIT_GAME}
const LABELS:=["同行队伍","宝可梦图鉴","背包","地图","旅行记录","设置"]
const ICONS:=["party","book","bag","map","journal","gear"]
const SETTINGS_LABELS:=["浅绿风纹","游戏声音","画面","操作说明","返回标题界面"]
const SAVE_ACTIONS:=["导出存档","导入存档","恢复自动备份","打开备份文件夹"]
const RETURN_ACTIONS:=["取消","确认返回"]
const QUIT_ACTIONS:=["取消","确认退出"]
const GRAPHICS_LABELS:=["抗锯齿","景深","雾气","全屏"]
const AA_NOTES:=["保留原始像素边缘","轻量平滑，保留清晰轮廓","减少奔跑时的砖缝闪烁","平滑物体边缘，耗用较多显卡资源"]
const BACK:=Rect2(32,628,188,60)
const PREVIOUS:=Rect2(244,628,128,60)
const NEXT:=Rect2(380,628,128,60)
const ACTION:=Rect2(724,501,310,62)
var page:=CLOSED
var from_title:=false
var visible:bool:
	get:return page!=CLOSED
var focus:=0
var row:=0
var dex_index:=0
var saved_index:=-1

func open(game:Node):
	from_title=game.hud.choosing
	game.velocity=Vector2.ZERO
	game.hud.message_until=0.
	game.sound.one("dp_open2" if from_title else "se_confirm")
	page=SETTINGS if from_title else HOME
	row=0

func back(game:Node):
	game.sound.one("dp_button3")
	if page==QUIT_GAME or (page==SETTINGS and from_title):
		page=CLOSED
		row=0
	elif page==IMPORT_CONFIRM:
		game.saves.pending={}
		page=SAVES
		row=1
	elif page in [RETURN_TITLE,SAVES]:
		page=SETTINGS
		row=SETTINGS_LABELS.size()-1
	elif page==ANTIALIASING:
		page=GRAPHICS
		row=0
	elif page==GRAPHICS:
		page=SETTINGS
		row=2
	elif page==DEX and saved_index>=0:
		dex_index=saved_index
		saved_index=-1
		page=PARTY
	else:
		page=CLOSED if page==HOME else HOME

func count()->int:
	match page:
		HOME:return LABELS.size()
		PARTY:return Data.TEAM.size()
		DEX:return Data.DEX.size()
		SETTINGS:return SETTINGS_LABELS.size()
		SAVES:return SAVE_ACTIONS.size()
		IMPORT_CONFIRM:return 2
		RETURN_TITLE:return RETURN_ACTIONS.size()
		QUIT_GAME:return QUIT_ACTIONS.size()
		GRAPHICS:return GRAPHICS_LABELS.size()
		ANTIALIASING:return AA.LABELS.size()
		JOURNAL:return Cast.GUESTS.size()
	return 1

func step_by(delta:int):
	match page:
		HOME:focus=posmod(focus+delta,count())
		DEX:dex_index=posmod(dex_index+delta,count())
		_:row=posmod(row+delta,count())

func confirm(game:Node):
	if page in [RETURN_TITLE,IMPORT_CONFIRM,QUIT_GAME] and row==0:
		back(game)
		return
	game.sound.one("dp_decide")
	match page:
		HOME:
			page=focus
			row=0
		PARTY:
			saved_index=dex_index
			dex_index=Data.TEAM[row]-1
			page=DEX
		DEX:step_by(1)
		BAG:
			game.lights.lamps_enabled=not game.lights.lamps_enabled
			game.saves.save()
		MAP:
			page=CLOSED
			game.head_to_station()
		JOURNAL:step_by(1)
		SETTINGS:
			match row:
				0:game.hud.patterned=not game.hud.patterned
				1:game.sound.toggle()
				2:
					page=GRAPHICS
					row=0
				3:game.hud.help=true
				4:
					page=SAVES if from_title else RETURN_TITLE
					game.saves.status=""
					row=0
			if page==SETTINGS and row in [0,1]:game.saves.save()
		SAVES:game.saves.choose(row)
		IMPORT_CONFIRM:
			game.saves.install()
			page=SAVES
			row=1
		RETURN_TITLE:game.return_to_title()
		QUIT_GAME:game.quit_game()
		GRAPHICS:
			match row:
				0:
					page=ANTIALIASING
					row=game.antialiasing.mode
				1:game.lights.toggle_focus(false)
				2:game.lights.toggle_mist(false)
				3:game.set_fullscreen(not game.fullscreen)
			if page==GRAPHICS:game.saves.save()
		ANTIALIASING:
			game.antialiasing.select(game.get_viewport(),row)
			game.saves.save()
			page=GRAPHICS
			row=0

func key(game:Node,k:int,direction:int,ok:bool):
	if k==KEY_ESCAPE:back(game)
	elif k==KEY_I or k==KEY_F1:game.hud.help=true
	elif ok:confirm(game)
	elif page==DEX and k in [KEY_LEFT,KEY_A,KEY_RIGHT,KEY_D]:step_by(direction*6)
	elif direction:step_by(direction)
	elif k>=KEY_1 and k<=KEY_6 and k-KEY_1<count():
		var n:=k-KEY_1
		if page==HOME:focus=n
		elif page==DEX:dex_index=mini(6*floori(dex_index/6.)+n,count()-1)
		else:row=n

func item_rect(i:int)->Rect2:
	match page:
		HOME:return Rect2(920,177+i*66,312,60)
		PARTY,DEX,JOURNAL:return Rect2(40,94+i*88,468,80)
		RETURN_TITLE,IMPORT_CONFIRM,QUIT_GAME:return Rect2(366+i*282,374,266,60)
		SETTINGS,SAVES,GRAPHICS:return Rect2(310,208+i*58,660,54)
		ANTIALIASING:return Rect2(310,208+i*72,660,66)
	return ACTION

func click(game:Node,p:Vector2):
	if BACK.has_point(p):
		back(game)
		return
	if page==DEX:
		if PREVIOUS.has_point(p):step_by(-6);return
		if NEXT.has_point(p):step_by(6);return
	for i in mini(count(),6):
		if not item_rect(i).has_point(p):continue
		match page:
			HOME:
				focus=i
				confirm(game)
			SETTINGS,GRAPHICS,ANTIALIASING,RETURN_TITLE,SAVES,IMPORT_CONFIRM,QUIT_GAME:
				row=i
				confirm(game)
			DEX:
				var n:=floori(dex_index/6.)*6+i
				if n<count():dex_index=n
			PARTY,JOURNAL:row=i
			_:confirm(game)
		return

func pet(ui:Control,dex:int,x:int,y:int,sz:int):
	var cell:=dex-1
	ui.draw_texture_rect_region(ui.sprites.dex,Rect2(x,y,sz,sz),Rect2((cell%24)*80,floori(cell/24.)*80,80,80))

func paint(ui:Control,game:Node):
	if page==HOME:
		home(ui)
		return
	ui.draw_rect(Rect2(0,0,1280,720),Color("070a0bc7"))
	ui.panel(BACK)
	ui.word("Esc   返回",62,666)
	match page:
		PARTY,DEX:collection(ui)
		JOURNAL:journal(ui)
		SETTINGS,GRAPHICS,ANTIALIASING,SAVES:settings(ui,game)
		IMPORT_CONFIRM:confirm_import(ui,game)
		RETURN_TITLE,QUIT_GAME:confirm_leave(ui,game)
		BAG,MAP:utility(ui,game)

func home(ui:Control):
	var sheet:=Rect2(904,54,344,612)
	ui.panel(sheet)
	if ui.patterned:ui.draw_texture(TRAVEL_ORBIT,sheet.position)
	ui.walker(ui.trainer,924,74)
	ui.word("TRAINER",1004,93,15,ui.PINE)
	ui.word(Cast.PLAYERS[ui.trainer],1004,136,36)
	ui.star(1212,106)
	ui.rule(924,157,304)
	for i in LABELS.size():
		var r:=item_rect(i)
		var selected:=i==focus
		if selected:
			ui.draw_rect(r,Color.BLACK)
			ui.arrow(1200,r.get_center().y)
		ui.icon(ICONS[i],940,r.position.y+14)
		ui.word(LABELS[i],990,r.position.y+38,24,Color.WHITE if selected else Color.BLACK)
	ui.rule(924,586,304)
	ui.word("同行",927,632,16,ui.SUB)
	for i in Data.TEAM.size():pet(ui,Data.TEAM[i],968+i*42,606,40)
	ui.hint("Esc  收起菜单     ↑ ↓  选择     E  确认")

func heading(ui:Control):
	ui.icon(ICONS[page],42,30)
	ui.word(LABELS[page],92,58,36,Color.WHITE)

func badge(ui:Control,label:String,code:String,x:int,y:int):
	var w:=maxi(46,18+18*label.length())
	ui.draw_rect(Rect2(x,y,w,30),Color(code).lightened(.6),false,1)
	ui.word(label,x+w*.5,y+21,18,Color(code),HORIZONTAL_ALIGNMENT_CENTER)

func collection(ui:Control):
	heading(ui)
	var party:=page==PARTY
	var current:int=Data.TEAM[row]-1 if party else dex_index
	var first:=0 if party else floori(dex_index/6.)*6
	ui.word("06 / 06" if party else "%03d / %03d"%[current+1,Data.DEX.size()],505,55,21,Color.WHITE,HORIZONTAL_ALIGNMENT_RIGHT)
	for i in 6:
		var n:int=Data.TEAM[i]-1 if party else first+i
		if n>=Data.DEX.size():break
		var p:Array=Data.DEX[n]
		var r:=item_rect(i)
		var y:=int(r.position.y)
		var selected:=n==current
		var fg:=Color.WHITE if selected else Color.BLACK
		ui.slab(r,Color.WHITE)
		if selected:
			ui.slab(r.grow(-2),Color.BLACK)
			ui.arrow(56,y+40)
		else:ui.word("%02d"%(i+1),56,y+47,19,ui.SUB)
		pet(ui,p[0],78,y,80)
		ui.word(p[1],173,y+(38 if party else 48),24,fg)
		if party:
			ui.word("%d / %d"%[p[3],p[3]],486,y+36,19,fg,HORIZONTAL_ALIGNMENT_RIGHT)
			ui.draw_rect(Rect2(173,y+52,313,10),Color("519637"))
			for j in 12:ui.draw_rect(Rect2(197+j*24,y+52,1,10),Color("37692d"))
		else:ui.word("No. %03d"%p[0],486,y+47,20,fg,HORIZONTAL_ALIGNMENT_RIGHT)
	if not party:
		ui.panel(PREVIOUS)
		ui.panel(NEXT)
		ui.word("← 上页",264,666,21)
		ui.word("下页 →",400,666,21)
	else:ui.word("↑ ↓  切换    E  查图鉴",256,665,20,Color.WHITE)
	var p:Array=Data.DEX[current]
	ui.panel(Rect2(548,24,708,672))
	ui.word("No. %03d"%p[0],580,98,20,ui.SUB)
	ui.word(p[1],684,102,36,Color.BLACK,HORIZONTAL_ALIGNMENT_LEFT,223)
	ui.word("Lv. 50",919,98,21,ui.SUB)
	for j in p[2].size():badge(ui,p[2][j][0],p[2][j][1],1218-(p[2].size()-j)*84,76)
	ui.rule(580,127,644)
	ui.wind(Rect2(958,123,284,330))
	ui.draw_set_transform(Vector2(901,424),0,Vector2(1,.08))
	ui.draw_circle(Vector2.ZERO,111,Color("17251722"))
	ui.draw_set_transform(Vector2.ZERO,0)
	pet(ui,p[0],741,120,320)
	ui.word("特性",582,370,18,ui.SUB)
	ui.word(p[4],582,406,24,Color.BLACK,HORIZONTAL_ALIGNMENT_LEFT,148)
	ui.rule(580,464,644)
	ui.word("招式",582,504)
	ui.word("专列练习队伍" if party else "基础形态  ·  默认配置",1222,501,18,ui.SUB,HORIZONTAL_ALIGNMENT_RIGHT)
	for j in p[5].size():
		var m:Array=p[5][j]
		var x:int=580+(j%2)*332
		var y:=525+floori(j/2.)*67
		badge(ui,m[1],m[2],x,y+10)
		ui.word(m[0],x+84,y+33,22,Color.BLACK,HORIZONTAL_ALIGNMENT_LEFT,140)
		ui.word("PP %d/%d"%[m[3],m[3]],x+310,y+32,17,ui.SUB,HORIZONTAL_ALIGNMENT_RIGHT)
		ui.rule(x,y+57,310)

func journal(ui:Control):
	heading(ui)
	for i in Cast.GUESTS.size():
		var guest:String=Cast.GUESTS.keys()[i]
		var r:=item_rect(i)
		ui.slab(r,Color.BLACK if row==i else Color.WHITE)
		if row==i:ui.arrow(56,r.get_center().y)
		var col:=Color.WHITE if row==i else Color.BLACK
		ui.word(Cast.GUESTS[guest],92,r.position.y+49,24,col)
		ui.word("已交谈" if ui.chat.visited(guest) else "尚未交谈",480,r.position.y+47,18,col,HORIZONTAL_ALIGNMENT_RIGHT)
	var id:String=Cast.GUESTS.keys()[row]
	ui.panel(Rect2(548,94,700,520))
	ui.wind(Rect2(975,180,237,340))
	ui.word(Cast.GUESTS[id],592,174,36)
	ui.word(Stories[id].role,592,221,21,ui.PINE)
	if ui.guests.has(id):ui.draw_texture_rect(ui.guests[id],Rect2(581,235,384,384),false)
	else:ui.walker(id,623,315,192)
	ui.rule(591,524,601)
	ui.word("本次旅行    第 %d 天     %s"%[ui.clock.days+1,ui.clock.label()],592,578,20,ui.SUB)

func settings(ui:Control,game:Node):
	var aa:AA=game.antialiasing
	var title:="设置"
	var labels:=SETTINGS_LABELS.duplicate()
	if from_title:labels[4]="存档管理"
	var values:=["开" if ui.patterned else "关","关" if game.sound.muted else "开","调整","查看",""]
	var hint:="↑ ↓  选择      E / 回车  确认"
	if page==SAVES:
		title="存档管理"
		labels=SAVE_ACTIONS
		values=["保存为 ZIP","从 ZIP 读取","选择备份","查看"]
		hint=game.saves.status
		if hint.is_empty():hint="含所有训练家进度、游戏设置和本机队伍"
	elif page==GRAPHICS:
		title="设置  /  画面"
		labels=GRAPHICS_LABELS
		values=[AA.LABELS[aa.mode],"开" if game.lights.dof else "关","开" if game.lights.mist_enabled else "关","开" if game.fullscreen else "关"]
	elif page==ANTIALIASING:
		title="画面  /  抗锯齿"
		labels=AA.LABELS
		hint="↑ ↓  选择      E / 回车  应用并保存"
	ui.panel(Rect2(268,102,744,516))
	ui.word(title,310,173,36)
	ui.wind(Rect2(785,113,175,81),true)
	for i in count():
		var r:=item_rect(i)
		var col:=Color.WHITE if row==i else Color.BLACK
		var y:=int(r.get_center().y)+8
		if row==i:
			ui.draw_rect(r,Color.BLACK)
			ui.arrow(330,r.get_center().y)
		ui.word(labels[i],372,y,24,col)
		if page==ANTIALIASING:
			if i==AA.TAA:ui.word("推荐",432,y,18,Color("cdebc1") if row==i else ui.PINE)
			ui.word(AA_NOTES[i],520,y,20,Color.WHITE if row==i else ui.SUB,HORIZONTAL_ALIGNMENT_LEFT,343)
			if i==aa.mode:ui.word("使用中",942,y,19,col,HORIZONTAL_ALIGNMENT_RIGHT)
		else:
			ui.word(values[i],933,y,24,col,HORIZONTAL_ALIGNMENT_RIGHT)
	if page==SAVES:
		var info:=["将存档带到另一台电脑。请使用新文件名。","导入前请先关闭其他游戏窗口。","每天保留一份，另有升级及导入前的备份。","可以手动复制备份，或将其保存到其他设备。"]
		ui.word(info[row],330,478,20,ui.PINE)
	if page==GRAPHICS:
		var notes:=[AA_NOTES[aa.mode],"让焦点前后的景物逐渐模糊","显示远处的薄雾和灯光周围的雾气","切换全屏与窗口模式，保持画面比例"]
		ui.word(notes[row] if aa.saved else "保存失败，画面设置仅在本次游戏中生效",330,470,21,ui.PINE)
	ui.rule(310,515,660)
	ui.word(hint,330,565,20,ui.SUB,HORIZONTAL_ALIGNMENT_LEFT,620)

func confirm_import(ui:Control,game:Node):
	ui.panel(Rect2(324,170,632,316))
	ui.word("导入存档？",366,234,36)
	ui.wind(Rect2(739,180,175,81),true)
	ui.rule(366,258,548)
	var pending:Dictionary=game.saves.pending
	ui.word(str(pending.file).get_file().left(36),366,293,19,ui.PINE,HORIZONTAL_ALIGNMENT_LEFT,540)
	ui.word("将导入 %d 份队伍，并替换设置和旅行进度。"%pending.teams,366,326,20)
	ui.word("同名队伍会被替换，导入前会自动备份。",366,354,20)
	for i in 2:
		var r:=item_rect(i)
		if row==i:
			ui.draw_rect(r,Color.BLACK)
			ui.arrow(r.position.x+20,r.get_center().y)
		else:ui.draw_rect(r,ui.LINE,false,2)
		ui.word(["取消","确认导入"][i],r.get_center().x,r.get_center().y+8,24,Color.WHITE if row==i else Color.BLACK,HORIZONTAL_ALIGNMENT_CENTER)

func confirm_leave(ui:Control,game:Node):
	var quitting:=page==QUIT_GAME
	var actions:=QUIT_ACTIONS if quitting else RETURN_ACTIONS
	ui.panel(Rect2(324,212,632,262))
	ui.word("退出游戏？" if quitting else "返回标题界面？",366,278,36)
	ui.wind(Rect2(739,222,175,81),true)
	ui.rule(366,302,548)
	var note:="返回时保存进度，可重新选择训练家。" if game.saves.active and not game.saves.blocked else "返回后可重新选择训练家。"
	if quitting:note="下次启动时，选择原训练家即可继续旅行。"
	elif game.online.connected:note="你将退出联机大厅。"+note
	ui.word(note,366,344,20,ui.SUB)
	for i in actions.size():
		var r:=item_rect(i)
		if row==i:
			ui.draw_rect(r,Color.BLACK)
			ui.arrow(r.position.x+20,r.get_center().y)
		else:ui.draw_rect(r,ui.LINE,false,2)
		ui.word(actions[i],r.get_center().x,r.get_center().y+8,24,Color.WHITE if row==i else Color.BLACK,HORIZONTAL_ALIGNMENT_CENTER)

func utility(ui:Control,game:Node):
	ui.panel(Rect2(166,104,948,512))
	ui.icon(ICONS[page],219,149)
	ui.word(LABELS[page],270,179,36)
	ui.rule(216,205,848)
	if page==BAG:
		ui.wind(Rect2(306,226,265,340))
		ui.walker(ui.trainer,222,248,224)
		ui.word("随身提灯",658,292,36)
		ui.word("夜里照亮脚下的路。",658,345,24,ui.PINE)
		ui.word("灯火开关同时控制沿路的灯。",658,399,20,ui.SUB)
	else:
		var origin:=Vector2(439,426)
		for tile in Nav.STREETS:
			ui.draw_rect(Rect2(origin+Vector2(tile[0],tile[2])*8,Vector2(tile[1]-tile[0],tile[3]-tile[2])*8),Color("d9e7d2"))
		for a in Nav.STAIRS:
			ui.draw_rect(Rect2(origin+Vector2(a[0]*8-8,a[1]*8-a[3]*Nav.TREAD*8),Vector2(16,a[3]*Nav.TREAD*8)),Color("acc89d"))
		var pos:=origin+Nav.xz(game.foot)*8
		ui.draw_circle(pos,10,Color.WHITE)
		ui.draw_circle(pos,7,Color("ac3518"))
		ui.icon("train",426,215,26,ui.PINE)
		ui.word("星涧驿站台",725,301,32)
		ui.word("红点是你的位置。",725,355,20,ui.PINE)
		ui.word("沿听车步道北侧的石阶上车。",725,398,20,ui.SUB)
	ui.draw_rect(ACTION,Color.BLACK)
	ui.arrow(743,532)
	var action:String=("关闭灯火" if game.lights.lamps_enabled else "开启灯火") if page==BAG else ("返回站台" if ui.station else "自动前往站台")
	ui.word(action,887,541,24,Color.WHITE,HORIZONTAL_ALIGNMENT_CENTER)
