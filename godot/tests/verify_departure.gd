## Exercise the same public entry as the desktop build, including input order.
extends SceneTree
const D=preload("res://system/departure.gd")
const Cast=preload("res://actors/cast.gd")
var failures:=0
var frames:=0
var checks:=0
func _initialize():run.call_deferred()
func check(ok:bool,label:String):
	checks+=1
	if not ok:
		if failures<8:push_error(label)
		failures+=1
func key(k:int):
	var e:=InputEventKey.new()
	e.keycode=k
	e.pressed=true
	root.push_input(e,true)
# With a GPU, inspect the shelf between the jamb and pendant at the
# end of the push-in. A hot fragment can bloom across the trainer's face.
func check_shelf():
	await RenderingServer.frame_post_draw
	var image:=root.get_texture().get_image()
	var hot:=0
	var dark:=0
	for y in range(168,360):
		for x in range(504,650):
			var c:=image.get_pixel(x,y)
			if c.r>.96 and c.g>.94 and c.b>.86:hot+=1
			# The right loaf on the middle shelf, before the trainer enters.
			if x>=628 and x<640 and y>=247 and y<259 and c.r<.25:dark+=1
	check(dark<72,"dark spot on middle shelf: %d pixels"%dark)
	check(hot<100,"bakery shelf highlight spill: %d pixels"%hot)

func run():
	var scene=load("res://title.tscn")
	for i in 4:
		var g=scene.instantiate()
		g.sound.output_enabled=false
		root.add_child(g)
		g.set_process(false)
		if i%2:g.clock.seek(12.)
		g.update_scene()
		key(KEY_ENTER)
		g.title.advance(6.)
		var old:Transform3D=g.camera.transform
		var fov:float=g.camera.fov
		key(KEY_1+i)
		if i<2:key(KEY_ENTER)
		else:
			var click:=InputEventMouseButton.new()
			click.position=g.hud.CONFIRM.get_center()
			click.button_index=MOUSE_BUTTON_LEFT
			click.pressed=true
			root.push_input(click,true)
		var d=g.departure
		check(d.playing and old.is_equal_approx(g.camera.transform) and absf(fov-g.camera.fov)<.002,"continuous opening")
		check(d.shop.removed==[544,10] and d.shop.has_node("BakeryInterior"),"two obstructing surfaces replaced")
		var goods:MeshInstance3D=d.shop.get_node("BreadsAndCups")
		check(goods.mesh.get_surface_count()==2 and goods.mesh.surface_get_array_index_len(0)>100000,"baked pastry mesh, glaze and contact shadows")
		check(g.player.key==Cast.PLAYERS.keys()[i] and not g.player.visible,"trainer concealed")
		key(KEY_ENTER)
		key(KEY_J)
		key(KEY_O)
		check(d.playing and g.waypoint<0 and not g.online.dialog,"no early input")
		var dt:float=1./[60.,30.,24.,15.][i]
		var angles:=0.
		var last:Vector3=g.foot
		var steps:={}
		while d.playing and d.elapsed<D.END:
			d.advance(dt)
			frames+=1
			if d.elapsed>=3.21 and d.elapsed-dt<3.21 and DisplayServer.get_name()!="headless":
				await check_shelf()
			angles=maxf(angles,d.shop.leaves[0].rotation.y)
			check(g.foot.distance_to(last)<dt*3.+.01,"foot at %.3f  z %.3f height %.3f speed %.3f"%[d.elapsed,g.foot.z,g.foot.y,g.foot.distance_to(last)/dt])
			last=g.foot
			if g.player.visible and d.playing:
				steps[g.player.frame]=true
				var screen:Vector2=g.camera.unproject_position(g.foot+Vector3.UP*.77)
				check(screen.x>40 and screen.x<1240 and screen.y>50 and screen.y<670,"within frame")
			if g.foot.z>6.14 and g.foot.z<7.52:
				check(absf(g.foot.x+23.47)<.02 and g.foot.y>.19,"through centre of doorway")
				check(d.shop.leaves[0].rotation_degrees.y>85. and d.shop.leaves[1].rotation_degrees.y< -85.,"hinge clearance")
				check(absf(g.player.hand_position.x+23.47)<.51,"lantern inside jambs")
			elif g.foot.z>=7.68 and g.foot.z<=7.84:
				check(is_equal_approx(g.foot.y,.128),"lower tread")
			elif g.foot.z>=7.96:
				check(is_equal_approx(g.foot.y,D.Nav.SOLE),"pavement")
		check(angles>1.52 and d.shop.leaves[0].rotation.y==0. and d.shop.leaves[1].rotation.y==0.,"both doors closed")
		check(steps.has(4) and steps.has(5) and steps.has(9),"side turn and both legs")
		check(g.foot==D.Nav.SPAWN and g.camera.gallery=="" and g.hud.modulate.a==1.,"handoff")
		g.simulate(.03,Vector2.RIGHT)
		check(g.foot.x>D.Nav.SPAWN.x,"movement after exit")
		print("EXIT ",g.player.key," ",g.clock.label()," time ",d.elapsed," steps ",steps.keys())
		g.free()
		await process_frame
	print("DEPARTURE ",frames," frames ",checks," checks ",failures," failures")
	quit(1 if failures else 0)
