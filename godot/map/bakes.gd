## Turned pottery and baked goods. Coordinates are in metres in the bakery.
## Build once with tools/starbrook/bake_goods.gd.
extends RefCounted

var positions:=PackedVector3Array()
var normals:=PackedVector3Array()
var colours:=PackedColorArray()
var uvs:=PackedVector2Array()
var indices:=PackedInt32Array()
var painting:=PackedVector2Array()
var contact_points:=PackedVector3Array()
var contact_alpha:=PackedColorArray()
var contact_indices:=PackedInt32Array()

func put(p:Vector3,col:Color,glaze:float,pigment:=0.,pattern:=Vector2.ZERO):
	positions.append(p)
	colours.append(col)
	uvs.append(Vector2(glaze,pigment))
	painting.append(pattern)

func contact(p:Vector3,rx:float,rz:float):
	# Three soft rings fade out to the timber beyond the actual footprint.
	const N:=24
	var base:=contact_points.size()
	for row in 4:
		var radius:float=[.001,.52,.78,1.][row]
		for i in N:
			var a:=float(i)*TAU/N
			contact_points.append(p+Vector3(cos(a)*rx*radius,.0012,sin(a)*rz*radius))
			contact_alpha.append(Color(.075,.02,.01,[.87,.77,.29,0.][row]))
			if row==3:continue
			var v:=base+row*N+i
			var next:=base+row*N+(i+1)%N
			contact_indices.append_array(PackedInt32Array([v,next,v+N,next,next+N,v+N]))

# Every ring joins at the back without a split normal across the seam.
func stitch(n:int,rows:int,flip:=false):
	var start:=positions.size()-n*rows
	var offset:=indices.size()
	indices.resize(offset+n*(rows-1)*6)
	for row in rows:
		for j in n:
			var i:=start+row*n+j
			var left:=start+row*n+posmod(j-1,n)
			var right:=start+row*n+(j+1)%n
			var along:=positions[mini(i+n,start+(rows-1)*n+j)]-positions[maxi(i-n,start+j)]
			var norm:=along.cross(positions[right]-positions[left]).normalized()
			normals.append(-norm if flip else norm)
			if row+1==rows:continue
			var b:=i+n if flip else right
			var c:=right if flip else i+n
			indices[offset]=i
			indices[offset+1]=b
			indices[offset+2]=c
			indices[offset+3]=c
			indices[offset+4]=b
			indices[offset+5]=right+n
			offset+=6

func loaf(p:Vector3,size:Vector3,cut:int,turn:float):
	contact(p,size.x*1.05,size.z*1.05)
	const N:=72
	const R:=35
	var rot:=Basis(Vector3.UP,turn)
	for i in R:
		var a:float=lerpf(-1.568,1.568,float(i)/(R-1))
		var rise:=sin(a)
		var radial:=cos(a)
		for j in N:
			var angle:=TAU*j/N
			var x:=radial*cos(angle)
			var z:=radial*sin(angle)
			var front:=z-.25
			# Signed distance to a baker's cuts, raised edge and exposed crumb.
			var d:=10.
			if cut==0:
				for k in 4:
					d=minf(d,Vector2((x-.22*front-(k-1.5)*.408)*8.7,front*1.54).length())
			elif cut==1:
				d=Vector2((absf(x)-absf(front))/.175,Vector2(x,front).length()/.766).length()
			else:
				d=Vector2((absf(x)-.32+.14*front)/.136,front/.626).length()
			if rise<.12:d=10.
			var seam:=1.-smoothstep(.36,.96,d)
			var ear:=smoothstep(.63,1.,d)*(1.-smoothstep(1.,1.45,d))
			var top:=maxf(rise,0.)
			var crust:=Color("e8a64e").lerp(Color("ad451b"),smoothstep(.27,1.,top))
			crust=crust.lerp(Color("86401c"),ear*.74)
			crust=crust.lerp(Color("ffdf91"),seam)
			var height:=rise*(.31 if rise<0. else 1.)+ear*.056-seam*.15
			height+=.014*sin(7.*angle+cut)*radial*top
			put(p+rot*(size*Vector3(x,maxf(0.,.247+height),z)),crust,0.,top*(1.-seam)*(.76 if cut==1 else .36))
	stitch(N,R)

func crescent(p:Vector3,turn:float):
	contact(p+Vector3(0,0,.001),.19,.129)
	const N:=22
	const R:=57
	var rot:=Basis(Vector3.UP,turn)
	for i in R:
		var f:=float(i)/(R-1)
		var s:=2.*f-1.
		var a:=s*1.91
		var fold:=absf(s)*4.3+.16
		var edge:=pow(absf(cos(PI*fold)),8.)
		var roll:=maxf(.074,pow(1.-s*s,.94))*(1.-.167*edge)
		var centre:=Vector3(.13*sin(a),.084-.035*s*s,-.107*cos(a)+.056)
		var side:=Vector3(-sin(a),0.,cos(a))
		for j in N:
			var b:=TAU*j/N
			var surface:Vector3=Vector3.UP*.085*cos(b)+side*.084*sin(b)
			var gold:=Color("ffc25c").lerp(Color("b54a14"),smoothstep(.05,1.,cos(b)))
			gold=gold.lerp(Color("84390d"),edge*.86)
			if fmod(fold,1.)>.79:gold=gold.lightened(.13)
			var dough:=centre+surface*roll
			dough.y=maxf(.0,dough.y-.007-.039*s*s)
			put(p+rot*dough,gold,.1)
	stitch(N,R,true)

# Radius/height of the section, including the recessed foot, rolled lip and
# the inside of the bowl all the way to the bottom. The handle is a bent tube.
const PROFILE:=[
	[.001,.05],[.55,.05],[.56,.00],[.68,.00],[.70,.07],[.81,.10],
	[.88,.17],[.94,.30],[.962,.50],[.98,.69],[.988,.83],[1.,.925],
	[1.025,.953],[1.025,.98],[1.,1.],[.94,1.],[.913,.984],[.904,.952],
	[.888,.82],[.85,.34],[.796,.216],[.72,.175],[.49,.144],[.001,.144]]
func cup(p:Vector3,r:float,h:float,paint:Color,trim:Color,turn:float):
	contact(p,r*1.29,r*1.13)
	const N:=64
	var rot:=Basis(Vector3.UP,turn)
	var china:=Color("fff5db")
	var band:=2. if trim.r>.9 else (3. if trim.b>.45 else 4.)
	for i in PROFILE.size():
		var section:Vector2=Vector2(PROFILE[i][0],PROFILE[i][1])
		for j in N:
			var a:=TAU*j/N
			var dye:=paint
			if i<=4:dye=trim
			if i>=14:dye=china
			var v:=Vector3(cos(a)*section.x*r,h*section.y,sin(a)*section.x*r)
			var fold:=absf((j%8)*.25-1.)
			put(p+rot*v,dye,.94,band if i<=13 else 0.,Vector2(fold,section.y))
	stitch(N,PROFILE.size())
	const R:=23
	for i in R:
		var a:=lerpf(-1.83,1.83,float(i)/(R-1))
		var center:=Vector3(r*(1.+.613*cos(a)),h*(.548+.303*sin(a)),0.)
		var out:=Vector3(cos(a),sin(a),0.)
		var radius:=r*(.132+.069*pow(absf(sin(a)),4.))
		for j in 12:
			var b:=TAU*j/12.
			var rim:=out*cos(b)+Vector3.BACK*sin(b)
			put(p+rot*(center+radius*rim),paint,.92)
	stitch(12,R)
	# Slightly concave tea surface below a distinct inner rim.
	for j in 3:
		for k in N:
			var a:=TAU*k/N
			var radius:float=r*[.896,.866,.001][j]
			put(p+Vector3(cos(a)*radius,h*(.847 if j==0 else .829),sin(a)*radius),Color("cf9550" if j==0 else "662b10"),1.,-1.,Vector2(cos(a),sin(a))*radius/r)
	stitch(N,3)

func bake() -> ArrayMesh:
	for i in 3:
		loaf(Vector3(-1.155+.5*i,1.96,-2.952),Vector3(.24,.136,.132),0,.12-i*.13)
	for i in 4:
		loaf(Vector3(-1.258+.383*i,1.49,-2.936),Vector3(.182,.183,.162),1+i%2,-.15+.07*i)
	for i in 3:
		crescent(Vector3(-1.144+.358*i,1.017,-2.77),.19-.12*i)
	cup(Vector3(-.039,1.005,-2.697),.091,.204,Color("f9efd6"),Color("bb4426"),2.96)
	cup(Vector3(.214,1.005,-2.756),.097,.241,Color("237778"),Color("f5c86c"),-.29)
	cup(Vector3(.477,1.005,-2.666),.093,.183,Color("fff2d8"),Color("315b86"),-.48)
	var arrays:=[]
	arrays.resize(Mesh.ARRAY_MAX)
	arrays[Mesh.ARRAY_VERTEX]=positions
	arrays[Mesh.ARRAY_NORMAL]=normals
	arrays[Mesh.ARRAY_COLOR]=colours
	arrays[Mesh.ARRAY_TEX_UV]=uvs
	arrays[Mesh.ARRAY_TEX_UV2]=painting
	arrays[Mesh.ARRAY_INDEX]=indices
	var display:=ArrayMesh.new()
	display.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,arrays)
	var finish:=ShaderMaterial.new()
	finish.shader=preload("res://materials/bakes.gdshader")
	display.surface_set_material(0,finish)
	arrays.fill(null)
	arrays[Mesh.ARRAY_VERTEX]=contact_points
	arrays[Mesh.ARRAY_COLOR]=contact_alpha
	arrays[Mesh.ARRAY_INDEX]=contact_indices
	display.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES,arrays)
	var contact_mat:=StandardMaterial3D.new()
	contact_mat.cull_mode=BaseMaterial3D.CULL_DISABLED
	contact_mat.vertex_color_use_as_albedo=true
	contact_mat.shading_mode=BaseMaterial3D.SHADING_MODE_UNSHADED
	contact_mat.transparency=BaseMaterial3D.TRANSPARENCY_ALPHA
	display.surface_set_material(1,contact_mat)
	return display
