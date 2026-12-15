@tool
## A half-size figure pixel per cell. The fist wraps over the top bar,
## with the two ends of the bar visible on either side of the fingers.
extends RefCounted

const CELL := preload("res://actors/resident.gd").UNIT*.5
const ROWS := [
	"..shh..",
	".shhhs.",
	"BbshsbB",
	".bSSSb.",
	".b...b.",
	".dBbBd.",
	"dbBBbbd",
	"dagyyad",
	"dawWWyd",
	"dayygad",
	".dbbbd.",
]
const COLORS := {
	"d":"261927", "b":"583139", "B":"ad6632",
	"h":"ffdbb5", "s":"db916b", "S":"904b37",
	"a":"ad5627", "g":"da812b", "y":"efa847", "w":"ffc877", "W":"ffdf99",
}
# Include the warm bounce on the fingers and the brass grip.
const GLOW := {
	"h":"956b52", "s":"743e30", "S":"49232a", "b":"30151a", "B":"643111",
	"a":"8c2209", "g":"d64b09", "y":"ff8b15", "w":"ffca43", "W":"ffe89c"
}
# The mesh origin is inside the glass. The handle crosses the fist.
const LIGHT_ROW := 8
const GRIP_ROW := 2
const GRIP := Vector3.UP*(LIGHT_ROW-GRIP_ROW)*CELL

static func build(lamp:MeshInstance3D) -> StandardMaterial3D:
	var size:=Vector2i(ROWS[0].length(),ROWS.size())
	var paint:=Image.create(size.x,size.y,false,Image.FORMAT_RGBA8)
	var light:=Image.create(size.x,size.y,false,Image.FORMAT_RGB8)
	for y in size.y:
		for x in size.x:
			var ink:String=ROWS[y][x]
			if ink==".": continue
			paint.set_pixel(x,y,Color(COLORS[ink]))
			if ink in GLOW: light.set_pixel(x,y,Color(GLOW[ink]))
	var mat:=StandardMaterial3D.new()
	mat.texture_filter=BaseMaterial3D.TEXTURE_FILTER_NEAREST
	mat.transparency=BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR
	mat.albedo_texture=ImageTexture.create_from_image(paint)
	mat.emission_enabled=true
	mat.emission_operator=BaseMaterial3D.EMISSION_OP_MULTIPLY
	mat.emission=Color.WHITE
	mat.emission_texture=ImageTexture.create_from_image(light)
	mat.specular_mode=BaseMaterial3D.SPECULAR_DISABLED
	var quad:=QuadMesh.new()
	quad.size=Vector2(size)*CELL
	quad.center_offset=Vector3.UP*(LIGHT_ROW+.5-size.y*.5)*CELL
	lamp.mesh=quad
	lamp.material_override=mat
	return mat
