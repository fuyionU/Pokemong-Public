## Isolated integration test. Both save roots must be empty, never real player data.
extends SceneTree
const Nav=preload("res://map/walkways.gd")
const Menu=preload("res://system/travel_menu.gd")
var game
var base:String
var teams:String
var errors:=0
var checks:=0

func _initialize():run.call_deferred()

func check(value:bool,label:String):
	checks+=1
	if not value:
		errors+=1
		push_error(label)

func write(file:String,text:String):
	var f:=FileAccess.open(file,FileAccess.WRITE)
	f.store_string(text)
	f.close()

func boot():
	game=load("res://title.tscn").instantiate()
	game.saves.directory=base
	game.saves.team_directory=teams
	game.capturing=true
	root.add_child(game)
	check(game.saves.active and not game.saves.blocked,"writable profile "+game.saves.warning)

func files(kind:String) -> Array:
	return Array(DirAccess.get_files_at(base.path_join("backups"))).filter(func(n):return n.begins_with(kind))

func tap(key:Key):
	var e:=InputEventKey.new()
	e.keycode=key
	e.pressed=true
	root.push_input(e,true)

func run():
	var args:=OS.get_cmdline_user_args()
	base=OS.get_cache_dir().path_join("pokemong-test-%d-%d"%[OS.get_process_id(),Time.get_ticks_usec()]) if args.is_empty() else args[0]
	if not base.is_absolute_path() or DirAccess.dir_exists_absolute(base):
		push_error("Provide a fresh test folder")
		quit(1)
		return
	teams=base.path_join("测试 队伍")
	DirAccess.make_dir_recursive_absolute(teams)
	var profile:=base.path_join("journey.json")
	var file:=base.path_join("导出 1.zip")
	var aa:=base.path_join("graphics.cfg")
	var desk:=base.path_join("arena-reception.cfg")
	var legacy:=teams.path_join("41.team")
	var latest:=teams.path_join("41.v2.2-forms.team")
	write(aa,"[graphics]\nantialiasing=\"smaa\"\n")
	write(desk,"[elesa]\nhilda=true\n")
	write(legacy,"infernape:7,183,370,332")
	boot()
	if game.saves.blocked:
		quit(1)
		return
	check(game.antialiasing.mode==1,"migrated AA")
	var old=game.saves._read(profile)
	old.erase("fullscreen")
	check(not game.fullscreen and not game.saves.decode(JSON.stringify(old)).is_empty(),"schema 2 without fullscreen")
	old.fullscreen="true"
	check(game.saves.decode(JSON.stringify(old)).is_empty(),"reject malformed screen preference")
	check(game.journey.desk.has_met("hilda") and not game.journey.desk.has_met("hilbert"),"legacy reception")
	check(files("upgrade-").size()==1 and FileAccess.file_exists(latest),"migration backed up and team converted")
	check(FileAccess.get_file_as_string(legacy)=="infernape:7,183,370,332","legacy intact")
	var original:=FileAccess.get_sha256(latest)
	var menu=game.hud.menu
	tap(KEY_F8)
	tap(KEY_DOWN)
	tap(KEY_ENTER)
	tap(KEY_ENTER)
	tap(KEY_3)
	tap(KEY_ENTER)
	tap(KEY_2)
	tap(KEY_ENTER)
	tap(KEY_3)
	tap(KEY_ENTER)
	check(not game.lights.dof and not game.lights.mist_enabled,"changed in title")
	tap(KEY_4)
	tap(KEY_ENTER)
	check(game.fullscreen and game.saves._read(profile).fullscreen,"fullscreen saved immediately")
	tap(KEY_ESCAPE)
	tap(KEY_ESCAPE)
	game.title.hide()
	game.hud.selection=1
	game.enter_lobby()
	check(game.departure.playing,"first arrival")
	game.departure.finish()
	tap(KEY_L)
	tap(KEY_V)
	game.foot=Nav.support(Vector2(-11.2,-16.4))
	game.clock.seek(12.5)
	game.clock.days=7
	game.clock.paused=true
	game.clock.rate_index=1
	game.saves.tick(10.1)
	var state=game.saves._read(profile)
	check(state.trips.hilda.days==7 and state.settings.muted and not state.settings.pattern,"timer checkpoint")
	var chat=game.hud.chat
	chat.begin("elesa","hilda")
	chat.advance()
	chat.selected=1
	chat.advance()
	chat.finish()
	chat.begin("elesa","hilda")
	var callback:String=chat.line
	chat.finish()
	game.journey.desk._remember("bianca")
	check(game.saves._read(profile).dialogue.elesa.hilda==[0.,1.],"dialogue autosaved")
	var pos:Vector3=game.foot
	game.set_shot(game.HUD.GALLERY[0])
	game.free()
	boot()
	check(files("upgrade-").size()==1 and files("daily-").size()==1,"only one upgrade backup")
	check(game.sound.muted and not game.hud.patterned and not game.lights.lamps_enabled and game.lights.source_mode,"preferences")
	check(not game.lights.dof and not game.lights.mist_enabled and game.antialiasing.mode==1,"graphics")
	check(game.fullscreen,"fullscreen on restart")
	check(game.hud.selection==1 and game.hud.chat.visited("elesa"),"selection and journal")
	check(game.journey.desk.has_met("bianca") and game.journey.desk.has_met("hilda"),"reception")
	game.title.hide()
	game.enter_lobby()
	var trip=game.saves.trips.hilda
	check(Nav.support(Vector2(trip.x,trip.z)).is_equal_approx(pos),"gallery preserves the safe checkpoint")
	check(game.departure.playing and game.foot==game.departure.path(0.) and not game.player.visible,"saved trainer starts inside after restart")
	game.departure.advance(4.8)
	check(game.player.visible and game.departure.playing,"saved trainer walks through the door")
	game.departure.advance(game.departure.END)
	check(not game.departure.playing and game.foot==Nav.SPAWN,"saved trainer ends outside the bakery")
	check(game.clock.label()=="12:30" and game.clock.days==7 and game.clock.paused and game.clock.rate_index==1,"resume time")
	chat=game.hud.chat
	chat.begin("elesa","hilda")
	check(chat.line==callback,"resume branch")
	chat.finish()
	chat.begin("elesa","hilbert")
	check(chat.line!=callback,"independent branches")
	chat.finish()
	game.return_to_title()
	game.title.hide()
	game.hud.selection=0
	game.enter_lobby()
	game.departure.finish()
	check(game.clock.days==0 and not game.clock.paused and game.foot==Nav.SPAWN,"separate new trainer")
	game.journey.start_foot=Nav.support(Nav.PLATFORM)
	game.journey.mode=game.journey.Mode.ROAM
	game.saves.save()
	check(game.saves.trips.hilbert.z==game.journey.start_foot.z,"station checkpoint during battle")
	game.journey.mode=game.journey.Mode.WALK
	game.foot=game.journey.start_foot
	game.return_to_title()
	game.title.hide()
	tap(KEY_ENTER)
	check(game.departure.playing and game.departure.elapsed==0.,"reselecting a trainer replays the departure")
	game.departure.advance(.65)
	tap(KEY_SPACE)
	check(not game.departure.playing and game.foot==Nav.SPAWN,"skipping also ends outside, away from the station")
	game.return_to_title()
	check(game.saves.export_zip(file),"portable export")
	game.set_fullscreen(false)
	check(not game.saves.export_zip(file),"no accidental replacement")
	tap(KEY_F8)
	game.saves.trips.clear()
	game.saves.save()
	DirAccess.remove_absolute(latest)
	write(teams.path_join("42.team"),"ditto:144")
	check(game.saves.inspect(file) and game.saves.pending.teams==1,"validate import")
	menu=game.hud.menu
	menu.open(game)
	menu.page=Menu.IMPORT_CONFIRM
	menu.row=0
	tap(KEY_ENTER)
	check(not game.sound.muted and game.saves.pending.is_empty() and files("before-import").is_empty(),"cancel leaves files untouched")
	if DisplayServer.get_name()=="headless":
		game.saves.choose(1)
		check(game.saves.picker!=null,"file chooser opened")
		game.saves.picker.hide()
		game.saves.picker.file_selected.emit(file)
		await process_frame
		await process_frame
		check(menu.page==Menu.IMPORT_CONFIRM and menu.row==0,"file chooser defaults to cancel")
	else:
		check(game.saves.inspect(file),"second import")
		menu.page=Menu.IMPORT_CONFIRM
		menu.row=0
	tap(KEY_RIGHT)
	tap(KEY_ENTER)
	check(game.sound.muted and game.saves.trips.size()==2 and files("before-import").size()==1,"restored, backed up")
	check(game.fullscreen,"fullscreen restored from backup")
	check(FileAccess.get_sha256(latest)==original and FileAccess.file_exists(teams.path_join("42.team")),"restored teams, retained others")
	var digest:=FileAccess.get_sha256(profile)
	var invalid:=base.path_join("invalid.zip")
	var z:=ZIPPacker.new()
	z.open(invalid)
	z.start_file("journey.json")
	z.write_file('{"format":"pokemong","schema":99}'.to_utf8_buffer())
	z.close_file()
	z.close()
	check(not game.saves.inspect(invalid) and FileAccess.get_sha256(profile)==digest,"invalid archive unchanged")
	state=game.saves._read(profile)
	state.trips.hilda.x=980
	check(game.saves.decode(JSON.stringify(state)).trips.hilda.x==Nav.SPAWN.x,"unsupported terrain")
	state.dialogue.elesa.hilda=[0,77]
	check(game.saves.decode(JSON.stringify(state)).is_empty(),"invalid story reference")
	var other=game.saves._read(profile)
	other.settings.muted=false
	write(profile,JSON.stringify(other))
	check(not game.saves.save() and game.saves.blocked,"stale window blocked")
	game.free()
	write(profile,'{"format":"pokemong","version":"3.4.0","schema":1,"settings":{"aa":"off"}}')
	boot()
	check(game.antialiasing.mode==0 and game.lights.dof and files("upgrade-").size()==2,"upgrade missing defaults")
	check(game.saves._read(profile).schema==2,"migrated schema")
	check(not game.fullscreen,"older profile defaults to windowed")
	game.free()
	write(profile,"broken")
	game=load("res://title.tscn").instantiate()
	game.saves.directory=base
	game.saves.team_directory=teams
	root.add_child(game)
	check(game.saves.blocked and not game.saves.save() and FileAccess.get_file_as_string(profile)=="broken","protect broken profile")
	check(game.saves.inspect(file) and game.saves.install() and not game.saves.blocked,"manual recovery")
	game.free()
	print("SAVES ",checks," checks, ",errors," failures")
	quit(1 if errors else 0)
