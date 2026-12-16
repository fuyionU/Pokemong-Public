## Input and camera regression for both the project and an exported PCK.
extends SceneTree
const Tour=preload("res://title/tour.gd")
const Menu=preload("res://system/travel_menu.gd")
var checks:=0
var errors:=0
var margin:=INF

func _initialize():run.call_deferred()

func check(ok:bool,label:String):
	checks+=1
	if not ok:
		errors+=1
		push_error(label)

func key(k:int,echo:=false):
	var e:=InputEventKey.new()
	e.keycode=k
	e.pressed=true
	e.echo=echo
	root.push_input(e,true)

func click(r:Rect2,b:=MOUSE_BUTTON_LEFT):
	var e:=InputEventMouseButton.new()
	e.position=r.get_center()
	e.button_index=b
	e.pressed=true
	root.push_input(e,true)

func corners(f:Vector4):
	# Same perspective divide as the material, with a guard band for folds.
	for x in [-.5,.5]:
		for y in [-.28125,.28125]:
			var p:=Vector2(x,y)
			var d:=Vector2(p.x,1.115*p.y+f.w*p.x)/(1.+.14*p.y-.08*p.x)
			var v:=Vector2(f.x,f.y)+f.z*d
			margin=minf(margin,minf(minf(v.x,1672.-v.x),minf(v.y,941.-v.y)))

func paths():
	check(is_equal_approx(Tour.LOOP,Tour.BEAT*Tour.KEYS.size()),"loop period")
	check(Tour.at(0.)==Tour.at(Tour.LOOP),"loop closes")
	var route:=Tour.new()
	for i in 1440:
		var sec:=i*.05
		route.depart(sec)
		var origin:=Tour.at(sec)
		check(route.approaching(0.).is_equal_approx(origin),"continuous departure")
		check((route.approaching(.01)-Tour.at(sec+.01)).length()<.03,"continuous velocity")
		for k in 81:corners(route.approaching(k*route.duration/80.))
		var dest:=route.approaching(route.duration)
		check(Vector2(dest.x,dest.y).distance_to(Tour.CLOCK)<.01 and dest.z<150.,"clock")
	check(margin>5.,"textile edge margin %.2f"%margin)

func run():
	root.set_flag(Window.FLAG_NO_FOCUS,true)
	paths()
	var start:String=ProjectSettings.get_setting("application/run/main_scene")
	var game=load(start).instantiate()
	game.antialiasing.path="user://title-test-%d.cfg"%OS.get_process_id()
	root.add_child(game)
	game.set_process(false)
	var t=game.title
	if not t:
		push_error("No title on boot")
		quit(1)
		return
	var hud=game.hud
	var menu=hud.menu
	check(t.visible and t.focus==0 and root.disable_3d,"starts over map")
	key(KEY_J)
	key(KEY_G)
	key(KEY_ENTER,true)
	check(not t.flying and game.waypoint==-1,"no input leak")
	key(KEY_UP)
	check(t.focus==3 and t.choice_rect(3).end.y<=620,"exit fits above save warnings")
	key(KEY_ENTER)
	check(menu.page==Menu.QUIT_GAME and menu.row==0 and menu.count()==2,"exit defaults to cancel")
	key(KEY_ENTER)
	check(not menu.visible and t.focus==3 and t.visible,"cancel returns to title")
	click(t.choice_rect(3))
	key(KEY_RIGHT)
	check(menu.page==Menu.QUIT_GAME and menu.row==1,"confirm exit with arrow")
	key(KEY_ESCAPE)
	check(not menu.visible and t.visible,"Esc cancels quit")
	key(KEY_1)
	key(KEY_4)
	check(t.focus==3,"exit shortcut")
	key(KEY_UP)
	key(KEY_ENTER)
	check(t.about,"about")
	click(menu.BACK)
	check(not t.about and t.focus==2,"about back")
	click(t.choice_rect(1))
	check(menu.page==Menu.SETTINGS and menu.count()==5,"title settings include saves")
	key(KEY_5)
	check(menu.row==4,"save menu shortcut")
	key(KEY_ENTER)
	check(menu.page==Menu.SAVES and menu.count()==4,"save menu")
	key(KEY_ESCAPE)
	check(menu.page==Menu.SETTINGS and menu.row==4,"back from saves")
	key(KEY_1)
	key(KEY_E)
	check(not hud.patterned,"pattern")
	key(KEY_DOWN)
	key(KEY_ENTER)
	check(game.sound.muted,"sound")
	key(KEY_F8)
	check(not game.sound.muted,"F8")
	click(menu.item_rect(3))
	check(hud.help,"help")
	key(KEY_ESCAPE)
	check(not hud.help and menu.page==Menu.SETTINGS,"help back")
	click(menu.item_rect(2))
	check(menu.page==Menu.GRAPHICS and menu.count()==4,"graphics")
	key(KEY_4)
	check(menu.row==3 and not game.fullscreen,"highlight does not switch screen mode")
	click(menu.item_rect(3))
	check(game.fullscreen and menu.page==Menu.GRAPHICS and menu.row==3,"fullscreen from title")
	key(KEY_ENTER)
	check(not game.fullscreen,"restore window from title")
	var dof:bool=game.lights.dof
	var mist:bool=game.lights.mist_enabled
	click(menu.item_rect(1))
	click(menu.item_rect(2))
	check(game.lights.dof!=dof and game.lights.mist_enabled!=mist,"focus and mist")
	click(menu.item_rect(0))
	check(menu.page==Menu.ANTIALIASING,"AA")
	click(menu.item_rect(1))
	check(menu.page==Menu.GRAPHICS and game.antialiasing.mode==1,"apply AA")
	key(KEY_ESCAPE)
	click(menu.BACK)
	check(not menu.visible and t.visible and t.focus==1,"back to title")
	for i in 3:
		t.time=[0.,33.37,71.98][i]
		t.advance(0.)
		var here:Vector4=t.pose
		if i==1:key(KEY_SPACE)
		else:click(t.choice_rect(0))
		check(t.flying and not root.disable_3d and here.is_equal_approx(t.pose),"start in place")
		key(KEY_ENTER)
		key(KEY_4)
		click(hud.CONFIRM)
		check(hud.choosing and hud.selection==0,"transition locked")
		t.advance(t.tour.duration)
		check(Vector2(t.pose.x,t.pose.y).distance_to(Tour.CLOCK)<.01,"station centre")
		t.advance(.9)
		check(t.revealing and hud.modulate.a>0. and hud.modulate.a<1.,"selector fade")
		t.advance(.4)
		check(not t.visible and hud.choosing and not game.player.visible and hud.modulate.a==1.,"selector")
		if i<2:
			key(KEY_ESCAPE)
			check(t.visible and not t.flying and root.disable_3d,"reopen title")
	key(KEY_2)
	key(KEY_ENTER)
	check(game.departure.playing and not game.player.visible,"start at the real town camera")
	game.departure.advance(.65)
	key(KEY_ESCAPE)
	check(not game.departure.playing,"skip to spawn")
	check(not hud.choosing and game.player.visible and hud.selection==1,"picked trainer")
	key(KEY_ESCAPE)
	check(menu.page==Menu.HOME and not t.visible,"game menu")
	click(menu.item_rect(Menu.SETTINGS))
	check(menu.page==Menu.SETTINGS and not hud.patterned and game.lights.dof!=dof and game.antialiasing.mode==1,"same settings in game")
	key(KEY_ESCAPE)
	check(menu.page==Menu.HOME,"settings still return to travel")
	key(KEY_ESCAPE)
	key(KEY_J)
	check(game.waypoint>=0,"station navigation")
	game.simulate(.1)
	key(KEY_ESCAPE)
	check(game.foot!=game.Nav.SPAWN and game.sound.song=="night","exploring town")
	key(KEY_ESCAPE)
	key(KEY_6)
	key(KEY_ENTER)
	key(KEY_UP)
	check(menu.count()==5 and menu.row==4,"wrap to return action")
	key(KEY_ENTER)
	check(menu.page==Menu.RETURN_TITLE and menu.row==0,"default to cancel")
	key(KEY_ENTER)
	check(menu.page==Menu.SETTINGS and menu.row==4 and not t.visible,"cancel keeps settings focus")
	key(KEY_F8)
	key(KEY_E)
	key(KEY_RIGHT)
	key(KEY_ENTER)
	check(t.visible and t.focus==0 and not t.flying and root.disable_3d,"return to interactive title")
	check(hud.choosing and not menu.visible and not game.player.visible and not game.stage.props.lantern.visible,"hide traveller")
	check(game.sound.song=="title" and game.sound.muted and game.clock.last_tick_usec==-1,"title music, mute and clock")
	click(t.choice_rect(1))
	check(menu.count()==5 and menu.row==0 and not hud.patterned and game.antialiasing.mode==1,"shared title settings after return")
	key(KEY_ESCAPE)
	click(t.choice_rect(0))
	t.advance(t.tour.duration+1.2)
	key(KEY_3)
	key(KEY_ENTER)
	check(game.departure.playing and game.departure.elapsed==0.,"restart bakery after returning to title")
	for i in 80:game._process(.1)
	game.simulate(.03)
	check(hud.trainer=="cheren" and game.player.visible and game.foot==game.Nav.SPAWN,"reselect trainer at market")
	check(not root.disable_3d and game.sound.song=="night" and game.sound.muted,"resume town sound and view")
	DirAccess.remove_absolute(ProjectSettings.globalize_path(game.antialiasing.path))
	print("TITLE checks=",checks," margin=",margin," failures=",errors)
	quit(0 if errors==0 else 1)
