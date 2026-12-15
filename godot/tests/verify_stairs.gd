## Test actual sprite pixels against the Blender triangles, independently of
## the collision height function. Run from the source project in headless mode.
extends SceneTree

const Game=preload("res://main.gd")
const Nav=preload("res://map/walkways.gd")
const UNIT=preload("res://actors/resident.gd").UNIT
var game:Game
var surface:=TriangleMesh.new()
var soles:Array=[]
var traversals:=0
var samples:=0
var penetrations:=0
var lantern_hits:=0
var failures:=0
var ground_gap:=INF

func _initialize() -> void:
	call_deferred("run")

func fail(reason:String) -> void:
	if failures<5:push_error(reason)
	failures+=1

func read_shoes() -> void:
	soles.clear()
	var image:Image=game.player.paint.get_shader_parameter("sheet").get_image()
	if image.is_compressed():image.decompress()
	for frame in 12:
		var edge:=PackedVector3Array()
		for x in 32:
			for y in range(31,25,-1):
				if image.get_pixel(frame*32+x,y).a>.48:
					# Lower edge of the last opaque pixel in each column.
					edge.append(Vector3((x-15.5)*UNIT,(15.-y)*UNIT,0.))
					break
		if edge.is_empty():fail("No shoe pixels on frame "+str(frame))
		soles.append(edge)

func build_surface(row:Array) -> void:
	var area:=AABB(Vector3(row[0]-2.3,row[2]-.3,row[1]-row[3]*Nav.TREAD-.95),
			Vector3(4.6,row[3]*Nav.STEP+2.,row[3]*Nav.TREAD+2.))
	var faces:=PackedVector3Array()
	for part in game.stage.town.get_children():
		if part.is_in_group("braziers") or part.name=="Lantern":continue
		if area.intersects(part.global_transform*part.get_aabb()):
			faces.append_array(part.global_transform*part.mesh.get_faces())
	surface=TriangleMesh.new()
	if not surface.create_from_faces(faces):fail("No geometry on stairs "+str(row[0]))

func sample() -> void:
	var art:=game.player.art
	var near:=INF
	for p in soles[game.player.frame]:
		var foot:Vector3=art.global_transform*p
		var hit:=surface.intersect_segment(foot+Vector3.UP*.42,foot-Vector3.UP*.55)
		if hit.is_empty():continue
		var gap:float=foot.y-hit.position.y
		near=minf(gap,near)
	ground_gap=minf(ground_gap,near)
	if near<-.0001:
		penetrations+=1
		fail("%s frame %d intersects geometry at %s" % [game.player.key,game.player.frame,game.foot])
	if near>.101:fail("No foot near a supporting tread at "+str(game.foot))
	# Test the hanging lantern against end posts and the stone curb.
	var lantern:=game.stage.props.lantern
	var lamp:=lantern.global_transform
	var handle:=lamp*game.stage.props.Lantern.GRIP
	if not handle.is_equal_approx(game.player.hand_position): fail("Detached handle at "+str(game.foot))
	var bounds:=lantern.get_aabb()
	# Trace the full height at both edges and the centre of the pixel card.
	for x in [bounds.position.x,0.,bounds.end.x]:
		var top:=lamp*Vector3(x,bounds.end.y,0.)
		var bottom:=lamp*Vector3(x,bounds.position.y,0.)
		if not surface.intersect_segment(top,bottom).is_empty():
			lantern_hits+=1
			fail("Lantern intersects the stair at "+str(game.foot))
			break
	samples+=1

func traverse(row:Array,lane:float,direction:int,fast:bool,rate:int) -> void:
	var low:float=row[1]+.395
	var high:float=row[1]-row[3]*Nav.TREAD-.39
	game.reset_position()
	game.foot=Nav.support(Vector2(row[0]+lane,low if direction<0 else high))
	if game.foot.y<0.:
		fail("Blocked landing "+str(game.foot))
		return
	game.camera.follow(game.foot,0.,true)
	game.update_scene()
	for i in range(rate*4):
		game.simulate(1./rate,Vector2(0.,direction),fast)
		sample()
		if (direction<0 and game.foot.z<=high+.1) or (direction>0 and game.foot.z>=low-.1):
			traversals+=1
			return
	fail("Unable to finish flight from "+str(row)+" at "+str(game.foot))

func run() -> void:
	game=load("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	game.enter_lobby()
	game.clock.seek(3.+41./60.)
	var rates:=[20,60]
	if "extended" in OS.get_cmdline_user_args():rates=[10,20,30,60,120]
	for id in game.Cast.PLAYERS:
		game.player.choose_trainer(id)
		read_shoes()
		for stair in Nav.STAIRS:
			build_surface(stair)
			var edge:float=stair[4]*.5-Nav.POST_CLEARANCE-.002
			for lane in [-edge,0.,edge]:
				for direction in [-1,1]:
					for fast in [false,true]:
						for rate in rates:traverse(stair,lane,direction,fast,rate)
	print("STAIRS ",traversals," traversals, ",samples," poses, min gap ",snappedf(ground_gap,.0001),
		" m, shoe intersections ",penetrations,", lantern intersections ",lantern_hits,", failures ",failures)
	quit(0 if failures==0 else 1)
