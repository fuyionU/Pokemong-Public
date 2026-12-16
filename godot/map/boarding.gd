## One immutable set of paths for the whole platform. Two lateral lanes
## (landing and bridge) meet at the central stairs. Negative Z leads to the door.
extends RefCounted
const Nav=preload("res://map/walkways.gd")
const Motion=preload("res://map/train_motion.gd")
const GAP:=1.54
const CLEARANCE:=1.42
# Standing marks project onto four separate windows from beneath the shelter.
const WINDOWS:=[1.24,2.73,4.92,6.40]
const CENTRE:=Vector2(0.,Nav.LANDING_Z)
const AISLE:=Vector2(0.,-23.70)
const SLOTS:=[Vector2i.ZERO,Vector2i.LEFT,Vector2i.RIGHT,Vector2i.DOWN,
	Vector2i(-2,0),Vector2i(2,0),Vector2i(0,2),Vector2i(-3,0),Vector2i(3,0),
	Vector2i(0,3),Vector2i(-1,3),Vector2i(1,3),Vector2i(-2,3),Vector2i(2,3),
	Vector2i(-3,3),Vector2i(3,3)]
const ALIGN:=.84
const LAST_STEP:=4.91
var paths:Dictionary={}
var occupants:Dictionary={}
var order:Array=[]
var speed:=3.24
var cursor:=0.
var release:=0.
var window_shot:=0.

static func spot(cell:Vector2i) -> Vector2:
	# The two waiting places on the stairs both remain inside E range.
	return CENTRE+Vector2(cell.x*GAP,cell.y*CLEARANCE)

static func landing(id:int) -> Vector2:
	return spot([Vector2i.ZERO,Vector2i.LEFT,Vector2i.RIGHT,Vector2i(-2,0)][id])

# Allocate only occupied stretches of the landing. Tie-break by lobby id,
# including simultaneous arrivals at exactly the same point.
static func places(people:Dictionary) -> Dictionary:
	var cells:Dictionary={}
	var ids:=people.keys()
	ids.sort_custom(func(a,b):
		var da:=Nav.xz(people[a]).distance_squared_to(CENTRE)
		var db:=Nav.xz(people[b]).distance_squared_to(CENTRE)
		return a<b if da==db else da<db)
	for id in ids:
		var best:=INF
		var chosen:Vector2i
		for cell:Vector2i in SLOTS:
			if cells.has(cell):continue
			var cost:=spot(cell).distance_squared_to(Nav.xz(people[id]))
			if cost<best:
				best=cost
				chosen=cell
		cells[chosen]=id
	return cells

# A close pair can already be touching when a network snapshot arrives.
# Resolve overlapping snapshots before the first step of the queue.
static func starts(people:Dictionary,cells:Dictionary) -> Dictionary:
	var from:=people.duplicate()
	for cell:Vector2i in cells:
		var id:int=cells[cell]
		var p:=Nav.xz(people[id])
		var end:=spot(cell)
		# Align within one walkable strip. Never cut across the stair posts.
		var landing:=p.y<=-21.50 and cell.y==0
		var bridge:=p.y>=Nav.BRIDGE_EDGE and cell.y==3
		var stairs:=absf(p.x)<=.76 and cell.x==0
		if not (landing or bridge or stairs):
			from[id]=Nav.support(end)
	for pass_index in people.size():
		var changed:=false
		for a in people:
			for b in people:
				if a>=b:continue
				# Closest approach over the entire simultaneous alignment,
				# not just at the two endpoints.
				var ab:=Nav.xz(from[a]-from[b])
				var goal:=spot(cells.find_key(a))-spot(cells.find_key(b))
				if Geometry2D.get_closest_point_to_segment(Vector2.ZERO,ab,goal).length()>=CLEARANCE-.0001:continue
				for id in [a,b]:
					from[id]=Nav.support(spot(cells.find_key(id)))
				changed=true
		if not changed:break
	return from

func _init(people:Dictionary,line:Array):
	order=line.duplicate()
	occupants=places(people)
	var initial:=starts(people,occupants)
	for cell:Vector2i in occupants:
		var id:int=occupants[cell]
		var p:Vector3=initial[id]
		var target:=spot(cell)
		# Each key stores world X, world Z and time relative to full opening.
		paths[id]=[Vector3(p.x,p.z,-ALIGN),Vector3(target.x,target.y,0.)]
	var finish:=0.
	for i in order.size():
		var id:int=order[i]
		_advance_to_head(id)
		occupants.erase(Vector2i.ZERO)
		# Wait until the previous passenger has turned right, including
		# their trailing arm. The threshold never contains two people.
		cursor=maxf(cursor,release)
		var turn:=cursor+CENTRE.distance_to(AISLE)
		var seat:float=WINDOWS[order.size()-i-1] if order.size()>1 else WINDOWS[1]
		_segment(id,cursor,turn,AISLE)
		_segment(id,turn,turn+seat,AISLE+Vector2.RIGHT*seat)
		finish=maxf(finish,turn+seat)
		cursor=turn
		release=turn+GAP
	# One speed for everyone, so everyone clears the door before it closes.
	# Distances are the clock until this point. No per-client timers or snaps.
	speed=maxf(speed,finish/(LAST_STEP-ALIGN))
	window_shot=ALIGN+(release-.38)/speed
	for path:Array in paths.values():
		for i in range(1,path.size()):path[i].z/=speed

func _segment(id:int,start:float,end:float,to:Vector2) -> void:
	var path:Array=paths[id]
	var last:Vector3=path.back()
	if start>last.z:path.append(Vector3(last.x,last.y,start))
	path.append(Vector3(to.x,to.y,end))

# Push a continuous row one place, furthest first, all at the same speed.
# If a stair and a lateral move meet, finish the sidestep before advancing.
func _shift(cell:Vector2i,dir:Vector2i) -> void:
	var dest:=cell+dir
	if occupants.has(dest):_shift(dest,dir)
	var id:int=occupants[cell]
	_segment(id,cursor,cursor+GAP,spot(dest))
	occupants.erase(cell)
	occupants[dest]=id

func _advance_to_head(id:int) -> void:
	var cell:Vector2i=occupants.find_key(id)
	while cell!=Vector2i.ZERO:
		# Reach the stair axis along the bridge before climbing.
		var dir:=Vector2i(-signi(cell.x),0) if cell.x!=0 else Vector2i.UP
		if dir==Vector2i.UP and occupants.has(Vector2i.ZERO):
			var side:=Vector2i.RIGHT if occupants.has(Vector2i.LEFT) else Vector2i.LEFT
			_shift(Vector2i.ZERO,side)
			cursor+=GAP
		_shift(cell,dir)
		cursor+=GAP
		cell+=dir

func point(id:int,t:float) -> Vector3:
	var path:Array=paths[id]
	var p:Vector3=path.back()
	var local:=t-ALIGN
	for i in range(1,path.size()):
		var end:Vector3=path[i]
		if local>end.z:continue
		var start:Vector3=path[i-1]
		p=start.lerp(end,clampf(inverse_lerp(start.z,end.z,local),0.,1.))
		break
	if p.y>Nav.LANDING_Z:return Nav.support(Vector2(p.x,p.y))
	var travel:=Motion.distance(t-Motion.EXPRESS_START) if id in order else 0.
	return Vector3(p.x+travel,9.646,p.y)

func walk(actor:Node3D,id:int,t:float,previous:Vector3) -> Vector3:
	var here:=point(id,t)
	var step:=Nav.xz(here-previous)
	if t>Motion.EXPRESS_START or step.length_squared()<.0000001:
		actor.walk(0.,Vector2.DOWN if here.z<=AISLE.y+.01 else Vector2.UP)
	else:
		actor.walk(step.length(),step.normalized())
	return here
