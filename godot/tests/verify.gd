extends SceneTree
const Cycle = preload("res://system/day_cycle.gd")
const Nav = preload("res://map/walkways.gd")
const Actor = preload("res://actors/resident.gd")
var errors:=0
var checks:=0
func expect(ok:bool, what:String):
	checks+=1
	if not ok:
		push_error("FAIL "+what)
		errors+=1
func path(title:String,points:Array):
	var here:=Nav.support(points[0])
	var total:=0.
	var last:=Nav._height(points[0],true)
	for i in range(1,points.size()):
		var a:Vector2=points[i-1]
		var b:Vector2=points[i]
		var n:=ceili(a.distance_to(b)/.045)
		for j in range(1,n+1):
			var wanted:=a.lerp(b,j/float(n))
			var next:=Nav.slide(here,wanted-Nav.xz(here))
			if Nav.xz(next).distance_to(wanted)>.006 or next.y < -1 or absf(next.y-here.y)>.202:
				expect(false,title+" collision "+str(here)+" -> "+str(wanted)+" floor "+str(Nav.floor_at(wanted)))
				return
			var h:=Nav._height(wanted,true)
			total+=Vector2(Nav.xz(next).distance_to(Nav.xz(here)),last-h).length()
			last=h
			here=next
	expect(Nav.xz(here).distance_to(points.back())<.01,title+" finish")
	print("PASS ",title," ",snappedf(total,.01)," m, end ",here)
func _initialize():
	var c:=Cycle.new()
	c.seek(0)
	for i in range(720*60): c.advance(1./60.)
	expect(minf(absf(c.hour),absf(c.hour-24.))<.00001,"720 elapsed seconds")
	c.seek(23.99)
	var start:=c.sample()
	c.advance(.6)
	expect(c.hour<.02 and absf(c.sample().lit-start.lit)<.002,"midnight continuous")
	c.paused=true
	var pause_at:=c.hour
	c.advance(60.)
	expect(c.hour==pause_at,"pause")
	c.paused=false
	for i in range(5):
		c.seek(Cycle.PRESETS[i])
		expect(c.phase==i,"preset "+str(i))
	c.seek(0.)
	c.advance(180.)
	expect(c.label()=="06:00","3 minutes to sunrise")
	for pair in [["express",Nav.EXPRESS],["main",Nav.MAIN],["north",Nav.NORTH],["south",Nav.SOUTH]]:
		path(pair[0],pair[1])
		var rev:Array=pair[1].duplicate()
		rev.reverse()
		path(pair[0]+" reverse",rev)
	for r in Actor.CROWD:
		expect(Nav.floor_at(Nav.xz(r[1]),false)>-1,"NPC ground "+r[0])
		expect(Nav.floor_at(Nav.xz(r[1]))==Nav.VOID,"NPC blocking "+r[0])
	var clerk:Vector3=Actor.CROWD[-1][1]
	var end:=Nav.support(Nav.MAIN.back())
	expect(Nav.sightline(end,clerk),"registration")
	expect(not Nav.sightline(end-Vector3.UP*2.4,clerk),"reject different elevation")
	expect(not Nav.sightline(end-Vector3.RIGHT*2.4,clerk),"reject distant NPC")
	expect(not Nav.sightline(Vector3(-20.39,.038,10.23),Vector3(-20.39,.038,11.92)),"post occludes")
	expect(Nav.slide(Vector3(0,4.838,-6),Vector2(0,14)).z < -4.65,"bridge rail")
	expect(Nav.slide(Nav.SPAWN,Vector2(0,-14)).z>9.1,"building wall")
	# Upper east terrace: the station below projects through the paving.
	var corner:=Nav.slide(Nav.support(Vector2(14.,-15.8)),Vector2(4.,0.))
	expect(corner.x>14.7 and corner.x+.63<15.49,"clear station bay with carried lantern")
	expect(Nav.floor_at(Vector2(15.45,-15.8))==Nav.VOID,"station wall blocks route planning")
	var back:=Nav.slide(Nav.support(Vector2(17.,-18.)),Vector2(0.,3.))
	expect(back.z< -17.55 and back.z> -17.8,"station rear wall")
	path("behind station",[Vector2(12.,-16.),Vector2(12.,-18.),Vector2(18.,-18.)])
	expect(Nav.slide(Vector3(-14,.038,8.),Vector2(0,-10.)).y>2.4,"climb")
	print("CHECKS ",checks," FAILED ",errors)
	quit(1 if errors else 0)
