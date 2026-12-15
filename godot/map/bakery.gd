## The shop front at the north edge of the market. Local +Z faces the plaza.
extends Node3D
const ORIGIN := Vector3(-23.47,0.,7.12)
const SILL := .199
const HALF := .644
var leaves:Array[MeshInstance3D]=[]
var light:=OmniLight3D.new()
var removed:=[0,0]
var _material:=ShaderMaterial.new()
var _box:=BoxMesh.new()
var _oval:=SphereMesh.new()
var _pot:=CylinderMesh.new()
var _batch:=SurfaceTool.new()

# The set batches the old fixed door with its steps and frame. Reindex just
# the two affected surfaces, preserving UVs, finish data and shadow proxies.
func _unseal(m:MeshInstance3D,facade:bool):
	var data:=m.mesh.surface_get_arrays(0)
	var v:PackedVector3Array=data[Mesh.ARRAY_VERTEX]
	var idx:PackedInt32Array=data[Mesh.ARRAY_INDEX]
	var keep:=PackedInt32Array()
	for i in range(0,idx.size(),3):
		var a:Vector3=m.transform*v[idx[i]]-ORIGIN
		var b:Vector3=m.transform*v[idx[i+1]]-ORIGIN
		var c:Vector3=m.transform*v[idx[i+2]]-ORIGIN
		var lo:=a.min(b).min(c)
		var hi:=a.max(b).max(c)
		var remove:=false
		if facade:
			# A U-shaped recess closes the back of the original vestibule.
			remove=lo.x>-.81 and hi.x<.81 and lo.z> -2.12 and hi.z<-.56 and hi.y<2.67
		else:
			remove=lo.x>-.76 and hi.x<.76 and lo.x<.68 and hi.x>-.68 and lo.z>-.1 and hi.z<.25 and hi.y<2.33
		if remove:
			removed[int(facade)]+=1
		else:
			keep.append(idx[i])
			keep.append(idx[i+1])
			keep.append(idx[i+2])
	data[Mesh.ARRAY_INDEX]=keep
	var mesh:=ArrayMesh.new()
	mesh.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,data,[],{},m.mesh.surface_get_format(0))
	mesh.surface_set_material(0,m.mesh.surface_get_material(0))
	m.mesh=mesh
	if m.has_node("Shadow"):m.get_node("Shadow").mesh=mesh

func _part(shape:PrimitiveMesh,p:Vector3,size:Vector3,ink:String,shine:=0.,angle:=0.):
	var a:=shape.get_mesh_arrays()
	var v:PackedVector3Array=a[Mesh.ARRAY_VERTEX]
	var n:PackedVector3Array=a[Mesh.ARRAY_NORMAL]
	var tint:=Color(ink)
	tint.a=shine
	var rot:=Basis(Vector3.BACK,angle)
	for k in a[Mesh.ARRAY_INDEX]:
		_batch.set_color(tint)
		_batch.set_normal(rot*(n[k]/size).normalized())
		_batch.add_vertex(p+rot*(v[k]*size))

func _block(x:float,y:float,z:float,w:float,h:float,d:float,ink:String,shine:=0.,angle:=0.):
	_part(_box,Vector3(x,y,z),Vector3(w,h,d),ink,shine,angle)

func _finish(id:String) -> MeshInstance3D:
	var piece:=MeshInstance3D.new()
	piece.name=id
	_batch.index()
	piece.mesh=_batch.commit()
	piece.material_override=_material
	add_child(piece)
	_batch.begin(Mesh.PRIMITIVE_TRIANGLES)
	return piece

func _door(side:int):
	# Pivot on the outer stile. Raised rails, a brass knob and nine small panes.
	var s:=-side
	_block(s*.319,1.25,0.,.637,2.09,.067,"512d23")
	for i in 5:
		_block(s*(i+.5)*.127,1.243,.032,.121,2.05,.022,["804631","844c32","75432c"][i%3])
	for y in [.295,1.168,2.203]:
		_block(s*.32,y,.054,.637,.107,.057,"673323")
		_block(s*.32,y+.049,.086,.637,.012,.014,"b67541")
	_block(s*.32,1.693,.059,.59,.69,.03,"341f22")
	for i in 3:
		for j in 3:
			_block(s*(.146+i*.174),1.487+.203*j,.083,.149,.175,.022,"ffbc77",.195)
	for y in [.46,2.1]:_block(s*.085,y,.081,.156,.071,.024,"342d28")
	_block(s*.516,1.016,.076,.076,.161,.027,"9c6730")
	_part(_oval,Vector3(s*.516,1.036,.126),Vector3(.09,.09,.108),"e3b75f")
	var leaf:=_finish("WestDoor" if side<0 else "EastDoor")
	leaf.position.x=HALF*side
	leaves.append(leaf)

func _furnish():
	# Wood floor and a woven red runner. The path down its middle is clear.
	for i in 17:
		_block((i-8)*.25,.162,-1.743,.248,.071,3.53,["95613a","825036","a36b42"][i%3])
	_block(0,.201,-1.45,1.07,.008,2.75,"6a2934")
	for s in [-1,1]:
		for x in [.416,.481]:_block(s*x,.207,-1.45,.023,.005,2.74,"f1c26f")
		for i in 7:_block(s*.44,.21,-.25-.395*i,.058,.008,.067,"f9cc73")
		_block(s*.63,1.246,-.433,.065,2.11,.91,"5f3928")
		_block(s*.645,1.25,.066,.069,2.18,.10,"563023")
		_block(s*1.45,1.33,-.84,1.58,2.3,.06,"975134")
		_block(s*1.99,1.44,-2.13,.12,2.54,2.53,"bf8656")
	_block(0,2.309,-.05,1.46,.29,.33,"69372a")
	_block(0,2.55,-1.75,4.1,.18,3.54,"673522")
	_block(0,1.365,-3.32,4.08,2.37,.12,"c29a62")
	_block(0,.591,-3.25,4.,.83,.072,"396564")
	for i in 19:_block((i-9)*.207,.606,-3.202,.023,.8,.026,"274442")
	_block(0,1.023,-3.194,3.98,.068,.123,"613724")
	for x in [-1.5,-.28,1.48]:_block(x,1.407,-3.21,.118,2.26,.14,"643324")
	# Baker's counter and bread racks with scored crusts.
	_block(-.55,.569,-2.898,2.25,.738,.58,"784126")
	for i in 13:_block(-1.55+i*.165,.577,-2.595,.154,.658,.036,"a45a31" if i%2 else "874a2a")
	_block(-.55,.955,-2.89,2.36,.10,.71,"be7541")
	for y in [1.49,1.96]:
		_block(-.67,y-.044,-3.01,1.66,.088,.48,"6c3922")
		_block(-.67,y-.029,-2.767,1.655,.016,.009,"d19244")
	_block(-.805,1.011,-2.759,1.127,.012,.41,"cdac72")
	_block(-.805,1.025,-2.553,1.127,.035,.019,"794527")
	var goods:=MeshInstance3D.new()
	goods.name="BreadsAndCups"
	goods.mesh=preload("res://map/bakery_goods.res")
	add_child(goods)
	# Brass shelf brackets and a small station print behind the counter.
	for j in 2:
		for x in [-1.26,-.54]:
			_block(x,1.337+j*.47,-3.12,.041,.22,.047,"40281e")
			_block(x,1.34+j*.47,-3.03,.033,.145,.041,"a46a37")
	_block(.58,1.62,-3.16,.488,.48,.052,"503327")
	_block(.58,1.62,-3.128,.43,.42,.026,"f7de9d")
	_block(.58,1.63,-3.109,.359,.33,.016,"486977")
	_block(.58,1.578,-3.095,.298,.08,.014,"e3bb65")
	_block(.58,1.66,-3.088,.081,.14,.018,"d39a58")
	_part(_oval,Vector3(.58,1.7,-3.07),Vector3(.07,.07,.018),"fff0ac",.2)
	# Cabinet, books, ceramic jars, plant and hanging lantern.
	_block(1.03,.827,-2.79,.782,1.28,.706,"62331f")
	for i in 3:
		_block(1.03,.434+i*.392,-2.42,.725,.348,.047,"a66136")
		_part(_oval,Vector3(1.03,.44+i*.392,-2.367),Vector3.ONE*.065,"ffcb69")
	for i in 4:_block(.76+i*.086,1.64,-2.736,.078,.302+i*.035,.261,["b9462c","dcad47","34656c","723129"][i])
	_part(_pot,Vector3(.89,.385,-1.57),Vector3(.39,.363,.39),"ac4d2c")
	for i in 9:
		var a:=float(i-4)*.31
		_part(_oval,Vector3(.89-.242*sin(a),.56+.26*cos(a),-1.57+.101*cos(i*7.3)),Vector3(.131,.49,.137),"549348" if i%2 else "93bb4e",0.,a)
	_block(.255,2.29,-2.31,.026,.39,.026,"46312a")
	_part(_pot,Vector3(.255,2.108,-2.31),Vector3(.33,.123,.33),"8b4b24")
	_part(_oval,Vector3(.255,1.975,-2.31),Vector3(.225,.256,.225),"ffe59a",1.)
	_finish("BakeryInterior")

func build(town:Node3D):
	name="MarketBakery"
	position=ORIGIN
	_unseal(town.get_node("15_-102"),false)
	_unseal(town.get_node("Landmark_295496_3"),true)
	_oval.radial_segments=10
	_oval.rings=5
	_pot.height=1.
	_pot.top_radius=.5
	_pot.bottom_radius=.37
	_pot.radial_segments=10
	_material.shader=preload("res://materials/bakery.gdshader")
	_batch.begin(Mesh.PRIMITIVE_TRIANGLES)
	_furnish()
	for side in [-1,1]:_door(side)
	light.position=Vector3(.28,1.86,-2.47)
	light.light_color=Color("ffbf72")
	light.omni_range=3.85
	light.omni_attenuation=.84
	light.light_energy=.53
	light.light_specular=.28
	add_child(light)

func swing(amount:float,night:float):
	leaves[0].rotation.y=deg_to_rad(88.)*amount
	leaves[1].rotation.y=-leaves[0].rotation.y
	_material.set_shader_parameter("warmth",night)
	light.visible=amount>0.
