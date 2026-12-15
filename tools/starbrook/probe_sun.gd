## Capture the same bridge pixels in two versions. Only the sun rotates.
## Run outside the project, with the output directory after --.
extends SceneTree

const DT := 1. / 60.
const COUNT := 120
const SAMPLE := Rect2i(245,255,782,259)
var game
var output:String

func _initialize() -> void:
	call_deferred("run")

func draw() -> void:
	await process_frame
	RenderingServer.force_draw(false, DT)

func capture(profile:String, frozen:bool) -> bool:
	var start := 12.+33./60.
	game.lights.set_source(profile=="blender")
	game.clock.seek(start)
	game.update_scene()
	for n in 12: await draw()
	var id := profile+("-control" if frozen else "")
	var file := FileAccess.open(output.path_join(id+".rgba"), FileAccess.WRITE)
	if not file: return false
	var axis:Vector3=game.lights.key.basis.z
	var fixed:Transform3D=game.camera.global_transform
	for i in (20 if frozen else COUNT):
		game.clock.seek(start+(0. if frozen else i*DT/30.))
		# At midday there is no moon blend. Leave time, actors, materials
		# and environment at the initial frame for an isolated sun test.
		var direction:Vector3=game.clock.sample().direction
		game.lights.key.look_at_from_position(direction*50.,Vector3.ZERO,Vector3.UP)
		await draw()
		var image:=root.get_texture().get_image()
		if image.get_size()!=Vector2i(1280,720) or fixed!=game.camera.global_transform: return false
		if image.get_format()!=Image.FORMAT_RGBA8: image.convert(Image.FORMAT_RGBA8)
		if i==0 and image.save_png(output.path_join(id+".png"))!=OK: return false
		file.store_buffer(image.get_region(SAMPLE).get_data())
	file.close()
	var change:=axis.angle_to(game.lights.key.basis.z)
	print("SUN ",id," sweep rad ",change," blur ",game.lights.key.shadow_blur," angle ",game.lights.key.light_angular_distance)
	return change<.00001 if frozen else change>.005

func run() -> void:
	root.set_flag(Window.FLAG_NO_FOCUS,true)
	root.mode=Window.MODE_MINIMIZED
	game=load("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	if game.has_method("enter_lobby"): game.enter_lobby()
	game.set_process_unhandled_key_input(false)
	game.hud.visible=false
	output=OS.get_cmdline_user_args()[0]
	DirAccess.make_dir_recursive_absolute(output)
	game.foot=Vector3(-2.9,4.846,-4.95)
	game.seconds=2.
	game.player.frame=6
	# Use the 3.1.2 camera from the reported near-post view in both builds.
	var anchor:=Vector3(-2.9,4.838,-4.7)
	var aim:=anchor+Vector3(0.,1.4,-.61)
	var yaw:=deg_to_rad(31.)
	var pitch:=deg_to_rad(21.5)
	var back:=Vector3(-sin(yaw)*cos(pitch),sin(pitch),cos(yaw)*cos(pitch))
	game.camera.frame(aim+back*18.7,aim,20.24,anchor+Vector3.UP*.84)
	print("FIXED ",game.camera.global_transform," fov ",game.camera.fov)
	for profile in ["classic","blender"]:
		for control in [true,false]:
			if not await capture(profile,control):
				push_error("Sun probe failed: "+profile)
				quit(1)
				return
	print("SUN checks passed")
	quit()
