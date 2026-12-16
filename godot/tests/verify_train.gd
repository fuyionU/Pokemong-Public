## Sample each physical body, not the boarding slot (which changes trains).
extends SceneTree
const Motion=preload("res://map/train_motion.gd")
const Online=preload("res://system/online.gd")
var rail:Motion
var checks:=0
var failures:=0

func _initialize():run.call_deferred()

func check(ok:bool,label:String):
	checks+=1
	if not ok:
		push_error(label)
		failures+=1

func check_service(fps:int,express:bool):
	var dt:=1./fps
	var duration:=Motion.NEXT_SERVICE if express else Motion.REGULAR_INTERVAL
	var label:="express" if express else "regular"
	label+=" at %d fps"%fps
	rail.charter=false
	rail.preview(Motion.DEPARTURE)
	var leaving:=rail.current
	var arriving:=rail.other
	var length:=leaving.body.get_aabb().size.x
	var prev_out:=leaving.body.position.x
	var prev_in:=-INF
	var last_speed:=0.
	var last_brake:=Motion.SPEED
	var forward:=true
	var smooth:=true
	var clear:=true
	var shut:=true
	var early:=false
	if express:rail.express(0.,0.)
	for i in range(1,roundi(duration*fps)+1):
		var t:=i*dt
		if express:rail.express(t,Online.opening(t))
		else:rail.service(dt,i>1 and (i%7!=0 or t>duration-1.))
		var x:=leaving.body.position.x
		var y:=arriving.body.position.x
		var speed:=(x-prev_out)/dt
		forward=forward and x>=prev_out and y>=prev_in
		clear=clear and x-y>length
		# Allow for the precision of the 3D transforms at the far end.
		smooth=smooth and speed>=last_speed-.003 and speed<=Motion.SPEED+.003 and speed-last_speed<=dt*Motion.ACCEL+.003
		if prev_in!=-INF:
			var braking:=(y-prev_in)/dt
			smooth=smooth and braking<=last_brake+.003 and last_brake-braking<=dt*Motion.ACCEL+.003
			last_brake=braking
		if not express or t>Motion.EXPRESS_START:
			shut=shut and leaving.left.position.x==x and leaving.right.position.x==x
			early=early or (t<duration-.0001 and rail.docked())
		prev_out=x
		prev_in=y
		last_speed=speed
	check(forward,label+" forward on both sides of handoff")
	check(smooth,label+" continuous acceleration and braking, including passenger changes")
	check(clear,label+" full train length clear")
	check(shut and not early,label+" doors closed, no boarding while moving")
	if not express:rail.service(dt,true)
	check(rail.docked() and rail.current==arriving and is_equal_approx(arriving.body.position.x,Motion.STOP_X),label+" next train stops at door mark")
	rail.charter=false
	rail.service(45.,true)
	check(rail.docked() and rail.current==arriving,label+" hold for passenger")

func run():
	var game=load("res://starbrook.tscn").instantiate()
	game.capturing=true
	root.add_child(game)
	rail=game.stage.props.rail
	check(Motion.distance(10.)>55. and Motion.distance(.001)<.000001,"early braking and gentle stop")
	for fps in [15,30,60,120]:
		check_service(fps,false)
		check_service(fps,true)
	rail.preview(9.999)
	check(not rail.docked(),"no boarding on the final fraction of a millimetre")
	rail.service(.12,true)
	check(rail.docked(),"frame crossing arrival stops exactly")
	rail.preview(18.001)
	rail.express(.8,1.)
	check(not rail.docked() and not rail.charter,"late request cannot recall or open departing train")
	rail.service(.12,true)
	check(rail.current.body.position.x>Motion.STOP_X,"late passenger cannot stop departure")
	rail.preview(12.)
	rail.express(0.,0.)
	rail.express(9.,0.)
	var x:=rail.current.body.position.x
	rail.express(8.6,0.)
	check(rail.current.body.position.x==x,"delayed packet cannot reverse motion")
	rail.charter=false
	rail.service(.1,true)
	check(rail.current.body.position.x>x,"disconnect resumes from current position")
	var net:=Online.new()
	net._sync_train(1,8.)
	net._sync_train(1,7.5)
	check(net.train_time>=8.,"monotonic trip clock")
	net._sync_train(2,.1)
	check(net.train_time<1.,"new train has its own clock")
	net.me=0
	net.delay=0.
	net.riders={0:{"zone":1,"group":2,"rank":0,"point":Vector3(0,9.646,-21.56)}}
	net._plan()
	check(net._on_path(0),"prepared passenger follows this queue")
	net.riders[0]={"zone":0,"group":0}
	check(not net._on_path(0),"new arrival cannot inherit a passenger path")
	game.free()
	print("TRAIN ",checks," checks, ",failures," failures")
	quit(1 if failures else 0)
