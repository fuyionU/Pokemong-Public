@tool
## Strips of light through gaps in the canopy, anchored at street level.
extends MultiMeshInstance3D

# Stagger the openings across terraces. Leave the shop windows, station
# doors and the middle of each stair flight out of the foreground bands.
const OPENINGS := [
	Vector3(-29.6,0,14.1), Vector3(-17.4,0,13.6), Vector3(-4.3,0,13.7),
	Vector3(6.2,0,15.), Vector3(19.,0,14.6),
	Vector3(-11.4,0,7.9), Vector3(1.5,0,8.3), Vector3(12.8,0,8.4),
	Vector3(-18,2.4,2.1), Vector3(-7.9,2.4,1.7), Vector3(8.2,2.4,2.8), Vector3(21.7,2.4,.8),
	Vector3(-25.2,4.8,-5.), Vector3(-14.7,4.8,-5.4), Vector3(1.6,4.8,-5.2), Vector3(14.6,4.8,-5.9),
	Vector3(-19.6,6,-10.9), Vector3(-2.6,4.8,-10.4), Vector3(9.6,4.8,-11.),
	Vector3(-12.1,8,-17.3), Vector3(-.8,8,-16.4), Vector3(14.4,8,-17.4),
	Vector3(-5.2,9.6,-21.), Vector3(6.1,9.6,-21.8),
]
# XZ offset from the opening, radius and relative intensity.
const RAYS := [
	Vector4(0.,0.,1.48,1.),
	Vector4(1.24,.32,.53,.46),
]
var mist := ShaderMaterial.new()

func build() -> void:
	name="SkylightShafts"
	cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	mist.shader=preload("res://materials/shafts.gdshader")
	var bounds:=BoxMesh.new()
	bounds.material=mist
	multimesh=MultiMesh.new()
	multimesh.transform_format=MultiMesh.TRANSFORM_3D
	multimesh.use_custom_data=true
	multimesh.mesh=bounds
	multimesh.instance_count=OPENINGS.size()*RAYS.size()
	# Include the full sweep of the inclined volumes in the culling box.
	multimesh.custom_aabb=AABB(Vector3(-56,-2,-36),Vector3(112,28,68))
	var rng:=RandomNumberGenerator.new()
	rng.seed=2517
	for i in OPENINGS.size():
		var width:=rng.randf_range(.78,1.28)
		var energy:=rng.randf_range(.63,1.)
		var phase:=rng.randf_range(0.,TAU)
		var side:=1. if i%2 else -1.
		for j in RAYS.size():
			var ray:Vector4=RAYS[j]
			var index:=i*RAYS.size()+j
			var root:Vector3=OPENINGS[i]+Vector3(ray.x*side*width,0.,ray.y)
			multimesh.set_instance_transform(index,Transform3D(Basis.IDENTITY,root))
			multimesh.set_instance_custom_data(index,Color(ray.z*width,ray.w*energy,phase))

func update(sky:Dictionary,enabled:bool,source:bool,t:float) -> void:
	visible=enabled
	if not visible:return
	# Compress the grazing angles and keep a slight lean at high noon.
	var direction:Vector3=sky.direction
	var slope:=Vector2(direction.x,direction.z*.65)/maxf(.72,direction.y)
	slope.x+=.29*(1.-smoothstep(.0,1.,absf(slope.x)))
	mist.set_shader_parameter("slope",slope)
	mist.set_shader_parameter("tint",sky.key.lerp(Color("77caff"),sky.moon*.8))
	mist.set_shader_parameter("seconds",t)
	mist.set_shader_parameter("gain",(.8 if source else 1.)*lerpf(.17,.124,sky.moon))
