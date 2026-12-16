## Validate the Blender / Godot boundary, including data that only the GPU uses.
extends SceneTree

const Scene = preload("res://map/starbrook.scn")
const Ornaments = preload("res://map/ornaments.gd")
const IIID := "576485fef9727018099402d69bdad9d57f4bf6e08c8f1d866e1dfc2ea716c557"
var errors:=0
var checks:=0

func check(ok:bool, label:String) -> void:
	checks+=1
	if not ok:
		push_error("FAIL "+label)
		errors+=1

# The wheel spins about local Z. Bound the full sweep of the rims and
# paddles by a cylinder, leaving the central bearing and shaft out of its width.
func check_wheel(town:Node3D) -> void:
	var wheel:MeshInstance3D=town.get_node("Wheel")
	var radius:=0.
	var back:=INF
	var front:=-INF
	for v in wheel.mesh.get_faces():
		var r:=Vector2(v.x,v.y).length()
		radius=maxf(radius,r)
		if r>.4:
			back=minf(back,v.z)
			front=maxf(front,v.z)
	var immersion:=Ornaments.WATER_Y-(wheel.position.y-radius)
	check(immersion>.05 and immersion<.45,"paddles dip below the river surface")
	var swept:=AABB(Vector3(-radius,-radius,back),Vector3(2.*radius,2.*radius,front-back))
	var gap:=INF
	for piece in town.get_children():
		if piece==wheel or not piece is MeshInstance3D: continue
		var local:Transform3D=wheel.transform.affine_inverse()*piece.transform
		if not (local*piece.get_aabb()).intersects(swept.grow(1.)): continue
		var faces:PackedVector3Array=local*piece.mesh.get_faces()
		for i in range(0,faces.size(),3):
			var lo:=faces[i].min(faces[i+1]).min(faces[i+2])
			var hi:=faces[i].max(faces[i+1]).max(faces[i+2])
			var nearest:=Vector2(clampf(0.,lo.x,hi.x),clampf(0.,lo.y,hi.y))
			gap=minf(gap,maxf(nearest.length()-radius,maxf(back-hi.z,lo.z-front)))
	check(is_finite(gap) and gap>.1,"full wheel sweep clear of stone, dock and bank")
	print("WHEEL clearance >= ",snappedf(gap,.0001)," m, immersion ",snappedf(immersion,.001)," m")

# Test the actual shaft and bearing surfaces in wheel-local coordinates.
# A spindle must be present inside both bores, with enough play for its
# circumscribed circle to turn inside the flats of the polygonal sleeve.
func check_frame(town:Node3D) -> void:
	var wheel:MeshInstance3D=town.get_node("Wheel")
	var frame:=town.get_node_or_null("MillFrame") as MeshInstance3D
	check(frame!=null,"stationary mill trestle")
	if frame==null:return
	var support:=TriangleMesh.new()
	var rotor:=TriangleMesh.new()
	var local:=wheel.transform.affine_inverse()*frame.transform
	check(support.create_from_faces(local*frame.mesh.get_faces()),"trestle mesh")
	check(rotor.create_from_faces(wheel.mesh.get_faces()),"spindle mesh")
	for z in [-1.23,1.25]:
		var center:=Vector3(0,0,z)
		var bore:=INF
		var shaft:=0.
		var closed:=true
		for i in 32:
			var ray:=Vector3(cos(i*TAU/32.),sin(i*TAU/32.),0.)
			var sleeve:=support.intersect_segment(center,center+ray*.28)
			var pin:=rotor.intersect_segment(center+ray*.28,center)
			if sleeve.is_empty() or pin.is_empty():
				closed=false
				continue
			bore=minf(bore,center.distance_to(sleeve.position))
			shaft=maxf(shaft,center.distance_to(pin.position))
		check(closed and shaft>.18 and bore>shaft and bore-shaft<.01,"open bearing around spindle at "+str(z))
		print("BEARING ",z," m: bore min ",snappedf(bore,.0001)," shaft max ",snappedf(shaft,.0001))
	# Probe the posts above the water and the sill under each journal.
	for post in [Vector2(-1.48,1.25),Vector2(1.48,1.25),Vector2(0,-1.23)]:
		var supported:=true
		for y in [-.69,-1.3,Ornaments.WATER_Y-wheel.position.y]:
			var mid:=Vector3(post.x,y,post.y)
			if support.intersect_segment(mid+Vector3.BACK*.6,mid+Vector3.FORWARD*.6).is_empty():
				supported=false
		check(supported,"waterline to sill at "+str(post))

# A nearest-hit ray cannot see a second face at the same depth. Sum all
# triangles on each cap, including faces from neighbouring mesh chunks.
func check_skywalk_caps(town:Node3D) -> void:
	for x in [-3.,3.]:
		for z in [-15.39,-18.61]:
			var centre:=Vector3(x,7.99,z)
			var size:=Vector3(1.43,0.,.70)
			var top:=AABB(centre-size*.5,size).grow(.001)
			var area:=0.
			for piece in town.get_children():
				if not top.intersects(piece.transform*piece.get_aabb()):continue
				var faces:PackedVector3Array=piece.transform*piece.mesh.get_faces()
				for i in range(0,faces.size(),3):
					var a:=faces[i]
					var b:=faces[i+1]
					var c:=faces[i+2]
					if top.has_point(a) and top.has_point(b) and top.has_point(c):
						area+=(b-a).cross(c-a).length()*.5
			check(absf(area-size.x*size.z)<.001,"one pier cap surface at %s (%.4f m²)"%[centre,area])

# Probe the visible surface across both plank-to-paving seams. A bank
# rock can poke through the deck even when the walk field is flat.
func check_freight_landings(town:Node3D) -> void:
	for side in [-1,1]:
		var centre:=Vector3(8.*side,0.,14.)
		var area:=AABB(centre-Vector3(1.,.1,1.1),Vector3(2.,.5,2.2))
		var faces:=PackedVector3Array()
		for part in town.get_children():
			if area.intersects(part.transform*part.get_aabb()):
				faces.append_array(part.transform*part.mesh.get_faces())
		var surface:=TriangleMesh.new()
		check(surface.create_from_faces(faces),"freight landing geometry at "+str(centre))
		var highest:=-INF
		for x in range(-20,21):
			for z in range(-22,23):
				var point:=centre+Vector3(x,0,z)*.05
				var hit:=surface.intersect_segment(point+Vector3.UP*.4,point+Vector3.DOWN*.1)
				if hit:highest=maxf(highest,hit.position.y)
		check(highest>=.019 and highest<=.025,"freight landing at %s, top %.4f m"%[centre,highest])

# Probe the exported roof rather than the source control points. Check that
# the new shopfront pieces leave room for the two swinging door leaves.
func check_fronts(town:Node3D) -> void:
	var canopy:=PackedVector3Array()
	var doorway:=AABB(Vector3(-24.12,.21,6.45),Vector3(1.3,2.04,.88))
	var clear:=true
	for piece in town.get_children():
		if piece.name.begins_with("15_") or piece.name.begins_with("13_"):
			canopy.append_array(piece.transform*piece.mesh.get_faces())
		if piece.name.begins_with("Bakehouse_"):
			var faces:PackedVector3Array=piece.transform*piece.mesh.get_faces()
			for i in range(0,faces.size(),3):
				var bounds:=AABB(faces[i],Vector3.ZERO).expand(faces[i+1]).expand(faces[i+2])
				if bounds.intersects(doorway):clear=false
	check(clear,"new shopfront clear of both door leaves")
	var roof:=TriangleMesh.new()
	check(roof.create_from_faces(canopy),"station awning mesh")
	for x in [19.,20.,21.,22.,23.]:
		var hit:=roof.intersect_segment(Vector3(x,9.1,-8.44),Vector3(x,7.8,-8.44))
		var rise:float=.89*maxf(0.,1.-pow((x-21.)/1.6,2.))
		check(not hit.is_empty() and absf(hit.position.y-8.016-rise)<.09,"vault and standing seams at "+str(x))

func _initialize() -> void:
	var town:=Scene.instantiate()
	if not town.has_meta("blender"):
		push_error("Missing source setup. Repack with tools/starbrook/build.sh")
		town.free()
		quit(1)
		return
	var spec:Dictionary=town.get_meta("blender")
	var args:=OS.get_cmdline_user_args()
	if not args.is_empty():
		check(spec.sha256==FileAccess.get_sha256(args[0]),"saved source fingerprint")
	check(spec.sha256.length()==64,"source fingerprint")
	check(spec.camera.fov>0 and spec.camera.fov<179,"vertical FOV")
	check(spec.camera.axes.size()==3 and spec.camera.origin.size()==3,"camera basis")
	check(spec.sun.energy>0. and spec.ambient.size()==3,"source lighting")
	check(spec.points.size()>0,"point lights")
	var meshes:=0
	var tris:=0
	var surfaces:=0
	var flames:=0
	var glowing:=0
	var finishes_ok:=true
	var textures_ok:=true
	var tree_count:=0
	var crown_gap:=INF
	var tree_detail:=true
	var sizes_ok:=true
	var train:MeshInstance3D=town.get_node("Train")
	var track_z:=train.position.z+train.get_aabb().position.z
	var peak:=0.
	for child in town.get_children():
		if not child is MeshInstance3D: continue
		meshes+=1
		var mesh:=child.mesh as ArrayMesh
		tris+=mesh.surface_get_array_index_len(0)/3
		var format:=mesh.surface_get_format(0)
		var kind: int=(format >> Mesh.ARRAY_FORMAT_CUSTOM0_SHIFT)&Mesh.ARRAY_FORMAT_CUSTOM_MASK
		finishes_ok=finishes_ok and (format&Mesh.ARRAY_FORMAT_CUSTOM0)!=0 and kind==Mesh.ARRAY_CUSTOM_RG_HALF
		if child.is_in_group("braziers"):
			flames+=1
			sizes_ok=sizes_ok and child.has_meta("brazier_scale") and child.get_meta("brazier_scale")>0.
			var finish:PackedByteArray=mesh.surface_get_arrays(0)[Mesh.ARRAY_CUSTOM0]
			for i in range(0,finish.size(),4):
				peak=maxf(peak,finish.decode_half(i))
		if child.is_in_group("rail_garden"):
			tree_count+=1
			var end_z:float=child.position.z+child.get_aabb().end.z
			crown_gap=minf(crown_gap,track_z-end_z-.009)
			tree_detail=tree_detail and mesh.surface_get_array_index_len(0)>=9000*3
		if child.is_in_group("facades"):
			surfaces+=1
			var mat:=mesh.surface_get_material(0) as ShaderMaterial
			textures_ok=textures_ok and mat.get_shader_parameter("fabric") is Texture2D
			if mat.get_shader_parameter("pane"):
				var hdr=mat.get_shader_parameter("source_emission")
				var data:PackedByteArray=mesh.surface_get_arrays(0)[Mesh.ARRAY_CUSTOM0]
				if hdr is Vector3 and hdr.x>0 and data.decode_half(0)>0: glowing+=1
	check(meshes>0 and tris>meshes,"street meshes and index buffers")
	check(finishes_ok and peak>1.,"unclipped material emission and roughness")
	check(textures_ok and surfaces>0 and glowing>0,"textured landmarks and luminous windows")
	check(flames>0,"braziers")
	check(sizes_ok,"bowl radii from Blender sockets")
	if town.has_node("Arcade_102"):check_fronts(town)
	if spec.has("rail"):
		check(tree_count==spec.rail.trees and tree_count==14 and tree_detail,"street oak detail behind the railway")
		check(spec.rail.intersections==0 and spec.rail.leaves_m>.45,"full train path clear, including leaf motion")
		check(crown_gap>1.5 and absf(crown_gap-spec.rail.garden_m)<.001,"packed canopy separation")
		print("Rail grove ",tree_count," trees, min gap ",snappedf(crown_gap,.001)," m")
	if town.has_node("LeftDoor"):
		check_skywalk_caps(town)
		for side in ["LeftDoor","RightDoor"]:
			var door:=town.get_node(side) as MeshInstance3D
			var bounds:=door.get_aabb()
			check(bounds.size.x>.75 and bounds.end.z< -22.31,"sliding panel clear of platform: "+side)
		check(spec.rail.garden_m>1.5 and spec.points.size()==75,"skywalk stop lights and trees")
	for part in ["Train","Wheel","Lantern"]:
		check(town.get_node_or_null(part) is MeshInstance3D,part)
	# Count-specific regression for the unmodified third set only.
	if spec.sha256=="ab277fb4c166adc7522aa6416b92368e6086d3e4896e71ad359b8d02cd9463b5":
		check(meshes==235 and tris==1087378 and surfaces==17,"Starbrook III geometry")
		check(flames==13 and glowing==4 and peak==27.,"Starbrook III emission")
		check(spec.points.size()==72 and spec.camera.lens_mm==43.,"Starbrook III lights and lens")
	if town.has_node("LeftDoor") or town.has_node("MillFrame"):
		check_frame(town)
		check_freight_landings(town)
	if args.is_empty() or spec.sha256==IIID or town.has_node("LeftDoor") or town.has_node("MillFrame"):
		check_wheel(town)
	if spec.sha256 in [IIID,"5734a94fcbc89395c5ad1117abc17ec8a9380c2f9f65d328709db7f746b3d31b",
			"d0261630e87367cf05ce017748b1754264f53a9920fc13fdb2da0ccf9dcc3d9e"]:
		check(meshes==402 and tris==(1239804 if spec.sha256==IIID else 1239544) and surfaces==17,"street geometry and lamp-sized blocks")
		check(flames==13 and glowing==4 and peak==27.,"emission")
		check(spec.points.size()==72 and spec.camera.lens_mm==43.,"lights and lens")
	print("SET ",meshes," meshes, ",tris," tris, ",flames," flames, ",glowing," emissive facades")
	print("SET CHECKS ",checks," FAILED ",errors)
	town.free()
	quit(0 if errors==0 else 1)
