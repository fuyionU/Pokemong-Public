## Starbrook's walkable surfaces. X is east and Vector2.y is the Godot Z axis
## (south). All boundaries already include clearance for one traveller's feet.
## The same function supports human input, the review walk and the regressions.
extends RefCounted
const VOID := -1000.
# Paving and scattered leaves reach 39 mm above each course.
const SOLE := .046
const SPAWN := Vector3(-23.,SOLE,12.)
const STEP := .20
const TREAD := 1./3.
# The ashlar facing projects 13 mm + half its 73 mm thickness in front
# of each Blender riser. Cross the nose before the shoe meets that face.
const NOSING := .050
const POST_CLEARANCE := .41 + .63 # stone cap, carried lamp and the widest trainer sprite
const MAX_SUBSTEP := .065
const RISE := .22
const TALK_RANGE := 2.06
const RESIDENTS = preload("res://actors/resident.gd")
# x, south end, lower level, tread count and full stone width
const STAIRS := [
	[0.,-18.2,8.,8,3.6],
	[-14.,7.,0.,12,3.3], [-10.,0.,2.4,12,3.3], [-19.,-26./3.,4.8,16,2.9],
	[20.,7.,0.,12,3.3], [14.,0.,2.4,12,3.3], [12.,-26./3.,4.8,16,2.9],
]
# Contiguous terraces, then the three bridges (bounded by the inside of the rails).
const STREETS := [
	[-4.70,4.70,-21.77,-21.50,9.6],
	[-28.14,-8.53,3.63,16.95,0.], [8.53,23.53,3.63,16.95,0.],
	[-19.36,-8.62,-3.34,2.36,2.4], [8.63,21.34,-3.34,2.36,2.4],
	[-27.75,-8.52,-13.36,-4.66,4.8], [8.51,27.24,-13.36,-4.66,4.8],
	[-19.99,-8.52,-19.02,-14.64,8.], [8.52,18.96,-19.02,-14.64,8.],
	# Allow the shoulders and lamp to clear the projecting pier caps, even
	# when walking along the near side of the bridge between the towers.
	[-8.72,8.72,-7.06,-4.94,4.8], [-8.72,8.72,-18.08,-15.92,8.],
	[-8.72,8.72,12.91,15.09,0.], [-2.41,2.41,11.56,16.43,0.]
]
# Footprints of buildings, shop fronts, flower beds, benches and loading bays.
const BOXES := [
	[-2.81,-1.36,15.79,17.31], [1.36,2.81,15.79,17.31],
	[-2.91,-1.72,11.2,12.39], [1.72,2.91,11.2,12.39],
	[-28.6,-18.62,2.98,9.16], [-20.19,-15.89,7.59,10.01],
	[-29.5,-27.24,11.32,13.61], [-28.98,-24.38,15.98,18.3],
	[-18.84,-15.97,3.43,7.64], [-9.94,-8.,3.01,9.65],
	[7.92,14.53,3.35,9.73], [7.91,9.56,9.29,11.37], [13.93,18.24,3.57,6.19],
	[14.05,16.33,6.16,10.21], [23.,31.,3.41,10.3],
	[11.27,15.,15.66,17.53], [8.31,9.51,16.21,17.77],
	[-20.18,-12.25,-3.75,-.75], [8.24,11.9,-3.76,-.92],
	[16.94,20.14,-3.67,-.18],
	[-30.,-22.51,-13.99,-5.96], [-15.89,-8.91,-14.,-9.09],
	[-15.95,-13.32,-9.55,-8.25], [-9.39,-7.7,-13.8,-9.26],
	[8.27,10.5,-13.87,-7.76], [14.51,27.85,-14.,-7.73],
	[23.66,26.21,-5.62,-4.31], [25.93,28.61,-9.28,-5.92],
	[16.64,18.28,-8.27,-7.19], [23.94,25.27,-7.47,-6.74],
	[-10.29,-7.91,-19.44,-18.1], [7.9,10.3,-19.44,-18.1],
	# The station rises through the upper east terrace. Allow .63 m for
	# the sprite and lamp around the projecting bay and the rear wall.
	[14.85,16.26,-17.18,-14.], [15.63,19.,-17.68,-14.],
]
# Radius includes the body. Fixed NPCs are supplied separately.
const POSTS := [
	[-2.08,12.92,.69], [2.08,12.92,.69],
	[-25.78,10.49,.70], [-20.39,11.04,.55], [-12.27,16.35,.55],
	[-9.26,10.91,.55], [-11.45,7.22,.43], [-11.87,8.22,.76],
	[-26.51,10.09,.76], [-27.08,9.54,.61], [-21.,9.51,.61],
	[-15.71,9.21,.61], [-27.53,14.16,.61], [-11.84,17.16,.61],
	[-10.83,17.16,.61], [-19.34,16.56,.78], [-8.29,15.76,.64],
	[8.29,15.76,.64], [9.06,9.79,.57], [10.03,9.83,.62], [10.7,9.68,.62],
	[13.63,10.33,.76], [17.04,10.28,.46], [17.81,6.43,.6], [23.15,11.,.70],
	[-17.22,-6.98,.45], [-21.8,-4.5,.58], [-17.01,-10.85,.66],
	[17.35,-7.57,.57], [18.3,-7.31,.54], [23.7,-7.31,.54],
	[9.21,-4.5,.58], [10.94,-7.43,.49], [26.8,-4.5,.55],
	[-15.,-19.4,.72], [15.,-19.4,.72]
]
# Authored bends follow the second study's routes.json. Positions are metres,
# not a video animation: every frame is still resolved against the walk field.
const MAIN := [
	Vector2(-23,12),Vector2(-14,12),Vector2(-14,7),Vector2(-14,3),Vector2(-14,1.45),
	Vector2(-10,1.45),Vector2(-10,0),Vector2(-10,-4),Vector2(-10,-6),
	Vector2(0,-6),Vector2(10,-6),Vector2(14,-6),Vector2(19.28,-5.51)
]
const NORTH := [
	Vector2(-10,-6),Vector2(-19,-6),Vector2(-19,-26./3.),Vector2(-19,-14),
	Vector2(-19,-17),Vector2(12,-17),Vector2(12,-14),Vector2(12,-26./3.),
	Vector2(12,-6),Vector2(-10,-6)
]
const PLATFORM := Vector2(0.,-21.24)
const EXPRESS := [
	Vector2(-23,12),Vector2(-14,12),Vector2(-14,1.45),Vector2(-10,1.45),
	Vector2(-10,-6),Vector2(-19,-6),Vector2(-19,-17),Vector2(0,-17),PLATFORM
]

# Beyond the lamp posts the landing extends to both sides of the stair.
# Keep the footprint and tread heights in sync with Station.Guest.atPlatform.
const LANDING_Z := -21.56
const BRIDGE_EDGE := -17.60
const BOARD_LIMIT := -16.00
static func can_board(p:Vector3) -> bool:
	if p.z>BOARD_LIMIT or p.z< -21.77 or absf(p.x)>4.70:return false
	if p.z> -21.50 and p.z<BRIDGE_EDGE and absf(p.x)>.76:return false
	return p.y>8. and absf(p.y-_height(xz(p)))<.01

const SOUTH := [
	Vector2(-23,12),Vector2(-20,14),Vector2(6.82,14),Vector2(20,14),Vector2(20,7),
	Vector2(20,3),Vector2(20,1.53),Vector2(14,1.53),Vector2(14,0),Vector2(14,-4),
	Vector2(14,-6),Vector2(-10,-6),Vector2(-10,-4),Vector2(-10,0),Vector2(-10,1.45),
	Vector2(-14,1.45),Vector2(-14,3),Vector2(-14,7),Vector2(-14,12),Vector2(-23,12)
]
static func xz(v: Vector3) -> Vector2:
	return Vector2(v.x,v.z)

static func _inside(p:Vector2,r:Array) -> bool:
	return p.x>=r[0] and p.x<=r[1] and p.y>=r[2] and p.y<=r[3]

static func stair_at(p:Vector2) -> Array:
	for stair in STAIRS:
		var run:float=stair[1]-p.y
		if run>=-.57 and run<=stair[3]*TREAD+.72 and absf(p.x-stair[0])<=stair[4]*.5+.46:
			return stair
	return []

static func step_number(run:float,count:int) -> int:
	return clampi(ceili((run+NOSING)/TREAD),0,count)

static func _height(p: Vector2, smooth_treads := false) -> float:
	if _inside(p,STREETS[0]):return 9.6+SOLE
	var stair:=stair_at(p)
	if not stair.is_empty():
		if absf(p.x-stair[0])>stair[4]*.5-POST_CLEARANCE:return VOID
		var run:float=stair[1]-p.y
		var t:=clampf(run/TREAD,0.,stair[3]) if smooth_treads else float(step_number(run,stair[3]))
		return stair[2]+t*STEP+SOLE
	for street in STREETS:
		if _inside(p,street):
			return street[4]+SOLE
	return VOID

# x blends into the stair-facing pose. y and z are offsets along world Z
# for the contact ellipse and the shoes, respectively.
static func stair_pose(p:Vector2) -> Vector3:
	var stair:=stair_at(p)
	if stair.is_empty() or absf(p.x-stair[0])>stair[4]*.5 or _inside(p,STREETS[0]):return Vector3.ZERO
	var run:float=stair[1]-p.y
	var depth:float=stair[3]*TREAD
	var alignment:=smoothstep(-.56,-.14,run)*(1.-smoothstep(depth+.04,depth+.67,run))
	var n:=step_number(run,stair[3])
	var center:=run
	if n>0:center=maxf(center,(n-1)*TREAD+.12)
	if n<stair[3]:center=minf(center,n*TREAD-.16)
	# The collision height changes at the projecting riser. Plant on the
	# flat cap behind its bevel, then blend back to the player's path.
	var inset:=0.
	if n>0:
		var progress:=run+NOSING-(n-1)*TREAD
		inset=(NOSING+.004)*(1.-smoothstep(0.,TREAD,progress))
	return Vector3(alignment,run-center,-inset)

static func lift_to_next(p:Vector2) -> float:
	var stair:=stair_at(p)
	if stair.is_empty():return 0.
	var run:float=stair[1]-p.y
	var n:=step_number(run,stair[3])
	if n>=stair[3]:return 0.
	return .038*(1.-smoothstep(0.,.105,n*TREAD-NOSING-run))

static func floor_at(p:Vector2, residents:=true) -> float:
	var h:=_height(p)
	if h==VOID: return VOID
	for b in BOXES:
		if _inside(p,b): return VOID
	for post in POSTS:
		if Vector2(post[0],post[1]).distance_squared_to(p)<post[2]*post[2]: return VOID
	if residents:
		for row in RESIDENTS.CROWD:
			if xz(row[1]).distance_squared_to(p)<.46: return VOID
	return h

static func support(p:Vector2) -> Vector3:
	return Vector3(p.x,floor_at(p),p.y)

static func slide(origin:Vector3,step:Vector2) -> Vector3:
	# Substeps also protect narrow posts from tunnelling at low frame rates.
	var n := maxi(1,ceili(step.length()/MAX_SUBSTEP))
	var piece := step/float(n)
	var here:=origin
	for i in n:
		var wanted:=support(xz(here)+piece)
		if absf(wanted.y-here.y)<=RISE:
			here=wanted
			continue
		for axis in [Vector2(piece.x,0.), Vector2(0.,piece.y)]:
			if axis.is_zero_approx(): continue
			var next:=support(xz(here)+axis)
			if absf(next.y-here.y)<=RISE: here=next
	return here

static func sightline(from:Vector3,to:Vector3) -> bool:
	if absf(from.y-to.y)>.18 or xz(from).distance_to(xz(to))>TALK_RANGE: return false
	for i in range(9):
		var height:=floor_at(xz(from).lerp(xz(to),i/8.),false)
		if absf(height-from.y)>.18: return false
	return true
