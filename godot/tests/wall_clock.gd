## Integration probe. Defaults to a whole 720 s day at 1×, even with low FPS.
extends SceneTree
const Clock = preload("res://system/day_cycle.gd")
var c := Clock.new()
var start:int
var phase:=-1
var passed:=[]
func _initialize():
	start=Time.get_ticks_usec()
	c.seek(0.)
	c.realtime(start)
	print("REALTIME START ",Time.get_datetime_string_from_system()," tick ",start)
func _process(_dt):
	var now:=Time.get_ticks_usec()
	c.realtime(now)
	if phase!=c.phase:
		phase=c.phase
		passed.append(phase)
		print("%.4f seconds  %s  %s" % [(now-start)*.000001,c.label(),Clock.NAMES[phase]])
	if c.days>0:
		var elapsed:float=(now-start)*.000001
		var drift:float=absf(elapsed-c.elapsed-Clock.DAY_SECONDS)
		var ok:bool=drift<.0001 and c.days==1 and passed==[4,0,1,2,3,4]
		print("REALTIME END ",Time.get_datetime_string_from_system()," elapsed=",elapsed," wrap overshoot=",c.elapsed," drift=",drift," PASS=",ok)
		quit(0 if ok else 1)
	return false
