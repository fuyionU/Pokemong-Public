@tool
## A small, unlit view of the riverbanks. Share the town meshes, but keep
## the water, depth of field, light clusters and shadow maps out of this pass.
extends SubViewport

const MARGIN:=1.18
var eye:=Camera3D.new()
var pigment:=ShaderMaterial.new()
var moving:Dictionary[MeshInstance3D,MeshInstance3D]={}
var level:float

func _include(piece:MeshInstance3D,animate:=false):
	var copy:=MeshInstance3D.new()
	copy.mesh=piece.mesh
	copy.transform=piece.global_transform
	copy.material_override=pigment
	copy.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(copy)
	if animate:moving[piece]=copy

func build(town:Node3D,rail,water:ShaderMaterial,y:float):
	name="RiverReflection"
	level=y
	world_3d=World3D.new()
	size=Vector2i(512,288)
	transparent_bg=true
	render_target_update_mode=SubViewport.UPDATE_WHEN_VISIBLE
	positional_shadow_atlas_size=0
	add_child(eye)
	eye.far=200.
	pigment.shader=preload("res://materials/river_bank.gdshader")
	pigment.set_shader_parameter("level",level)
	var banks:=AABB(Vector3(-10.,level,-27.),Vector3(20.,20.,52.))
	for piece in town.get_children():
		if piece.is_in_group("braziers") or piece.is_in_group("facades") or piece.name=="Lantern":continue
		if piece in [rail.current.body,rail.current.left,rail.current.right]:continue
		if banks.intersects(piece.global_transform*piece.get_aabb()):
			_include(piece,piece.name=="Wheel")
	for train in [rail.current,rail.other]:
		for car in [train.body,train.left,train.right]:_include(car,true)
	water.set_shader_parameter("banks",get_texture())
	water.set_shader_parameter("mirror_scale",1./MARGIN)

func sync(camera:Camera3D,night:float,lit:float):
	# Reflect the camera through the water plane. Reverse X to preserve
	# handedness, then undo it in the water sampler. Overscan covers waves.
	var pose:=camera.global_transform
	pose.origin.y=2.*level-pose.origin.y
	pose.basis=Basis.FLIP_Y*pose.basis*Basis.FLIP_X
	eye.global_transform=pose
	eye.fov=rad_to_deg(2.*atan(tan(deg_to_rad(camera.fov)*.5)*MARGIN))
	pigment.set_shader_parameter("night",night)
	pigment.set_shader_parameter("lit",lit)
	for part in moving:
		moving[part].transform=part.global_transform
		moving[part].visible=part.visible
