## One outstanding frame at a time. The worker alone touches the blocking
## pipes. Godot keeps rendering the 3D stadium while Swing runs headlessly.
extends TextureRect
signal snapshot(data:String)
signal ended(reason:String)
signal audio_batch(cues:String)

const SIZE:=Vector2i(1280,720)
const BYTES:=1280*720*4
const INSET:=Vector2(80,10)
const KEYS:={KEY_ENTER:10,KEY_KP_ENTER:10,KEY_SPACE:32,KEY_ESCAPE:27,
	KEY_LEFT:37,KEY_UP:38,KEY_RIGHT:39,KEY_DOWN:40}
var process:Dictionary
var worker:=Thread.new()
var request:=Semaphore.new()
var pending:=false
var packet:=""
var events:=PackedStringArray()
var pointer:=""
var stamp:=0
var frames:=0
var active:=false
var station:=false
var editor:=false
var backdrop:TextureRect
var saved_aspect:=Window.CONTENT_SCALE_ASPECT_KEEP
var last_poll:=0
var error:=""

static func jar_path() -> String:
	var candidates:=[
		OS.get_executable_path().get_base_dir().path_join("build/StarIsles.jar"),
		OS.get_executable_path().get_base_dir().path_join("../Resources/StarIsles.jar"),
		ProjectSettings.globalize_path("res://../build/StarIsles.jar"),
		ProjectSettings.globalize_path("res://StarIsles.jar"),
	]
	for path in candidates:
		if FileAccess.file_exists(path):return path.simplify_path()
	return ""

static func java_path() -> String:
	var binary:="java.exe" if OS.get_name()=="Windows" else "java"
	if OS.get_name()=="Windows":
		var bundled:=OS.get_executable_path().get_base_dir().path_join("runtime/bin/java.exe")
		if FileAccess.file_exists(bundled):return bundled
	var home:=OS.get_environment("JAVA_HOME")
	if not home.is_empty() and FileAccess.file_exists(home.path_join("bin/"+binary)):
		return home.path_join("bin/"+binary)
	if OS.get_name()=="macOS":return "/usr/bin/java"
	return binary

# 只读取一次对战包里的同一张 PNG，避免每帧在 Java 管道中传输静态背景。
func _load_backdrop() -> void:
	var bundle:=ZIPReader.new()
	if bundle.open(jar_path())!=OK:return
	var png:=bundle.read_file("art/ui/lobby-echo.png")
	bundle.close()
	var image:=Image.new()
	if png.is_empty() or image.load_png_from_buffer(png)!=OK:return
	backdrop=TextureRect.new()
	backdrop.texture=ImageTexture.create_from_image(image)
	backdrop.expand_mode=TextureRect.EXPAND_IGNORE_SIZE
	backdrop.texture_filter=CanvasItem.TEXTURE_FILTER_LINEAR
	backdrop.show_behind_parent=true
	backdrop.mouse_filter=Control.MOUSE_FILTER_IGNORE
	backdrop.hide()
	add_child(backdrop)
	get_viewport().size_changed.connect(_fit_menu)

func _fit_menu() -> void:
	if not backdrop.visible:return
	var area:=get_viewport_rect().size
	var native:=backdrop.texture.get_size()
	var cover:=maxf(area.x/native.x,area.y/native.y)
	position=((area-size)*.5).floor()
	backdrop.size=(native*cover).ceil()
	backdrop.position=Vector2(area.x-backdrop.size.x,(area.y-backdrop.size.y)*.5).floor()-position

func show_menu(enabled:bool) -> void:
	if not backdrop or backdrop.visible==enabled:return
	backdrop.visible=enabled
	if enabled:
		saved_aspect=get_window().content_scale_aspect
		get_window().content_scale_aspect=Window.CONTENT_SCALE_ASPECT_EXPAND
		_fit_menu()
	else:
		get_window().content_scale_aspect=saved_aspect
		position=Vector2.ZERO

func start(trainer:String,host:="",port:=24680,code:="") -> void:
	size=Vector2(SIZE)
	mouse_filter=Control.MOUSE_FILTER_IGNORE
	texture_filter=CanvasItem.TEXTURE_FILTER_NEAREST
	# Keep the Java canvas at its native pixel grid.
	var args:=PackedStringArray(["-Dfile.encoding=UTF-8","-Djava.awt.headless=true","-cp",jar_path(),"arena.client.StarbrookBattle",trainer,"--sound"])
	station=not code.is_empty()
	if station:
		_load_backdrop()
		if backdrop:args.insert(0,"-Dstarisles.menuUnderlay=true")
		args.remove_at(args.size()-1)
		args.append_array(PackedStringArray(["--station",host,str(port),code]))
		visible=false
	process=OS.execute_with_pipe(java_path(),args,true)
	if process.is_empty():
		ended.emit("无法启动对战，请检查 Java 17 或更高版本。")
		return
	active=true
	stamp=Time.get_ticks_msec()
	if worker.start(_exchange)!=OK:_finish("无法启动对战线程。")

# A pipe can return just the bytes currently buffered, even in blocking mode.
func _read_exact(pipe:FileAccess,length:int) -> PackedByteArray:
	var bytes:=PackedByteArray()
	while bytes.size()<length:
		var chunk:=pipe.get_buffer(length-bytes.size())
		if chunk.is_empty():break
		bytes.append_array(chunk)
	return bytes

func _exchange() -> void:
	var pipe:FileAccess=process.stdio
	while true:
		request.wait()
		if packet.is_empty():return
		pipe.store_string(packet)
		pipe.flush()
		var header:=_read_exact(pipe,4)
		if header.size()!=4:
			_receive.call_deferred(-2,PackedByteArray())
			return
		var meta:=""
		if station:
			var n:=header.decode_s32(0)
			if n<=0 or n>8192:
				_receive.call_deferred(-2,PackedByteArray())
				return
			meta=_read_exact(pipe,n).get_string_from_utf8()
			header=_read_exact(pipe,4)
			if header.size()!=4:
				_receive.call_deferred(-2,PackedByteArray())
				return
		var cue_size:=header.decode_s32(0)
		if cue_size<0 or cue_size>16384:
			_receive.call_deferred(-2,PackedByteArray())
			return
		var cues:=_read_exact(pipe,cue_size)
		header=_read_exact(pipe,4)
		if header.size()!=4 or cues.size()!=cue_size:
			_receive.call_deferred(-2,PackedByteArray())
			return
		var length:=header.decode_s32(0)
		var pixels:=PackedByteArray()
		if length>0 and length<=BYTES+8192:
			var data:=_read_exact(pipe,length)
			if data.size()==length:pixels=data.decompress(BYTES,FileAccess.COMPRESSION_DEFLATE)
		_receive.call_deferred(length,pixels,cues.get_string_from_ascii(),meta)
		if length<=0 and length!=-1:return

func _receive(length:int,pixels:PackedByteArray,cues:="",meta:="") -> void:
	if not active:return
	pending=false
	if station and not meta.is_empty():
		stamp=Time.get_ticks_msec()
		snapshot.emit(meta)
		if not active:return
	if length==-1:return
	if length==0:
		_finish(error)
		return
	if pixels.size()!=BYTES:
		push_warning("Java frame size %d, decoded %d" % [length,pixels.size()])
		_finish("对战连接中断，请检查 Java 17 和对战包。")
		return
	var img:=Image.create_from_data(SIZE.x,SIZE.y,false,Image.FORMAT_RGBA8,pixels)
	if texture==null:texture=ImageTexture.create_from_image(img)
	else:(texture as ImageTexture).update(img)
	stamp=Time.get_ticks_msec()
	frames+=1
	if not cues.is_empty():audio_batch.emit(cues)

func _process(_dt:float) -> void:
	if not active:return
	if Time.get_ticks_msec()-stamp>12000:
		_finish("对战系统未响应，请检查 Java 和对战包。")
		return
	if pending:return
	var now:=Time.get_ticks_msec()
	if station and not visible and events.is_empty() and now-last_poll<35:return
	last_poll=now
	if pointer!="":events.append(pointer)
	pointer=""
	events.append("FRAME")
	packet="\n".join(events)+"\n"
	events.clear()
	pending=true
	request.post()

func command(line:String) -> void:
	if active:events.append("CMD "+line)

func forward(event:InputEvent) -> void:
	if not active or frames==0 or events.size()>100:return
	if event is InputEventKey and event.pressed and not event.echo:
		if editor and event.keycode!=KEY_ESCAPE:
			var c:int=8 if event.keycode==KEY_BACKSPACE else (10 if event.keycode in [KEY_ENTER,KEY_KP_ENTER] else event.unicode)
			if c>0:events.append("TYPE %d"%c)
			return
		var code:int=KEYS.get(event.keycode,event.keycode)
		if code>=0 and code<=127:events.append("KEY %d"%code)
	elif event is InputEventMouse:
		var p:Vector2=event.position-position-INSET
		var xy:=" %d %d"%[floori(p.x),floori(p.y)]
		if event is InputEventMouseMotion:
			pointer=("DRAG" if editor and event.button_mask&MOUSE_BUTTON_MASK_LEFT else "MOVE")+xy
		elif event is InputEventMouseButton:
			if not pointer.is_empty():
				events.append(pointer)
				pointer=""
			if not event.pressed:
				if station and event.button_index==MOUSE_BUTTON_LEFT:events.append("UP"+xy)
				return
			match event.button_index:
				MOUSE_BUTTON_LEFT:events.append("CLICK"+xy)
				MOUSE_BUTTON_RIGHT:
					if editor:events.append("RIGHT"+xy)
				MOUSE_BUTTON_WHEEL_UP:events.append("WHEEL -1")
				MOUSE_BUTTON_WHEEL_DOWN:events.append("WHEEL 1")

func _finish(message:String) -> void:
	active=false
	_shutdown()
	ended.emit(message)

func _exit_tree() -> void:
	_shutdown()

func _shutdown() -> void:
	show_menu(false)
	if process.is_empty():return
	active=false
	if pending and OS.is_process_running(process.pid):OS.kill(process.pid)
	if worker.is_started():
		# Wake an idle worker or let a closed pipe release a blocked read.
		packet=""
		request.post()
		worker.wait_to_finish()
	process.stdio.close()
	process.stderr.close()
	process.clear()
