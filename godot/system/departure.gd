## Opening shot after the trainer is confirmed. Camera, hinges and footfall
## are sampled on one clock, so the scene also works at low frame rates.
extends RefCounted
const Bakery=preload("res://map/bakery.gd")
const Rig=preload("res://system/camera_rig.gd")
const Nav=preload("res://map/walkways.gd")
const OPEN:=2.43
const CLOSE:=5.66
const END:=7.44
var shop:=Bakery.new()
var playing:=false
var elapsed:=0.
var game:Node

func setup(owner:Node):
	game=owner
	game.stage.add_child(shop)
	shop.build(game.stage.town)
	shop.swing(0.,game.lights.lit)

func begin():
	playing=true
	elapsed=0.
	game.camera.gallery="departure"
	game.foot=path(0.)
	game.player.visible=false
	game.sound.previous_foot=game.foot
	advance(0.)

static func path(t:float) -> Vector3:
	var across:=smoothstep(3.32,4.16,t)
	var x:=lerpf(Bakery.ORIGIN.x-1.49,Bakery.ORIGIN.x,across)
	# Constant walking speed between short acceleration and braking ramps.
	var gait:=t-4.08
	# Ease off on the two nosings, then resume normal pace on the square.
	gait-=.159*smoothstep(.84,1.49,gait)
	var u:=clampf(gait/2.86,0.,1.)
	var travel:=u-.065
	if u<.13:travel=u*u/.26
	elif u>.87:travel=.87-(1.-u)*(1.-u)/.26
	var z:=lerpf(5.34,Nav.SPAWN.z,travel/.87)
	x=lerpf(x,Nav.SPAWN.x,smoothstep(8.5,11.86,z))
	var y:=lerpf(Bakery.SILL,.128,smoothstep(7.59,7.68,z))
	y=lerpf(y,Nav.SOLE,smoothstep(7.847,7.953,z))
	return Vector3(x,y,z)

func _frame(t:float):
	var cam:Rig=game.camera
	var town:Array=Rig.SHOTS["town"]
	var window:=Vector3(Bakery.ORIGIN.x,1.28,7.02)
	var push:=smoothstep(.12,3.21,t)
	var settle:=smoothstep(4.38,END-.10,t)
	var start:Vector3=town[1]-town[2]
	var aim:Vector3=town[2].lerp(window,smoothstep(.08,2.1,t))
	aim.y+=1.41*smoothstep(.28,1.82,t)*(1.-smoothstep(2.02,2.91,t))
	var tilt:=lerpf(atan2(start.y,Vector2(start.x,start.z).length()),.101,smoothstep(1.44,3.25,t))
	var yaw:=lerpf(atan2(start.x,start.z),0.,push)-.098*pow(sin(PI*push),2.)
	var dist:=exp(lerpf(log(start.length()),log(4.58),push))
	var span:=exp(lerpf(log(town[3]),log(4.93),push))
	var gaze:=Vector3(sin(yaw)*cos(tilt),sin(tilt),cos(yaw)*cos(tilt))
	# Keep the feet in frame while the camera clears the two shallow steps.
	var foot:Vector3=game.foot
	aim=aim.lerp(foot+Vector3.UP*1.03,smoothstep(4.53,5.37,t))
	aim=aim.lerp(foot+Rig.FOLLOW_AIM,settle)
	gaze=gaze.slerp(cam.back_at(Nav.SPAWN),settle)
	span=lerpf(span,20.24,settle)
	dist=lerpf(dist,Rig.FOLLOW_RANGE,settle)
	var focal:=aim.lerp(foot+Vector3.UP*.84,smoothstep(3.24,4.25,t))
	cam.frame(aim+gaze*dist,aim,span,focal)

func advance(dt:float):
	var last:=elapsed
	elapsed=minf(END,elapsed+dt)
	if elapsed>=END:
		finish()
		return
	if last<OPEN and elapsed>=OPEN:game.sound.one("dp_door_open",.32)
	if last<CLOSE+.34 and elapsed>=CLOSE+.34:game.sound.one("dp_door_close",.29)
	var swing:=smoothstep(OPEN,OPEN+.68,elapsed)*(1.-smoothstep(CLOSE,CLOSE+.67,elapsed))
	shop.swing(swing,game.lights.lit)
	var p:=path(elapsed)
	var step:=Nav.xz(p-game.foot)
	game.foot=p
	game.player.visible=elapsed>=3.28
	game.player.walk(step.length(),step.normalized() if step.length()>.0001 else Vector2.DOWN)
	game.hud.modulate.a=1.-smoothstep(0.,.31,elapsed)
	game.hud.queue_redraw()
	_frame(elapsed)
	game.seconds+=dt
	game.clock.advance(dt)
	game.stage.draw_frame(p,game.seconds)
	# Counteract the nearby shop and brazier lights in the close-up.
	var close:=smoothstep(1.24,2.72,elapsed)*(1.-smoothstep(5.6,7.29,elapsed))
	var lights=game.lights
	lights.carried.light_energy*=1.-close*.73
	for lamp in lights.lamps:
		if lamp.position.distance_to(Bakery.ORIGIN)<6.:
			lamp.light_energy*=1.-close*.69
	lights.environment.tonemap_exposure*=1.-close*.24
	game.sound.tick(dt)

func finish():
	if not playing:return
	playing=false
	game.foot=Nav.SPAWN
	game.player.visible=true
	game.player.walk(0.,Vector2.DOWN)
	game.hud.modulate=Color.WHITE
	game.hud.started=game.seconds
	game.sound.previous_foot=Nav.SPAWN
	game.sound.distance=0.
	game.camera.follow(Nav.SPAWN,0.,true)
	shop.swing(0.,game.lights.lit)
	game.clock.last_tick_usec=Time.get_ticks_usec()
	game.saves.save()
	game.update_scene()
