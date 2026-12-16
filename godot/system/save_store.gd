## A local profile plus a portable ZIP shared with the Java team editor.
extends RefCounted
const Battle=preload("res://arena/battle.gd")
const Cast=preload("res://actors/cast.gd")
const Chat=preload("res://actors/conversation.gd")
const AA=preload("res://system/antialiasing.gd")
const Nav=preload("res://map/walkways.gd")
const Clock=preload("res://system/day_cycle.gd")
const SCHEMA:=2
const MAX_PROFILE:=524288
const DEFAULTS:={"aa":"taa","pattern":true,"muted":false,"dof":true,"mist":true,
	"lamps":true,"source":false,"original_dof":false,"original_mist":false}
var version:String=ProjectSettings.get_setting("application/config/version")
var directory:=""
var team_directory:=""
var path:String:
	get:return directory.path_join("journey.json")
var backups:String:
	get:return directory.path_join("backups")
var game:Node
var active:=false
var blocked:=false
var status:=""
var warning:=""
var trips:={}
var last:=""
var elapsed:=0.
var signature:=""
var pending:={}
var picker:FileDialog
var team_count:=0

static func _number(value,minimum:float,maximum:float) -> bool:
	return typeof(value) in [TYPE_INT,TYPE_FLOAT] and is_finite(value) and value>=minimum and value<=maximum

# Only data is accepted. Never feed a file from an archive to ConfigFile,
# ResourceLoader, bytes_to_var or any other object deserializer.
func decode(raw:String) -> Dictionary:
	var json:=JSON.new()
	if json.parse(raw)!=OK or not json.data is Dictionary:return {}
	var data:Dictionary=json.data
	if data.get("format")!="pokemong" or (data.get("schema")!=1 and data.get("schema")!=SCHEMA):return {}
	if not data.get("version") is String or data.version.is_empty() or data.version.length()>32:return {}
	if data.schema==1:
		for field in ["trips","dialogue","reception","last"]:
			if not data.has(field):data[field]={"trips":{},"dialogue":{},"reception":[],"last":""}[field]
	if not data.get("settings") is Dictionary or not data.get("trips") is Dictionary:return {}
	# Older schema 2 readers reject unknown keys inside settings, but ignore optional root fields.
	if not data.get("fullscreen",false) is bool:return {}
	if not data.get("dialogue") is Dictionary or not Chat.new().restore(data.dialogue):return {}
	if data.get("last")!="" and data.get("last") not in Cast.PLAYERS:return {}
	if not data.get("reception") is Array or data.reception.size()>Cast.PLAYERS.size():return {}
	for id in data.reception:
		if id not in Cast.PLAYERS:return {}
	if data.schema==SCHEMA and not data.settings.has_all(DEFAULTS.keys()):return {}
	var settings:=DEFAULTS.duplicate()
	for k in data.settings:
		if not settings.has(k) or typeof(data.settings[k])!=typeof(settings[k]):return {}
		settings[k]=data.settings[k]
	if settings.aa not in AA.IDS:return {}
	for id in data.trips:
		var t=data.trips[id]
		if id not in Cast.PLAYERS or not t is Dictionary:return {}
		if not _number(t.get("x"),-1000,1000) or not _number(t.get("z"),-1000,1000):return {}
		if not _number(t.get("elapsed"),0,Clock.DAY_SECONDS) or t.elapsed>=Clock.DAY_SECONDS:return {}
		if not _number(t.get("days"),0,10000000) or t.days!=int(t.days):return {}
		var pos:=Vector2(t.x,t.z)
		if Nav.floor_at(pos)==Nav.VOID:
			t.x=Nav.SPAWN.x
			t.z=Nav.SPAWN.z
		if not _number(t.get("rate",0),0,Clock.RATES.size()-1) or not t.get("paused",false) is bool:return {}
		if t.get("rate",0)!=int(t.get("rate",0)):return {}
	data.settings=settings
	return data

func _read(file:String) -> Dictionary:
	var stream:=FileAccess.open(file,FileAccess.READ)
	if not stream or stream.get_length()>MAX_PROFILE:return {}
	return decode(stream.get_as_text())

func _write(file:String,data:Dictionary) -> bool:
	var temp:=file+".%d.tmp"%OS.get_process_id()
	var stream:=FileAccess.open(temp,FileAccess.WRITE)
	if not stream:return false
	var bytes:=JSON.stringify(data,"",true,true).to_utf8_buffer()
	var ok:=bytes.size()<=MAX_PROFILE and stream.store_buffer(bytes)
	stream.flush()
	ok=ok and stream.get_error()==OK
	stream.close()
	if ok and DirAccess.rename_absolute(temp,file)==OK:return true
	DirAccess.remove_absolute(temp)
	return false

func _snapshot() -> Dictionary:
	var l=game.lights
	return {"format":"pokemong","version":version,"schema":SCHEMA,"trips":trips,"last":last,
		"fullscreen":game.fullscreen,"dialogue":game.hud.chat.snapshot(),"reception":game.journey.desk.visits(),
		"settings":{"aa":AA.IDS[game.antialiasing.mode],"pattern":game.hud.patterned,
		"muted":game.sound.muted,"dof":l.dof,"mist":l.mist_enabled,"lamps":l.lamps_enabled,
		"source":l.source_mode,"original_dof":l.original_dof,"original_mist":l.original_mist}}

func _apply(data:Dictionary) -> void:
	trips=data.trips
	last=data.last
	game.hud.selection=maxi(0,Cast.PLAYERS.keys().find(last))
	game.hud.chat.restore(data.dialogue)
	game.journey.desk.restore_visits(data.reception)
	game.set_fullscreen(data.get("fullscreen",false))
	var s:Dictionary=data.settings
	game.hud.patterned=s.pattern
	if game.sound.muted!=s.muted:game.sound.toggle()
	game.antialiasing.apply(game.get_viewport(),AA.IDS.find(s.aa))
	game.antialiasing.saved=true
	var l=game.lights
	l.dof=s.dof
	l.mist_enabled=s.mist
	l.lamps_enabled=s.lamps
	l.original_dof=s.original_dof
	l.original_mist=s.original_mist
	l.set_source(s.source)

func _legacy() -> Dictionary:
	var data:=_snapshot()
	var cfg:=ConfigFile.new()
	if cfg.load(directory.path_join("graphics.cfg"))==OK:
		var aa=cfg.get_value("graphics","antialiasing","taa")
		if aa in AA.IDS:data.settings.aa=aa
	cfg.clear()
	if cfg.load(directory.path_join("arena-reception.cfg"))==OK:
		for id in Cast.PLAYERS:
			if cfg.get_value("elesa",id,false)==true:data.reception.append(id)
	return data

func _archive(args:Array) -> bool:
	var jar:=Battle.jar_path()
	if jar.is_empty():return false
	var command:=PackedStringArray(["-Dfile.encoding=UTF-8","-Djava.awt.headless=true","-cp",jar,"arena.client.SaveArchive"])
	if not team_directory.is_empty():command.insert(0,"-Dstarisles.saves="+team_directory)
	command.append_array(PackedStringArray(args))
	var output:=[]
	var code:=OS.execute(Battle.java_path(),command,output,true)
	if code==0 and args[0]=="inspect":
		team_count=0
		for line in "".join(output).split("\n"):
			if line.begins_with("TEAMS "):team_count=line.trim_prefix("TEAMS ").to_int()
	if code!=0:
		push_warning("存档操作失败 "+str(output).left(320))
		return false
	return true

func _backup_name(kind:String) -> String:
	var stamp:=Time.get_datetime_string_from_system().replace(":","-")
	return backups.path_join("%s-%s-%d-%d.zip"%[kind,stamp,OS.get_process_id(),Time.get_ticks_usec()])

func _daily() -> void:
	var today:=backups.path_join("daily-"+Time.get_date_string_from_system()+".zip")
	if FileAccess.file_exists(today):return
	if not _archive(["pack",path,today]):
		warning="自动备份失败，请检查磁盘空间和 Java"
		return
	var days:=Array(DirAccess.get_files_at(backups)).filter(func(n):return n.match("daily-????-??-??.zip"))
	days.sort()
	while days.size()>7:DirAccess.remove_absolute(backups.path_join(days.pop_front()))

func start(owner:Node) -> void:
	game=owner
	if directory.is_empty():directory=ProjectSettings.globalize_path("user://")
	# The old files remain intact. These controls now commit through one profile.
	game.antialiasing.path=""
	game.journey.desk.history_path=""
	game.hud.chat.changed.connect(save)
	game.journey.desk.changed.connect(save)
	active=true
	var exists:=FileAccess.file_exists(path)
	if exists:signature=FileAccess.get_sha256(path)
	var data:=_read(path) if exists else _legacy()
	if data.is_empty():
		blocked=true
		warning="无法读取存档，已停止写入。请在存档管理中恢复备份"
		return
	_apply(data)
	var upgrade:bool=not exists or data.schema<SCHEMA or data.version!=version
	if DirAccess.make_dir_recursive_absolute(backups)!=OK:
		blocked=true
		warning="无法创建备份目录，已停止写入"
		return
	if upgrade:
		var input:=path if exists else directory.path_join("legacy-%d.json"%OS.get_process_id())
		if not exists and not _write(input,data):
			blocked=true
			warning="无法写入存档，请检查目录权限"
			return
		var ok:=_archive(["migrate",input,_backup_name("upgrade")])
		if not exists:DirAccess.remove_absolute(input)
		if not ok:
			blocked=true
			warning="升级备份失败，原档已保留。请检查 Java 和存档目录"
			return
		if not _write(path,_snapshot()):
			blocked=true
			warning="升级保存失败，已保留备份"
			return
	else:_daily()
	signature=FileAccess.get_sha256(path)

func resume(id:String) -> bool:
	if not active:return false
	last=id
	game.clock.last_tick_usec=-1
	if not trips.has(id):
		game.clock.days=0
		game.clock.seek(Clock.PRESETS[3])
		game.clock.paused=false
		game.clock.rate_index=0
		return false
	var t:Dictionary=trips[id]
	game.foot=Nav.support(Vector2(t.x,t.z))
	game.clock.days=int(t.days)
	game.clock.elapsed=t.elapsed
	game.clock.paused=t.get("paused",false)
	game.clock.rate_index=int(t.get("rate",0))
	game.sound.previous_foot=game.foot
	game.sound.day_set=false
	return true

func shutdown() -> void:
	if save():_daily()

func tick(dt:float) -> void:
	if not active or game.hud.choosing:return
	elapsed+=dt
	if elapsed>=10.:save()

func _unchanged() -> bool:
	if FileAccess.file_exists(path) and FileAccess.get_sha256(path)==signature:return true
	blocked=true
	warning="存档已被其他窗口更新，请重新启动游戏"
	return false

func save() -> bool:
	elapsed=0.
	if not active or blocked or not _unchanged():return false
	if not game.hud.choosing and not (game.departure and game.departure.playing):
		var p:Vector3=game.remembered if game.hud.shot>=0 else game.foot
		if game.journey.busy:p=game.journey.start_foot
		if Nav.floor_at(Nav.xz(p))!=Nav.VOID:
			trips[game.hud.trainer]={"x":p.x,"z":p.z,"days":game.clock.days,"elapsed":game.clock.elapsed,
				"rate":game.clock.rate_index,"paused":game.clock.paused}
	var ok:=_write(path,_snapshot())
	if ok:
		signature=FileAccess.get_sha256(path)
		if warning.begins_with("自动存档失败"):warning=""
	else:warning="自动存档失败，请检查磁盘空间和写入权限"
	game.antialiasing.saved=ok
	return ok

func export_zip(file:String) -> bool:
	if not active or not game.hud.choosing or not save():
		status="本机存档未能保存，无法导出"
		return false
	if file.get_extension().to_lower()!="zip":file+=".zip"
	if FileAccess.file_exists(file):
		status="同名文件已存在，请改用新文件名"
		return false
	if not _archive(["pack",path,file]):
		status="导出失败，请检查目录权限和队伍文件"
		return false
	status="已导出  "+file.get_file().left(32)
	return true

func inspect(file:String) -> bool:
	pending={}
	status="无法导入，请检查存档格式、版本和文件完整性"
	if not active or not game.hud.choosing:return false
	var source:=FileAccess.open(file,FileAccess.READ)
	if not source or source.get_length()>17*1024*1024:return false
	source.close()
	var digest:=FileAccess.get_sha256(file)
	var temp:=directory.path_join("inspect-%d.json"%OS.get_process_id())
	if not _archive(["inspect",file,temp]):return false
	var data:=_read(temp)
	DirAccess.remove_absolute(temp)
	if data.is_empty() or FileAccess.get_sha256(file)!=digest:return false
	data.schema=SCHEMA
	data.version=version
	pending={"file":file,"digest":digest,"data":data,"teams":team_count}
	status=""
	return true

func install() -> bool:
	if pending.is_empty() or not game.hud.choosing:return false
	var selection:=pending
	pending={}
	status="导入失败，请检查文件和备份目录"
	if not _unchanged():return false
	var temp:=directory.path_join("import-%d.json"%OS.get_process_id())
	if not _write(temp,selection.data):return false
	var ok:=_archive(["install",selection.file,path,selection.digest,temp,_backup_name("before-import")])
	DirAccess.remove_absolute(temp)
	if not ok:return false
	signature=FileAccess.get_sha256(path)
	blocked=false
	warning=""
	_apply(selection.data)
	status="已导入。原存档已备份，选回训练家即可继续"
	return true

func choose(action:int) -> void:
	if not active or not game.hud.choosing or picker:return
	if action==3:
		if OS.shell_open(backups)!=OK:status="无法打开备份目录"
		return
	var dialog:=FileDialog.new()
	picker=dialog
	dialog.access=FileDialog.ACCESS_FILESYSTEM
	dialog.file_mode=FileDialog.FILE_MODE_SAVE_FILE if action==0 else FileDialog.FILE_MODE_OPEN_FILE
	dialog.title=["导出存档","导入存档","恢复自动备份"][action]
	dialog.add_filter("*.zip","Pokémong 存档")
	dialog.use_native_dialog=true
	game.add_child(dialog)
	dialog.current_dir=backups if action==2 else OS.get_system_dir(OS.SYSTEM_DIR_DOCUMENTS)
	if action==0:dialog.current_file="Pokemong-"+Time.get_datetime_string_from_system().replace(":","-")+".zip"
	dialog.canceled.connect(_finish_picker)
	dialog.file_selected.connect(func(file:String):
		_finish_picker()
		if action==0:export_zip(file)
		elif inspect(file):
			var menu=game.hud.menu
			menu.page=menu.IMPORT_CONFIRM
			menu.row=0
		game.hud.queue_redraw())
	dialog.popup_centered_ratio(.8)

func _finish_picker() -> void:
	if picker:picker.queue_free()
	picker=null
