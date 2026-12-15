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
var elapsed:=0.
var lens:=CameraAttributesPractical.new()
var ground:=Environment.new()

func build(original:Environment) -> void:
	var court:Node3D=load("res://arena/court.scn").instantiate()
	add_child(court)
	for piece in court.get_children():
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
	var point:=solve(Vector2(before.x,before.z)+dir*dt*(6.4 if fast else 3.7))
	hero.position=Vector3(point.x,.05,point.y)
	hero.walk(before.distance_to(hero.position),dir)
	anchor=anchor.lerp(hero.position,1.-exp(-dt*8.))
	var aim:=anchor+Vector3(0.,1.4,-.61)
	var pitch:=deg_to_rad(28.5+smoothstep(4.5,10.5,anchor.z)*10.)
	camera.frame(aim+Vector3(0.,sin(pitch),cos(pitch))*18.7,aim,20.24,hero.position+Vector3.UP*.84)
	lens.dof_blur_far_distance=camera.focus+9.
	lens.dof_blur_near_distance=camera.focus-7.
	ground.fog_depth_begin=camera.focus+6.
	ground.fog_depth_end=camera.focus+60.
	hero.face_camera(camera,0.,0.)
	clerk.face_visitor(point.normalized() if near_clerk() else Vector2.DOWN)
	clerk.face_camera(camera,0.,0.)

func set_combat(playing:bool) -> void:
	people.visible=not playing
	if playing:
		camera.frame(BATTLE_EYE,BATTLE_AIM-Vector3.UP*1.27,BATTLE_SPAN,Vector3.ZERO)
		lens.dof_blur_far_distance=camera.focus+8.
		lens.dof_blur_near_distance=camera.focus-9.
		ground.fog_depth_begin=camera.focus+6.2
		ground.fog_depth_end=camera.focus+51.
	else:stroll(Vector2.ZERO,0.,false)
