## Run offline against 星弧竞技场-II/漫游. Only the packed arena is needed at runtime.
extends SceneTree

const Pennant=preload("res://arena/pennant.gdshader")
const Board=preload("res://arena/display.gdshader")
const Support=preload("res://arena/supporter.gdshader")
const Surface=preload("res://arena/court.gdshader")
var source:String
var obj:Dictionary
var finishes:Dictionary={}
var textures:Dictionary={}
var stadium:=Node3D.new()

func _initialize():
	source=OS.get_cmdline_user_args()[0]
	obj=JSON.parse_string(FileAccess.get_file_as_string(source.path_join("court.json")))
	stadium.name="StarArc"
	stadium.set_meta("cameras",obj.cameras)
	load_meshes()
	var result:=PackedScene.new()
	var err:=result.pack(stadium)
	if err==OK: err=ResourceSaver.save(result,"res://arena/court.scn",ResourceSaver.FLAG_COMPRESS)
	print("StarArc ",stadium.get_child_count()," meshes, ",error_string(err))
	stadium.free()
	quit(err)

func tex(key:String) -> ImageTexture:
	if not textures.has(key):
		var bitmap:=Image.new()
		var result:=bitmap.load_png_from_buffer(FileAccess.get_file_as_bytes(source.path_join(key+".png")))
		assert(result==OK)
		textures[key]=ImageTexture.create_from_image(bitmap)
	return textures[key]

func finish(key:String) -> ShaderMaterial:
	if not finishes.has(key):
		var m:=ShaderMaterial.new()
		m.shader=Pennant if key=="pennant" else Surface
		m.set_shader_parameter("grain",tex("grain"))
		if key=="pennant":
			finishes[key]=m
			return m
		m.set_shader_parameter("stone",key=="stone")
		if key=="fans":
			m.shader=Support
			m.set_shader_parameter("people",tex(key))
			finishes[key]=m
			return m
		if key in ["halo","cap","clock","band"]:
			m.shader=Board
			m.set_shader_parameter("ink",tex(key))
			m.set_shader_parameter("zone",["halo","cap","band","clock"].find(key))
			m.set_shader_parameter("luminance",.81 if key=="halo" else .93)
			finishes[key]=m
			return m
		m.set_shader_parameter("light",{"badge":.69,"edge":3.25,"fabric":.27,"glass":.08,"white":3.7}.get(key,0.))
		m.set_shader_parameter("rough",{"glass":.22,"brass":.37}.get(key,.78))
		m.set_shader_parameter("metal",{"glass":.25,"brass":.42}.get(key,0.))
		finishes[key]=m
	return finishes[key]

func load_meshes():
	var file:=FileAccess.open(source.path_join("court.bin"),FileAccess.READ)
	for row in obj.objects:
		var n:=int(row[2])
		var m:=int(row[3])
		var verts:=file.get_buffer(n*12).to_vector3_array()
		var colors:=file.get_buffer(n*4)
		var uv:=file.get_buffer(n*8).to_vector2_array()
		var tri:=file.get_buffer(m*4).to_int32_array()
		# Older exhibition exports have extra painted meshes over the tiles.
		# Consume their buffers but keep the playable battle floor clear.
		if "对阵位" in row[0] or "红白精灵球" in row[0]:continue
		var normal:=PackedVector3Array()
		var pigment:=PackedColorArray()
		normal.resize(n)
		pigment.resize(n)
		for i in n:
			pigment[i]=Color8(colors[i*4],colors[i*4+1],colors[i*4+2])
		for i in range(0,m,3):
			var a:=tri[i]
			var b:=tri[i+1]
			var c:=tri[i+2]
			var face:=(verts[c]-verts[a]).cross(verts[b]-verts[a]).normalized()
			normal[a]=face
			normal[b]=face
			normal[c]=face
		var arr:=[]
		arr.resize(Mesh.ARRAY_MAX)
		arr[Mesh.ARRAY_VERTEX]=verts
		arr[Mesh.ARRAY_INDEX]=tri
		arr[Mesh.ARRAY_COLOR]=pigment
		arr[Mesh.ARRAY_NORMAL]=normal
		arr[Mesh.ARRAY_TEX_UV]=uv
		var mesh:=ArrayMesh.new()
		mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,arr)
		var o:=MeshInstance3D.new()
		o.name=row[0]
		o.mesh=mesh
		o.material_override=finish(row[1])
		if row[1]=="pennant":o.extra_cull_margin=.6
		o.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_DOUBLE_SIDED
		stadium.add_child(o)
		o.owner=stadium
	assert(file.get_position()==file.get_length())
	file.close()

