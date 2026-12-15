@tool
## Motion along +X, in metres and seconds. The door is 3.8 m ahead of the
## model origin. Both services use the same traction and braking limits.
extends RefCounted

const STOP_X := -3.8
const ARRIVAL := 10.
const DEPARTURE := 18.
const PERIOD := 28.
const REGULAR_INTERVAL := PERIOD-DEPARTURE+ARRIVAL
const EXPRESS_START := 5.84
const NEXT_SERVICE := 20.
const EXPRESS_INTERVAL := NEXT_SERVICE-EXPRESS_START
const ACCEL := 1.35
const RAMP := 1.
const RUN_UP := 10.
const SPEED := ACCEL*(RUN_UP-RAMP)

# Integrate a trapezoidal acceleration profile. Ramp up over one second,
# hold, then ease off to cruise. Reading it from far to near gives braking
# with a gentle release just before the doors meet the platform.
static func distance(seconds:float) -> float:
	var t:=maxf(0.,seconds)
	if t<RAMP:return ACCEL*t*t*t/(6.*RAMP)
	if t<RUN_UP-RAMP:return ACCEL*(.5*t*(t-RAMP)+RAMP*RAMP/6.)
	var remaining:=maxf(0.,RUN_UP-t)
	return SPEED*(t-.5*RUN_UP)+ACCEL*remaining*remaining*remaining/(6.*RAMP)

class Train:
	var body:MeshInstance3D
	var left:MeshInstance3D
	var right:MeshInstance3D

	func _init(car:MeshInstance3D,a:MeshInstance3D,b:MeshInstance3D):
		body=car
		left=a
		right=b

	func place(x:float,opening:=0.) -> void:
		# Recycle only beyond the ends of the viaduct, with the whole
		# consist clear of the town and overview cameras.
		var on_track:=absf(x-STOP_X)<96.
		body.visible=on_track
		left.visible=on_track
		right.visible=on_track
		body.position.x=x
		left.position.x=x-.806*opening
		right.position.x=x+.806*opening

var current:Train
var other:Train
var schedule:=0.
var interval:=REGULAR_INTERVAL
var charter:=false
var charter_time:=0.

func _init(town:Node3D,parent:Node3D):
	current=Train.new(town.get_node("Train"),town.get_node("LeftDoor"),town.get_node("RightDoor"))
	# At realistic speeds the tail and the next head can both be in view.
	# Reuse the meshes, materials and the shadow casters on a second set.
	other=Train.new(current.body.duplicate(0),current.left.duplicate(0),current.right.duplicate(0))
	for part in [other.body,other.left,other.right]:parent.add_child(part)

func docked() -> bool:
	# A stationary phase is required even if the first millimetres of travel
	# round to STOP_X at mesh precision.
	return schedule>=ARRIVAL and schedule<=DEPARTURE

func time_to_stop() -> float:
	if schedule>DEPARTURE:return interval-(schedule-DEPARTURE)
	return maxf(0.,ARRIVAL-schedule)

func _move(dt:float,waiting:bool) -> void:
	# A passenger may extend a stop, never change the speed of a moving train.
	if waiting:dt=minf(dt,time_to_stop())
	if schedule<=DEPARTURE and schedule+dt>DEPARTURE:
		interval=EXPRESS_INTERVAL if charter else REGULAR_INTERVAL
	schedule+=dt
	# Halfway between stops, the approaching set takes the next boarding
	# slot. Both physical trains keep moving in their original direction.
	while schedule>=DEPARTURE+interval*.5:
		var previous:=current
		current=other
		other=previous
		schedule-=DEPARTURE-ARRIVAL+interval
		if schedule>DEPARTURE:interval=REGULAR_INTERVAL

func _draw(opening:=0.) -> void:
	var until_stop:=ARRIVAL-schedule
	var since_stop:=schedule-DEPARTURE
	if since_stop>0. or (charter and charter_time<=EXPRESS_START):
		current.place(STOP_X+distance(since_stop),opening if docked() else 0.)
		other.place(STOP_X-distance(interval-since_stop))
	else:
		current.place(STOP_X-distance(until_stop),opening if docked() else 0.)
		other.place(STOP_X+distance(interval-until_stop))

func service(dt:float,waiting:bool) -> void:
	if charter:return
	_move(dt,waiting)
	_draw()

func express(t:float,opening:float) -> float:
	# Only a stopped train can accept a new dispatch. An observer joining
	# mid-run must never pull a departing train back to the platform.
	if not charter:
		if not docked() or t>EXPRESS_START:return 0.
		charter=true
		schedule=DEPARTURE-EXPRESS_START
		interval=EXPRESS_INTERVAL
		charter_time=0.
	var next_time:=clampf(t,charter_time,NEXT_SERVICE)
	_move(next_time-charter_time,false)
	charter_time=next_time
	if charter_time==NEXT_SERVICE:schedule=ARRIVAL
	_draw(opening)
	return distance(charter_time-EXPRESS_START)

func preview(t:float) -> void:
	interval=REGULAR_INTERVAL
	schedule=fposmod(t,PERIOD)
	_draw()
