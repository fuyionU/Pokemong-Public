## Only needed after editing the Blender set. Run with --script after --import.
extends SceneTree

func vec(a:Array) -> Vector3:
	return Vector3(a[0],a[1],a[2])

func check_camera(spec:Dictionary) -> bool:
	var view:Dictionary=spec.source.camera
	var axes:Array=view.axes
	var camera:=Transform3D(Basis(vec(axes[0]),vec(axes[1]),vec(axes[2])),vec(view.origin))
	var f:=360./tan(deg_to_rad(view.fov)*.5)
	var error:=0.
	for row in spec.projections:
		var local:=camera.affine_inverse()*vec(row)
		var p:=Vector2(640.,360.)+Vector2(local.x,-local.y)*f/(-local.z)
		var goal:=Vector2(row[3]*1280.,row[4]*720.)
		error=maxf(error,p.distance_to(goal))
	print("Blender camera ",view.lens_mm," mm, max reprojection error ",error," px @ 1280 x 720")
	return error < .01

func _initialize():
	var stage := OS.get_cmdline_user_args()[0].simplify_path()
	var spec: Dictionary = JSON.parse_string(FileAccess.get_file_as_string(stage.path_join("set.json")))
	if not check_camera(spec):
		push_error("Camera projection diverges from the Blender frame")
		quit(1)
		return
	var stream := FileAccess.open(stage.path_join("set.bin"), FileAccess.READ)
	var root := Node3D.new()
	root.name = "Starbrook"
	root.set_meta("lights", spec.lights)
	root.set_meta("blender", spec.source)
	var common := load("res://materials/masonry.tres") as ShaderMaterial
	var house_shader := load("res://materials/facade.gdshader") as Shader
	var total := 0
	for chunk in spec.groups:
		var count := stream.get_32()
		var n := stream.get_32()
		total += n / 3
		var arrays := []
		arrays.resize(Mesh.ARRAY_MAX)
		arrays[Mesh.ARRAY_VERTEX] = stream.get_buffer(12 * count).to_vector3_array()
		arrays[Mesh.ARRAY_NORMAL] = stream.get_buffer(12 * count).to_vector3_array()
		arrays[Mesh.ARRAY_COLOR] = stream.get_buffer(16 * count).to_color_array()
		arrays[Mesh.ARRAY_TEX_UV] = stream.get_buffer(8 * count).to_vector2_array()
		arrays[Mesh.ARRAY_TEX_UV2] = stream.get_buffer(8 * count).to_vector2_array()
		arrays[Mesh.ARRAY_CUSTOM0] = stream.get_buffer(4 * count)
		arrays[Mesh.ARRAY_INDEX] = stream.get_buffer(4 * n).to_int32_array()
		var mesh := ArrayMesh.new()
		mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, arrays, [], {},
				Mesh.ARRAY_CUSTOM_RG_HALF << Mesh.ARRAY_FORMAT_CUSTOM0_SHIFT)
		var inst := MeshInstance3D.new()
		inst.name = chunk.name
		inst.mesh = mesh
		var p: Array = chunk.origin
		inst.position = Vector3(p[0], p[1], p[2])
		inst.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_DOUBLE_SIDED
		if chunk.kind == "house":
			var mat := ShaderMaterial.new()
			mat.shader = house_shader
			mat.set_shader_parameter("fabric", load("res://art/houses/" + chunk.texture))
			mat.set_shader_parameter("pane", ("h_mado" in chunk.surface or "light1" in chunk.surface))
			mat.set_shader_parameter("source_emission", vec(chunk.emission))
			mesh.surface_set_material(0, mat)
			inst.add_to_group("facades",true)
		else:
			mesh.surface_set_material(0, common)
		if chunk.kind.begins_with("Flame"):
			inst.set_meta("brazier_scale",chunk.brazier_scale)
			inst.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
			inst.add_to_group("braziers",true)
		if chunk.name.begins_with("Grove"):
			inst.add_to_group("rail_garden",true)
		if chunk.kind == "Lantern":
			inst.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		root.add_child(inst)
		inst.owner = root
	assert(stream.get_position() == stream.get_length())
	var result := PackedScene.new()
	var err := result.pack(root)
	if err == OK:
		err = ResourceSaver.save(result, "res://map/starbrook.scn", ResourceSaver.FLAG_COMPRESS)
	print("Starbrook staged ", root.get_child_count(), " meshes, ", total, " triangles. ", error_string(err))
	root.free()
	quit(err)
