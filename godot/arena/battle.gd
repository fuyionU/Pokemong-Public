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
var search:LineEdit
var search_kind:=""
var search_dirty:=false
var search_value:=""
var pan_distance:=0.
var last_pan:=0
var last_pan_page:=0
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
		_create_search()
		args.insert(0,"-Dstarisles.nativeSearch=true")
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
		var field:=""
		if meta.begins_with("FIELD\t"):
			field=meta.get_slice("\n",0)
			meta=meta.substr(field.length()+1)
		snapshot.emit(meta)
		if not active:return
		_sync_search(field)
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
	_queue_search()
	var now:=Time.get_ticks_msec()
	if station and not visible and events.is_empty() and now-last_poll<35:return
	last_poll=now
	if pointer!="":events.append(pointer)
	pointer=""
	events.append("FRAME")
	packet="\n".join(events)+"\n"
	events.clear()
	search_dirty=false
	pending=true
	request.post()

func command(line:String) -> void:
	if active:events.append("CMD "+line)

# 让窗口原生输入框接收输入法组词、选词和粘贴，仅把已提交的文本传给本地筛选器。
func _create_search() -> void:
	search=LineEdit.new()
	search.hide()
	search.max_length=40
	search.add_theme_font_override("font",preload("res://art/fonts/fusion-pixel-12px-monospaced-zh_hans.ttf"))
	search.add_theme_font_size_override("font_size",16)
	for key in ["normal","focus"]:
		var style:=StyleBoxFlat.new()
		style.bg_color=Color("202144")
		style.set_border_width_all(2)
		style.border_color=Color("78e9ec") if key=="focus" else Color("515780")
		style.set_corner_radius_all(4)
		style.content_margin_left=12
		style.content_margin_right=10
		search.add_theme_stylebox_override(key,style)
	search.add_theme_color_override("font_color",Color("fff9e8"))
	search.add_theme_color_override("font_placeholder_color",Color("b8bfde"))
	search.add_theme_color_override("caret_color",Color("78e9ec"))
	search.text_submitted.connect(func(_value:String):search.release_focus())
	search.gui_input.connect(func(event:InputEvent):
		if event is InputEventKey and event.pressed and event.keycode==KEY_ESCAPE:
			search.accept_event()
			if event.echo:return
			if search.has_ime_text():search.cancel_ime()
			else:search.release_focus())
	add_child(search)

# 整段上屏可能不发 text_changed。每帧及点击前比较已提交文本，组词期间保留候选。
func _queue_search() -> void:
	if search_kind.is_empty() or search.has_ime_text() or search.text==search_value:return
	pan_distance=0.
	search_value=search.text
	var encoded:="" if search_value.is_empty() else Marshalls.utf8_to_base64(search_value)
	events.append("SEARCH "+search_kind+" "+encoded)
	search_dirty=true

func _sync_search(field:String) -> void:
	var parts:=field.split("\t")
	var kind:=parts[1] if editor and parts.size()==7 else ""
	if search_kind!=kind:
		pan_distance=0.
		search.release_focus()
		search_kind=kind
		search_dirty=false
		search.visible=not kind.is_empty()
		if kind.is_empty():return
		search.position=INSET+Vector2(int(parts[2]),int(parts[3]))
		search.size=Vector2(int(parts[4]),int(parts[5]))
		search.placeholder_text="中文 / 英文 / 编号" if kind=="BOX" else "名称 / 英文 / 编号"
	elif kind.is_empty() or search_dirty or search.has_ime_text() or search.text!=search_value:
		# 不用延迟到达的快照覆盖本地尚未发送的输入。
		return
	search_value=Marshalls.base64_to_utf8(parts[6]) if not parts[6].is_empty() else ""
	if search.text!=search_value:search.text=search_value

# 触控板会连续发送小幅平移。只在仓库里累计纵向距离，避免惯性滚动一次跳过许多页。
func _pan_warehouse(delta:Vector2) -> void:
	if absf(delta.y)<=absf(delta.x):return
	var now:=Time.get_ticks_msec()
	if now-last_pan>220 or delta.y*pan_distance<0.:pan_distance=0.
	last_pan=now
	pan_distance+=delta.y
	if absf(pan_distance)<2. or now-last_pan_page<100:return
	events.append("WHEEL 1" if pan_distance>0. else "WHEEL -1")
	pan_distance=0.
	last_pan_page=now

func forward(event:InputEvent) -> void:
	if not active or frames==0 or events.size()>100:return
	_queue_search()
	if event is InputEventKey and event.pressed and not event.echo:
		if editor and event.keycode!=KEY_ESCAPE:
			if not search_kind.is_empty():return
			var c:int=8 if event.keycode==KEY_BACKSPACE else (10 if event.keycode in [KEY_ENTER,KEY_KP_ENTER] else event.unicode)
			if c>0:events.append("TYPE %d"%c)
			return
		var code:int=KEYS.get(event.keycode,event.keycode)
		if code>=0 and code<=127:events.append("KEY %d"%code)
	elif event is InputEventPanGesture and search_kind=="BOX":
		_pan_warehouse(event.delta)
	elif event is InputEventMouse:
		var p:Vector2=event.position-position-INSET
		var xy:=" %d %d"%[floori(p.x),floori(p.y)]
		if event is InputEventMouseMotion:
			pointer=("DRAG" if editor and event.button_mask&MOUSE_BUTTON_MASK_LEFT else "MOVE")+xy
		elif event is InputEventMouseButton:
			if event.pressed and event.button_index in [MOUSE_BUTTON_LEFT,MOUSE_BUTTON_RIGHT] and search and search.has_focus():
				search.release_focus()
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
