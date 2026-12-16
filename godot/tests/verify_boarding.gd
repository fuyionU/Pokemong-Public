## Check the real train mesh, then sweep approach, yielding, threshold and
## aisle motion. Includes shared starting positions and a non-rider in front.
extends SceneTree
const Nav=preload("res://map/walkways.gd")
const Board=preload("res://map/boarding.gd")
const Motion=preload("res://map/train_motion.gd")
var failures:=0
var plans:=0
var minimum:=INF
var peak_speed:=0.

func check(ok:bool,label:String):
	if ok:return
	if failures<5:push_error(label)
	failures+=1

func geometry():
	var town:=preload("res://map/starbrook.scn").instantiate()
	var faces:=PackedVector3Array()
	for label in ["Train","LeftDoor","RightDoor"]:
		var part:MeshInstance3D=town.get_node(label)
		var transform:=part.transform
		transform.origin.x=Motion.STOP_X+{"Train":0.,"LeftDoor":-.806,"RightDoor":.806}[label]
		faces.append_array(transform*part.mesh.get_faces())
	var mesh:=TriangleMesh.new()
	check(mesh.create_from_faces(faces),"train triangles")
	for y in [9.66,10.12,10.65,11.27]:
		for dx in [-.64,0.,.64]:
			check(mesh.intersect_segment(Vector3(dx,y,-22.12),Vector3(dx,y,-24.06)).is_empty(),"clear door")
		for z in [-23.40,-23.70,-24.12]:
			check(mesh.intersect_segment(Vector3(0,y,z),Vector3(7.02,y,z)).is_empty(),"through aisle")
	for i in 71:
		var p:=Vector3(i*.10,9.646,Board.AISLE.y)
		check(not mesh.intersect_segment(p,p-Vector3.UP*.05).is_empty(),"continuous floor")
	town.free()

func sweep(people:Dictionary,line:Array,fps:int):
	var plan:=Board.new(people,line)
	var passed:=[]
	var gap:=INF
	var supported:=true
	var clear:=true
	plans+=1
	peak_speed=maxf(peak_speed,plan.speed)
	for frame in range(5*fps+1):
		var points:=[]
		var t:=frame/float(fps)
		for id in people:
			var p:=plan.point(id,t)
			supported=supported and p.y>8. and absf(p.x)<=6.41
			if p.z< -22.34 and p.z>Board.AISLE.y+.001:
				clear=clear and absf(p.x)<.001 and t>=.84
				if not id in passed:passed.append(id)
			for q:Vector3 in points:gap=minf(gap,Nav.xz(p-q).length())
			points.append(p)
	minimum=minf(gap,minimum)
	check(gap>Board.CLEARANCE-.001 and supported and clear and passed==line,"invalid path %s %s %s %s"%[people,line,passed,gap])
	for id in line:
		var p:=plan.point(id,5.)
		check(p.z==Board.AISLE.y and p.x>1. and is_equal_approx(plan.point(id,9.).x-p.x,Motion.distance(9.-Motion.EXPRESS_START)),"walk right and stay on train")

func _initialize():
	geometry()
	for p in [Vector2(-4.6,-21.55),Vector2(4.6,-21.55),Vector2(0,-19.1),Vector2(0,-18.1),Vector2(-4.69,-17.59),Vector2(4.69,-16),Nav.PLATFORM]:
		check(Nav.can_board(Nav.support(p)),"expanded prompt")
	for p in [Vector2(1.8,-21.3),Vector2(0,-22.1),Vector2(0,-15.96),Vector2(4.71,-17),Vector2(1.4,-17.8)]:
		check(not Nav.can_board(Nav.support(p)),"exclude posts, track and distant bridge")
	var landing:=Nav.support(Board.CENTRE)
	var people:={0:landing,1:landing,2:landing,3:landing}
	for fps in [15,30,60,120]:
		sweep(people,[0,1,2,3],fps)
		sweep(people,[1,3,2],fps)
		sweep(people,[3],fps)
	var rng:=RandomNumberGenerator.new()
	rng.seed=8118
	for trial in 720:
		for id in 4:
			var p:=Vector2(rng.randf_range(-4.69,4.69),rng.randf_range(-21.76,-21.51))
			if rng.randf()<.44:p=Vector2(rng.randf_range(-.75,.75),rng.randf_range(-21.49,-18.71))
			if trial>=360:
				if rng.randf()<.5:p=Vector2(rng.randf_range(-4.69,4.69),rng.randf_range(-17.59,-16.01))
				elif absf(p.x)<.76:p.y=rng.randf_range(-21.49,-17.6)
			people[id]=Nav.support(p)
		var line:=people.keys()
		line.sort_custom(func(a,b):
			var door:=Vector2(0,-22.46)
			return Nav.xz(people[a]).distance_to(door)<Nav.xz(people[b]).distance_to(door))
		line=line.slice(trial%4)
		sweep(people,line,30)
	print("BOARDING ",plans," plans, minimum centre spacing ",minimum," m, peak ",peak_speed," m/s, failures ",failures)
	quit(1 if failures else 0)
