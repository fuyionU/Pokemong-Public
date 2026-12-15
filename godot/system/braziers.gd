@tool
## All fire motion is sampled from scene time, including the editor scrubber.
## Keep the converted Blender sockets, and replace their static preview cones.
extends RefCounted

const SIZE:=56
const SPARKS:=6
var flow:=ShaderMaterial.new()
var sparks:=ShaderMaterial.new()
var embers:=MultiMeshInstance3D.new()
var wobble:=FastNoiseLite.new()
var flames:Array[MeshInstance3D]=[]
var gains:=PackedFloat32Array()
var index:Dictionary={}

func build(parent:Node3D,bowls:Array[MeshInstance3D]) -> void:
	flames=bowls
	gains.resize(flames.size())
	wobble.seed=5703
	wobble.frequency=1.
	wobble.fractal_octaves=3
	var noise:=FastNoiseLite.new()
	noise.seed=80713
	noise.noise_type=FastNoiseLite.TYPE_SIMPLEX_SMOOTH
	noise.frequency=.112
	noise.fractal_octaves=2
	var slices:=noise.get_seamless_image_3d(SIZE,SIZE,SIZE,false,.24,true)
	var volume:=ImageTexture3D.new()
	var result:=volume.create(slices[0].get_format(),SIZE,SIZE,SIZE,false,slices)
	if result!=OK: push_error("Fire noise volume: "+error_string(result))
	flow.shader=preload("res://materials/brazier.gdshader")
	flow.set_shader_parameter("eddies",volume)
	var bounds:=BoxMesh.new()
	bounds.size=Vector3(1.,1.04,1.)
	var motes:=MultiMesh.new()
	motes.transform_format=MultiMesh.TRANSFORM_3D
	motes.use_custom_data=true
	var quad:=QuadMesh.new()
	quad.size=Vector2.ONE
	sparks.shader=preload("res://materials/cinders.gdshader")
	quad.material=sparks
	motes.mesh=quad
	motes.instance_count=flames.size()*SPARKS
	for i in flames.size():
		var socket:=flames[i]
		var k:float=socket.get_meta("brazier_scale")
		index[key_at(socket.position)]=i
		socket.mesh=bounds
		socket.custom_aabb=AABB(Vector3(-.50,-.02,-.50),bounds.size)
		socket.scale=Vector3.ONE*k
		socket.material_override=flow
		socket.set_instance_shader_parameter("hearth",.173+float(i)*1.713)
		for j in SPARKS:
			var slot:=SPARKS*i+j
			motes.set_instance_transform(slot,Transform3D(Basis.IDENTITY,socket.position))
			motes.set_instance_custom_data(slot,Color(float(slot)*3.719+.157,k,0.,1.))
	embers.name="Cinders"
	embers.multimesh=motes
	embers.extra_cull_margin=2.
	embers.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	parent.add_child(embers)

static func key_at(p:Vector3) -> Vector2i:
	return Vector2i(roundi(p.x*100.),roundi(p.z*100.))

func advance(t:float,lit:float) -> void:
	flow.set_shader_parameter("seconds",t)
	flow.set_shader_parameter("fuel",lit)
	sparks.set_shader_parameter("seconds",t)
	sparks.set_shader_parameter("fuel",lit)
	embers.visible=lit>.22
	for i in flames.size():
		var fire:=flames[i]
		fire.visible=lit>.055
		var draft:=wobble.get_noise_2d(t*1.51,i*8.4)
		var crackle:=wobble.get_noise_2d(t*4.27,i*3.71+61.7)
		gains[i]=1.+draft*.128+crackle*.071
		fire.set_instance_shader_parameter("heat",gains[i])

func illumination(p:Vector3) -> float:
	var id:int=index.get(key_at(p),-1)
	return gains[id] if id>=0 else 1.

func lantern_gain(t:float) -> float:
	return 1.04+.036*wobble.get_noise_1d(t*1.6)
