## The stand, the audience and the court are rendered by the same viewport
## as the town. Only the camera has a new environment, fixed at noon.
extends Node3D

const Rig=preload("res://system/camera_rig.gd")
const Day=preload("res://system/day_cycle.gd")
const Pennant=preload("res://arena/pennant.gdshader")
const Board=preload("res://arena/display.gdshader")
const Fans=preload("res://arena/supporter.gdshader")
const REVEAL:=3.0
const FLY_IN:=4.0
# Fixed low sideline shot. The Java renderer owns both sprite anchors.
const BATTLE_EYE:=Vector3(-19.7,4.5,12.75)
const BATTLE_AIM:=Vector3(-2.3,.9,0.)
const BATTLE_SPAN:=27.85
var camera:=Rig.new()
var displays:Array[ShaderMaterial]=[]
var borders:Array[GeometryInstance3D]=[]
var elapsed:=0.
var lens:=CameraAttributesPractical.new()
var ground:=Environment.new()

func build(original:Environment) -> void:
	var court:Node3D=load("res://arena/court.scn").instantiate()
	add_child(court)
	for piece in court.get_children():
		if "花台" in piece.name or "切石" in piece.name:borders.append(piece)
		var material:ShaderMaterial=piece.material_override
		if material.shader in [Board,Fans,Pennant] and not displays.has(material):displays.append(material)
	add_child(camera)
	camera.far=420.
	camera.current=true
	camera.attributes=lens
	var day:=Day.new()
	day.seek(12.)
	var sky:=day.sample()
	ground=original.duplicate()
	camera.environment=ground
	ground.tonemap_mode=Environment.TONE_MAPPER_ACES
	ground.tonemap_exposure=sky.exposure
	ground.ambient_light_color=sky.ambient
	ground.ambient_light_energy=sky.fill*.51
	ground.background_color=sky.fog
	ground.fog_light_color=sky.fog
	ground.fog_light_energy=.56
	ground.fog_density=sky.density*.79
	ground.fog_enabled=true
	ground.volumetric_fog_enabled=false
	ground.adjustment_enabled=true
	ground.glow_enabled=true
	ground.glow_intensity=.427
	ground.ssao_intensity=3.7
	var sun:=DirectionalLight3D.new()
	add_child(sun)
	sun.light_color=sky.key
	sun.light_energy=sky.energy*.423
	sun.shadow_enabled=true
	sun.shadow_bias=.027
	sun.shadow_normal_bias=.9
	sun.shadow_blur=1.6
	sun.directional_shadow_max_distance=140.
	sun.directional_shadow_blend_splits=true
	sun.look_at_from_position(sky.direction*50.,Vector3.ZERO,Vector3.UP)
	lens.dof_blur_far_enabled=true
	lens.dof_blur_near_enabled=true
	lens.dof_blur_far_transition=19.
	lens.dof_blur_near_transition=12.
	lens.dof_blur_amount=.13
	advance(0.)

func advance(dt:float) -> void:
	elapsed+=dt
	for mat in displays:mat.set_shader_parameter("program_sec",fposmod(elapsed,12.))
	if elapsed-dt>FLY_IN:return
	var t:=smoothstep(.48,REVEAL,elapsed)
	# Keep the arc above the corner flags before settling behind the player.
	var eye:=Vector3(0.,5.,18.).lerp(BATTLE_EYE,t)
	eye.y+=2.7*sin(t*PI)
	var target:=Vector3(0.,7.92,-1.3).lerp(BATTLE_AIM,t)
	# Hold the unobstructed venue shot, then tilt the background alone.
	# The far fighter's fixed baseline must land on paving, not the fence.
	target.y-=1.27*smoothstep(REVEAL+.2,FLY_IN,elapsed)
	camera.frame(eye,target,lerpf(47.5,BATTLE_SPAN,t),Vector3.ZERO)
	ground.fog_depth_begin=camera.focus+lerpf(6.,6.2,t)
	ground.fog_depth_end=camera.focus+lerpf(64.,51.,t)
	lens.dof_blur_near_distance=maxf(1.,camera.focus-lerpf(6.,9.,t))
	lens.dof_blur_far_distance=camera.focus+lerpf(14.,8.,t)
	lens.dof_blur_amount=lerpf(.13,.10,t)

# The same octagonal floor as the StarArc II walk-through. Keep the shoes
# 32 cm inside every retaining wall and outside the receptionist's space.
const Resident=preload("res://actors/resident.gd")
const HOST:="elesa"
const RADIUS:=.32
const REACH:=2.06
var people:=Node3D.new()
var hero:=Resident.new()
var clerk:=Resident.new()

# Roaming shots: eye offset (east, up, south), then sight height above
# the floor. Mirror the east side so north stays up throughout the walk.
const DESK:=Vector4(0.,2.84,4.6,1.33)
const PASS:=Vector4(0.,4.48,4.95,1.56)
const GATE:=Vector4(0.,2.48,4.75,1.42)
const WING:=Vector4(4.4,3.28,4.85,1.85)
const NORTH_CORNER:=Vector4(3.05,2.85,4.8,1.66)
const RING:=Vector4(0.,1.05,4.8,2.33)
const RING_SIDE:=Vector4(3.55,1.25,4.28,2.5)
const SOUTH:=Vector4(0.,6.4,6.35,2.5)
const SOUTH_CORNER:=Vector4(1.85,4.12,3.5,1.76)
const SIDELINE:=Vector4(2.34,3.78,3.2,1.78)
# Keep the orbit independent from player translation. Angles are radians.
const TURN_RATE:=deg_to_rad(22.)
const PAN_RATE:=deg_to_rad(16.)
const ZOOM_RATE:=.62
var orbit:=Vector2.ZERO # yaw, downward pitch
var framing:=Vector3.ZERO # distance, aim height, width / distance
var anchor:=Vector3.ZERO

func populate(key:String,seat:int) -> void:
	add_child(people)
	people.add_child(hero)
	people.add_child(clerk)
	anchor=Vector3((-1 if seat%2==0 else 1)*(.95 if seat<2 else 2.85),.05,3.5)
	hero.build(key,anchor,true)
	hero.paint.set_shader_parameter("hero",0.)
	hero.walk(0.,Vector2.UP)
	clerk.build(HOST,Vector3(0,.05,0))
	people.hide()

static func solve(p:Vector2) -> Vector2:
	p=p.clamp(Vector2(-18.+RADIUS,-11.+RADIUS),Vector2(18.-RADIUS,11.-RADIUS))
	var extra:=absf(p.x)+absf(p.y)-26.+RADIUS*sqrt(2.)
	if extra>0.:p-=p.sign()*extra*.5
	if p.length()<.8:p=p.normalized()*.8 if p.length()>.001 else Vector2(0,.8)
	return p

func near_clerk() -> bool:
	return hero.position.distance_to(clerk.position)<=REACH

func stroll(input:Vector2,dt:float,fast:bool) -> void:
	var before:=hero.position
	var dir:=input.normalized()
	# Use the yaw currently on screen, including during a turn. Keep sprite
	# frames in screen space. Only the floor displacement needs rotation.
	var motion:=dir.rotated(-camera.rotation.y)
	var point:=solve(Vector2(before.x,before.z)+motion*dt*(6.4 if fast else 3.7))
	hero.position=Vector3(point.x,.05,point.y)
	hero.walk(before.distance_to(hero.position),dir)
	anchor=hero.position if dt<=0. else anchor.lerp(hero.position,1.-exp(-dt*10.))
	_frame_floor(anchor,dt)
	hero.face_camera(camera,0.,0.)
	clerk.face_visitor(point.rotated(camera.rotation.y).normalized() if near_clerk() else Vector2.DOWN)
	clerk.face_camera(camera,0.,0.)

func _frame_floor(p:Vector3,dt:float) -> void:
	var wing:=smoothstep(1.5,14.,absf(p.x))
	var north:=smoothstep(1.,10.5,-p.z)
	var south:=smoothstep(5.95,10.45,p.z)
	var rail:=smoothstep(13.7,17.65,absf(p.x))
	# From the south half, drop to court level and look up to include the
	# suspended LED display. Rise again before the rail, lamps and flags.
	var ring:=smoothstep(1.65,5.65,p.z)
	var centre:=DESK.lerp(PASS,smoothstep(-1.3,2.,-p.z)).lerp(GATE,north)
	var side:=WING.lerp(NORTH_CORNER,north)
	var shot:=centre.lerp(side,wing).lerp(RING.lerp(RING_SIDE,wing),ring)
	shot=shot.lerp(SOUTH.lerp(SOUTH_CORNER,wing),south).lerp(SIDELINE,rail)
	var wide:=ring*(1.-south)*(1.-rail)
	# Blend the view around the moving player. A single easing factor
	# keeps the lens, boom length and aim height in step with the turn.
	var offset:=Vector3(signf(p.x)*shot.x,shot.y-shot.w,shot.z)
	var target:=Vector2(atan2(offset.x,offset.z),asin(offset.y/offset.length()))
	var span:=lerpf(1.92,2.72,wide)
	var weight:=1.
	if dt>0.:
		var seconds:=maxf(orbit.distance_to(target)/TURN_RATE,absf(target.x-orbit.x)/PAN_RATE)
		seconds=maxf(seconds,absf(span-framing.z)/ZOOM_RATE)
		weight=minf(1.-exp(-dt*4.),dt/maxf(dt,seconds))
	orbit=orbit.lerp(target,weight)
	framing=framing.lerp(Vector3(offset.length(),shot.w,span),weight)
	var view:=Basis.from_euler(Vector3(-orbit.y,orbit.x,0.))
	# Follow depth promptly, but let a strafe lead the camera. Preserve the
	# lateral framing out on the wings instead of pulling against A or D.
	var back:=Vector3(view.z.x,0.,view.z.z).normalized()
	var axis:=p-view.x*clampf(p.x,-1.05,1.05)
	axis+=back*(hero.position-p).dot(back)*.72
	var aim:=axis+Vector3.UP*framing.y
	camera.frame(aim+view.z*framing.x,aim,framing.x*framing.z,hero.position+Vector3.UP*.84)
	# Keep the slow pan even if a sprint puts a lamp in front of the lens.
	_sightline(camera.to_local(hero.position+Vector3.UP*.8))
	# Keep pixel columns vertical even when looking up at the ring.
	camera.sprite_pitch=maxf(Rig.SPRITE_PITCH,camera.rotation.x)
	# First tier starts at 22 m from centre at the ends and 30 m
	# along the sides. Keep the crowd sharp across the width of the court.
	lens.dof_blur_far_distance=camera.focus+36.
	lens.dof_blur_near_distance=maxf(1.,camera.focus-2.5)
	lens.dof_blur_amount=.032
	ground.fog_depth_begin=camera.focus+27.
	ground.fog_depth_end=camera.focus+76.

func _sightline(centre:Vector3) -> void:
	for piece in borders:piece.set_instance_shader_parameter(&"trainer_view",centre)

func set_combat(playing:bool) -> void:
	people.visible=not playing
	if playing:
		_sightline(Vector3.ZERO)
		camera.frame(BATTLE_EYE,BATTLE_AIM-Vector3.UP*1.27,BATTLE_SPAN,Vector3.ZERO)
		lens.dof_blur_amount=.10
		lens.dof_blur_far_distance=camera.focus+8.
		lens.dof_blur_near_distance=camera.focus-9.
		ground.fog_depth_begin=camera.focus+6.2
		ground.fog_depth_end=camera.focus+51.
	else:stroll(Vector2.ZERO,0.,false)
