## Drive the real viewport. Optional user argument is an absolute screenshot folder.
extends SceneTree
const Game=preload("res://main.gd")
const Menu=preload("res://system/travel_menu.gd")
const AA=preload("res://system/antialiasing.gd")
const Nav=preload("res://map/walkways.gd")
var game:Game
var errors:=0
var checks:=0
var dest:=""
func _initialize():run.call_deferred()
func check(ok:bool,label:String):
	checks+=1
	if not ok:
		push_error(label)
		errors+=1
func tap(key:Key,echo:=false):
	var e:=InputEventKey.new()
	e.keycode=key
	e.echo=echo
	e.pressed=true
	root.push_input(e,true)
func click(r:Rect2,button:=MOUSE_BUTTON_LEFT):
	var e:=InputEventMouseButton.new()
	e.position=r.get_center()
	e.button_index=button
	e.pressed=true
	root.push_input(e,true)
func save(id:String):
	if dest.is_empty():return
	game.update_scene()
	for i in 4:
		await process_frame
		RenderingServer.force_draw(false)
	check(root.get_texture().get_image().save_png(dest.path_join(id+".png"))==OK,id)
func check_aa(mode:int):
	check(game.antialiasing.mode==mode,"selected "+AA.LABELS[mode])
	check(root.use_taa==(mode==AA.TAA),"TAA exclusive")
	check(root.screen_space_aa==(Viewport.SCREEN_SPACE_AA_SMAA if mode==AA.SMAA else Viewport.SCREEN_SPACE_AA_DISABLED),"SMAA exclusive")
	check(root.msaa_3d==(Viewport.MSAA_4X if mode==AA.MSAA_4X else Viewport.MSAA_DISABLED),"MSAA exclusive")

func graphics():
	var menu:=game.hud.menu
	tap(KEY_3)
	tap(KEY_ENTER)
	check(menu.page==Menu.GRAPHICS and menu.row==0 and menu.count()==4,"graphics")
	await save("graphics")
	tap(KEY_UP)
	check(menu.row==3 and not game.fullscreen,"wrap to fullscreen")
	tap(KEY_ENTER)
	check(game.fullscreen and menu.page==Menu.GRAPHICS,"fullscreen from travel menu")
	click(menu.item_rect(3))
	check(not game.fullscreen and menu.row==3,"back to windowed")
	var dof:=game.lights.dof
	var mist:=game.lights.mist_enabled
	click(menu.item_rect(1))
	click(menu.item_rect(2))
	check(game.lights.dof!=dof and game.lights.mist_enabled!=mist,"focus and fog")
	click(menu.item_rect(0))
	check(menu.page==Menu.ANTIALIASING and menu.row==AA.TAA,"focus on active choice")
	await save("antialiasing")
	tap(KEY_DOWN)
	check(menu.row==AA.MSAA_4X,"highlight only")
	tap(KEY_ESCAPE)
	check(menu.page==Menu.GRAPHICS and menu.row==0 and not FileAccess.file_exists(game.antialiasing.path),"cancel without writing")
	check_aa(AA.TAA)
	for mode in [AA.MSAA_4X,AA.SMAA,AA.OFF,AA.TAA]:
		tap(KEY_E)
		check(menu.row==game.antialiasing.mode,"reopen on current choice")
		if mode in [AA.MSAA_4X,AA.OFF]:
			click(menu.item_rect(mode))
		else:
			tap(KEY_1+mode)
			tap(KEY_SPACE)
		check(menu.page==Menu.GRAPHICS and menu.row==0,"back to graphics after confirmation")
		game.update_scene()
		check_aa(mode)
		var loaded:=AA.new()
		loaded.path=game.antialiasing.path
		loaded.restore(root)
		check(loaded.mode==mode and game.antialiasing.saved,"reload "+AA.LABELS[mode])
		check_aa(mode)
		await save("applied-"+AA.IDS[mode])
	check(game.lights.dof!=dof and game.lights.mist_enabled!=mist,"AA preserves focus and fog")
	click(menu.item_rect(1))
	click(menu.item_rect(2))
	click(menu.BACK,MOUSE_BUTTON_RIGHT)
	check(menu.page==Menu.SETTINGS and menu.row==2,"return to graphics entry")

func run():
	if OS.get_cmdline_user_args().size():
		dest=OS.get_cmdline_user_args()[0]
		root.set_flag(Window.FLAG_NO_FOCUS,true)
	game=preload("res://starbrook.tscn").instantiate()
	game.antialiasing.path="user://aa-menu-test-%d-%d.cfg"%[OS.get_process_id(),Time.get_ticks_usec()]
	game.capturing=true
	root.add_child(game)
	check_aa(AA.TAA)
	var h:=game.hud
	var menu:=h.menu
	for i in 4:
		tap(KEY_1+i)
		check(h.portraits[i].get_image().get_used_rect().position.y<32,"restored trainer")
		await save("select-"+str(i))
	tap(KEY_ENTER)
	check(h.guests.size()==5 and h.trainer=="bianca","selection")
	tap(KEY_O)
	tap(KEY_ESCAPE)
	check(not game.online.dialog and not menu.visible,"lobby consumes escape without opening travel menu")
	tap(KEY_E)
	await save("professor")
	tap(KEY_ESCAPE)
	check(h.speaker=="" and not menu.visible,"dialogue cancel")
	tap(KEY_ESCAPE)
	check(menu.page==Menu.HOME and not h.help,"open menu")
	tap(KEY_ESCAPE,true)
	check(menu.visible,"no key echo")
	var before:=game.foot
	var phase:=game.clock.phase
	tap(KEY_G)
	tap(KEY_J)
	tap(KEY_R)
	tap(KEY_1)
	game.simulate(.03,Vector2.RIGHT,true)
	check(game.foot==before and phase==game.clock.phase and game.waypoint<0,"modal menu")
	await save("menu")
	tap(KEY_UP)
	check(menu.focus==5,"wrap")
	tap(KEY_ENTER)
	tap(KEY_E)
	check(not h.patterned,"hide pattern")
	tap(KEY_ENTER)
	check(h.patterned,"show pattern")
	tap(KEY_ESCAPE)
	for i in 6:
		click(menu.item_rect(i))
		check(menu.page==i,"page "+str(i))
		await save(["party","dex","bag","map","journal","settings"][i])
		match i:
			Menu.PARTY:
				for j in 6:
					tap(KEY_1+j)
					check(menu.row==j,"party")
					if j==4:await save("party-5")
				tap(KEY_E)
				check(menu.page==Menu.DEX and menu.dex_index==404,"party dex")
				tap(KEY_ESCAPE)
				check(menu.page==Menu.PARTY and menu.row==5,"return to party row")
			Menu.DEX:
				tap(KEY_UP)
				check(menu.dex_index==648 and Menu.Data.DEX[648][1]=="盖诺赛克特","dex wrap")
				await save("dex-last")
				tap(KEY_RIGHT)
				check(menu.dex_index==5,"dex next")
			Menu.BAG:
				var lamps:=game.lights.lamps_enabled
				click(menu.ACTION)
				check(lamps!=game.lights.lamps_enabled,"lamp")
				tap(KEY_ENTER)
			Menu.JOURNAL:
				tap(KEY_5)
				await save("journal-5")
			Menu.SETTINGS:
				await graphics()
				click(menu.item_rect(3))
				check(h.help,"help")
				await save("help")
				tap(KEY_ESCAPE)
				check(menu.page==Menu.SETTINGS and not h.help,"back from help")
				tap(KEY_5)
				await save("settings-return")
				click(menu.item_rect(4))
				check(menu.page==Menu.RETURN_TITLE and menu.row==0,"click to open return prompt")
				await save("return-title")
				click(menu.BACK,MOUSE_BUTTON_RIGHT)
				check(menu.page==Menu.SETTINGS and menu.row==4,"right click cancels return")
				tap(KEY_E)
				tap(KEY_RIGHT)
				tap(KEY_ESCAPE)
				check(menu.page==Menu.SETTINGS and menu.row==4,"escape cancels return")
		click(menu.BACK)
		check(menu.page==Menu.HOME and menu.focus==i,"back to focus")
	tap(KEY_ESCAPE)
	check(not menu.visible,"closed")
	game.foot=Nav.support(Vector2(-11.2,-16.4))
	game.camera.follow(game.foot,0.,true)
	game.update_scene()
	tap(KEY_E)
	check(h.chat.guest=="skyla","correct speaker")
	tap(KEY_SPACE)
	await save("skyla")
	tap(KEY_ENTER)
	check("帽子" in h.chat.line and not h.chat.visited("skyla"),"Skyla starts the conversation")
	for i in 2:
		tap(KEY_SPACE)
		tap(KEY_ENTER)
	tap(KEY_SPACE)
	click(Rect2(908,571,324,68))
	check(h.speaker=="" and h.chat.visited("skyla"),"complete conversation")
	tap(KEY_ESCAPE)
	click(menu.item_rect(Menu.MAP))
	click(menu.ACTION)
	check(not menu.visible and game.waypoint>=0,"station shortcut")
	tap(KEY_ESCAPE)
	check(game.waypoint<0 and not menu.visible,"stop walking")
	tap(KEY_J)
	for i in 700:
		game.simulate(1./30.)
		if game.waypoint<0:break
	check(Nav.can_board(game.foot),"station")
	await save("station")
	click(h.MENU_BTN)
	check(menu.visible,"menu button")
	tap(KEY_1)
	await save("station-menu")
	click(h.prompt_rect())
	check(not game.journey.busy,"no click-through")
	if menu.page!=Menu.HOME:tap(KEY_ESCAPE)
	tap(KEY_ESCAPE)
	tap(KEY_2)
	tap(KEY_ESCAPE)
	await save("day-menu")
	tap(KEY_ESCAPE)
	tap(KEY_I)
	check(h.help,"help still on I")
	tap(KEY_ESCAPE)
	tap(KEY_ESCAPE)
	click(menu.item_rect(Menu.SETTINGS))
	click(menu.item_rect(4))
	click(menu.item_rect(1))
	check(game.title!=null and game.title.visible and h.choosing and not menu.visible,"return from direct town launch")
	check(h.chat.visited("skyla"),"return preserves travel journal")
	var invalid:=ConfigFile.new()
	invalid.set_value("graphics","antialiasing","unknown")
	invalid.save(game.antialiasing.path)
	game.antialiasing.restore(root)
	check_aa(AA.TAA)
	DirAccess.remove_absolute(ProjectSettings.globalize_path(game.antialiasing.path))
	print("MENU ",checks," checks ",errors," failures")
	game.free()
	for i in 6:await process_frame
	quit(1 if errors else 0)
