## Shared entry point for a new journey. Gameplay owns the settings and the
## selector. Only the tapestry and its opening sequence live in this overlay.
extends Control
const Tour = preload("res://title/tour.gd")
const Menu = preload("res://system/travel_menu.gd")
const Rig = preload("res://system/camera_rig.gd")
const Lettering = preload("res://title/lettering.gd")
const CLOTH = preload("res://title/double_dragon.png")
const LABELS := ["宝可梦对战", "设置", "关于", "退出游戏"]
const LABEL_SIZE := 22
const FIRST_ROW := Rect2(462,366,356,56)
const ROW_STEP := 60
const TEXT_SHADOW := Color(0.,0.,0.,.68)

var game:Node
var loom := ShaderMaterial.new()
var logo := Lettering.build()
var menu_font := SystemFont.new()
var tour := Tour.new()
var time := 0.
var focus := 0
var about := false
var flying := false
var elapsed := 0.
var revealing := false
var pose:Vector4

func _ready():
	game=get_parent()
	menu_font.font_names=PackedStringArray(["PingFang SC", "Microsoft YaHei", "Noto Sans CJK SC", "Source Han Sans SC"])
	menu_font.font_weight=500
	mouse_filter=Control.MOUSE_FILTER_IGNORE
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	loom.shader=preload("res://title/lampas.gdshader")
	loom.set_shader_parameter("dye", CLOTH)
	var map:=ColorRect.new()
	add_child(map)
	map.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	map.mouse_filter=Control.MOUSE_FILTER_IGNORE
	map.material=loom

func open():
	show()
	flying=false
	revealing=false
	about=false
	elapsed=0.
	focus=0
	game.hud.help=false
	game.hud.menu.page=Menu.CLOSED
	game.hud.modulate=Color.WHITE
	game.vignette.hide()
	get_viewport().disable_3d=true
	advance(0.)

func choose(index:int):
	if focus!=index:
		focus=index
		game.sound.one("se_confirm",.14)

func activate():
	match focus:
		0:
			game.sound.one("dp_decide")
			tour.depart(time)
			elapsed=0.
			flying=true
			# Warm up town shadows and TAA while still behind opaque fabric.
			get_viewport().disable_3d=false
			game.vignette.visible=not game.lights.source_mode
		1:game.hud.menu.open(game)
		2:
			game.sound.one("dp_open2")
			about=true
		3:
			game.hud.menu.open(game)
			game.hud.menu.page=Menu.QUIT_GAME
	advance(0.)

func advance(dt:float):
	if not visible:return
	if not flying:
		time=fposmod(time+dt,Tour.LOOP)
		pose=Tour.at(time)
	else:
		elapsed+=dt
		pose=tour.approaching(elapsed)
		game.hud.modulate.a=1.-smoothstep(0.,.34,elapsed)
		var arrival:=elapsed-tour.duration
		var opening:=smoothstep(-.25,.48,arrival)
		loom.set_shader_parameter("portal",opening)
		if arrival>-.35:
			# Match the vanishing point to the bridge, then ease back to the
			# exact town camera the existing character selector expects.
			var shot:Array=Rig.SHOTS["town"]
			var pull:=Tour.glide((arrival+.35)/1.48)
			var aim:=Vector3(0.,5.4,-6.).lerp(shot[2],pull)
			var eye:=Vector3(3.4,43.,61.).lerp(shot[1],pull)
			game.camera.frame(eye,aim,lerpf(47.,shot[3],pull),aim)
			game.stage.draw_frame(game.foot,game.seconds)
		if arrival>=.74:
			revealing=true
			game.hud.modulate.a=smoothstep(.74,1.16,arrival)
		if arrival>=1.16:
			game.camera.pose("town")
			game.hud.modulate=Color.WHITE
			game.hud.menu_time=0.
			hide()
			flying=false
			revealing=false
			return
	if not flying:loom.set_shader_parameter("portal",0.)
	loom.set_shader_parameter("pose",pose)
	loom.set_shader_parameter("seconds",time*TAU/Tour.LOOP)
	loom.set_shader_parameter("focus_amount",1. if game.lights.dof else 0.)
	loom.set_shader_parameter("type_shade",0. if revealing else game.hud.modulate.a)
	game.hud.queue_redraw()

func choice_rect(i:int) -> Rect2:
	return Rect2(FIRST_ROW.position+Vector2(0,ROW_STEP*i),FIRST_ROW.size)

func _input(event:InputEvent):
	if not visible or game.saves.picker:return
	if not (event is InputEventKey or event is InputEventMouse):return
	var k:=0
	var button:=0
	if event is InputEventKey:
		if event.meta_pressed or event.ctrl_pressed or event.alt_pressed:return
		get_viewport().set_input_as_handled()
		if not event.pressed or event.echo:return
		k=event.keycode
		if k==KEY_F8:
			game.sound.toggle()
			game.saves.save()
			game.hud.queue_redraw()
			return
	else:
		get_viewport().set_input_as_handled()
		if event is InputEventMouseButton and event.pressed:button=event.button_index
	if flying:return
	var left:=button==MOUSE_BUTTON_LEFT
	var back:=button==MOUSE_BUTTON_RIGHT or k==KEY_ESCAPE
	var ok:=k in [KEY_E,KEY_SPACE,KEY_ENTER,KEY_KP_ENTER]
	var direction:=0
	if k in [KEY_UP,KEY_W,KEY_LEFT,KEY_A] or button==MOUSE_BUTTON_WHEEL_UP:direction=-1
	if k in [KEY_DOWN,KEY_S,KEY_RIGHT,KEY_D] or button==MOUSE_BUTTON_WHEEL_DOWN:direction=1
	var hud:Control=game.hud
	if hud.help:
		if back or k in [KEY_I,KEY_F1] or (left and hud.HELP_BACK.has_point(event.position)):
			hud.help=false
			game.sound.one("dp_button3")
	elif hud.menu.visible:
		if back or (left and Menu.BACK.has_point(event.position)):hud.menu.back(game)
		elif left or event is InputEventMouseMotion:
			for i in hud.menu.count():
				if hud.menu.item_rect(i).has_point(event.position):
					if left:hud.menu.click(game,event.position)
					elif hud.menu.row!=i:
						hud.menu.row=i
						game.sound.one("se_confirm",.12)
					break
		elif k or direction:hud.menu.key(game,k,direction,ok)
	elif about:
		if back or ok or (left and Menu.BACK.has_point(event.position)):
			about=false
			game.sound.one("dp_button3")
	elif event is InputEventMouseMotion or left:
		for i in LABELS.size():
			if choice_rect(i).has_point(event.position):
				choose(i)
				if left:activate()
				break
	elif ok:activate()
	elif direction:choose(posmod(focus+direction,LABELS.size()))
	elif k>=KEY_1 and k<KEY_1+LABELS.size():choose(k-KEY_1)
	advance(0.)

func mark(ui:Control,y:float,scale:int):
	var extent:=logo.get_size()*scale
	ui.draw_texture_rect(logo,Rect2(Vector2(640,y)-extent*.5,extent),false)

func paint(ui:Control):
	if about:
		ui.draw_rect(Rect2(0,0,1280,720),Color("070a0bc7"))
		ui.panel(Rect2(208,110,864,482))
		ui.word("关于",252,179,36)
		ui.wind(Rect2(849,119,185,86),true)
		ui.rule(252,206,776)
		var version:String=ProjectSettings.get_setting("application/config/version")
		ui.word("Pokémong v"+version.trim_suffix(".0"),252,260,36,ui.PINE)
		ui.word("本作是玩家制作的非官方同人游戏，仅供非商业学习与交流。",252,320,23)
		ui.word("本作与任天堂、宝可梦公司等权利方无隶属关系，",252,367,23)
		ui.word("亦未获其赞助或认可。",252,399,23)
		ui.word("相关角色、商标、图像和音乐等权利归各自权利人所有。",252,458,23)
		ui.rule(252,493,776)
		ui.word("© Pokémon / Nintendo / Creatures Inc. / GAME FREAK inc.",252,544,22,ui.SUB)
		ui.panel(Menu.BACK)
		ui.word("Esc   返回",62,666)
		return
	mark(ui,224,6)
	if not game.saves.warning.is_empty():
		ui.panel(Rect2(146,620,988,62))
		ui.word(game.saves.warning,640,660,21,ui.PINE,HORIZONTAL_ALIGNMENT_CENTER)
	# The cursor follows the label without moving the text.
	var baseline:=roundf((menu_font.get_ascent(LABEL_SIZE)-menu_font.get_descent(LABEL_SIZE))*.5)
	for i in LABELS.size():
		var label:String=LABELS[i]
		var centre:=choice_rect(i).get_center()
		var width:=menu_font.get_string_size(label,HORIZONTAL_ALIGNMENT_LEFT,-1,LABEL_SIZE).x
		var pos:=(centre+Vector2(-width*.5,baseline)).round()
		ui.draw_string_outline(menu_font,pos+Vector2.DOWN,label,HORIZONTAL_ALIGNMENT_LEFT,-1,LABEL_SIZE,3,TEXT_SHADOW)
		ui.draw_string(menu_font,pos,label,HORIZONTAL_ALIGNMENT_LEFT,-1,LABEL_SIZE,Color.WHITE)
		if i==focus:
			var point:=Vector2(pos.x-13,centre.y)
			var triangle:=PackedVector2Array([point+Vector2(-10,-7),point,point+Vector2(-10,7)])
			ui.draw_colored_polygon(triangle,Color.WHITE)
			triangle.append(triangle[0])
			ui.draw_polyline(triangle,Color.WHITE,1.,true)
