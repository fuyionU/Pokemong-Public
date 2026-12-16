@tool
extends Node3D
const Rig = preload("res://system/camera_rig.gd")
const INK = preload("res://materials/figure.gdshader")
const CONTACT = preload("res://materials/contact.gdshader")
const UNIT := .053
const Cast = preload("res://actors/cast.gd")
const CROWD := [
	["professor_juniper",Vector3(-24.83,.041,11.42)],
	["cilan",Vector3(-17.6,.041,10.43)],
	["elesa",Vector3(-12.94,4.841,-8.49)],
	["clay",Vector3(13.12,.042,15.27)],
	["skyla",Vector3(-9.64,8.042,-17.71)],
	["alder",Vector3(21.,4.845,-6.36)]
]

# Palm coordinates in a 32 px cell. Back and front use the right hand
# in each pose. Profiles show the carrying arm opposite the free arm.
const GRIPS := {
	"hilbert":[Vector2(23,23),Vector2(22,21),Vector2(22,23),Vector2(9,23),Vector2(10,20),Vector2(11,22)],
	"hilda":  [Vector2(23,23),Vector2(22,23),Vector2(22,21),Vector2(9,23),Vector2(10,22),Vector2(10,20)],
	"cheren": [Vector2(23,25),Vector2(22,24),Vector2(22,22),Vector2(9,25),Vector2(10,22),Vector2(11,24)],
	"bianca": [Vector2(22,23),Vector2(22,24),Vector2(21.5,21),Vector2(10,23),Vector2(10,21),Vector2(11,24)]
}
# Neutral, reach and return. The visible free arm in the sheet moves
# backwards on the second pose and forwards on the third.
const PROFILE_GRIPS := [Vector2(9,23),Vector2(7.5,22),Vector2(10.5,24)]

var art := MeshInstance3D.new()
var shadow := MeshInstance3D.new()
var paint := ShaderMaterial.new()
var key := ""
var front_frame:int:
	get: return 2 if key=="cilan" else 3
var frame := 3
# The two rivals plant their moving foot on row 31 in vertical strides.
var anchor:float:
	get: return 32. if key in ["cheren","bianca"] and frame in [1,2,4,5] else 31.
var stride := 0.
var step_lag := 0.
var nameplate:String:
	get: return Cast.PLAYERS.get(key,Cast.GUESTS.get(key,""))
var hand_position := Vector3.ZERO

func build(kind:String, p:Vector3, is_player:=false) -> void:
	if not (Cast.PLAYERS if is_player else Cast.GUESTS).has(kind):
		push_error("Invalid lobby role for "+kind)
		return
	position = p
	paint.shader=INK
	paint.set_shader_parameter("hero",1. if is_player else 0.)
	_set_sheet(kind)
	var card := QuadMesh.new()
	card.size=Vector2.ONE*32.*UNIT
	art.mesh=card
	art.material_override=paint
	art.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_DOUBLE_SIDED
	add_child(art)
	var patch := PlaneMesh.new()
	patch.size=Vector2(.96,.54)
	shadow.mesh=patch
	shadow.position.y=.012
	shadow.cast_shadow=GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	var mat:=ShaderMaterial.new()
	mat.shader=CONTACT
	shadow.material_override=mat
	add_child(shadow)

func choose_trainer(kind:String) -> void:
	if key in Cast.PLAYERS and kind in Cast.PLAYERS:
		_set_sheet(kind)

func _set_sheet(kind:String) -> void:
	key=kind
	name=kind
	frame=front_frame
	var sprite := load("res://art/cast/%s_sheet.png" % kind) as Texture2D
	paint.set_shader_parameter("sheet",sprite)
	paint.set_shader_parameter("count",sprite.get_width()/32.)
	if kind in GRIPS:
		paint.set_shader_parameter("front_grip",GRIPS[kind][3])

func face_visitor(direction:Vector2) -> void:
	if key=="cilan":
		# The nine-frame sheet has only back, front and left standing poses.
		frame=4 if direction.x<-.72 else (0 if direction.y<-.72 else front_frame)
	else:
		walk(0.,direction)

func walk(distance:float,direction:Vector2) -> void:
	if direction.length_squared()>.02:
		if absf(direction.x)>.72: frame = 6 if direction.x<0. else 9
		else: frame = 0 if direction.y<0. else 3
	else: frame -= frame%3
	if distance>.0001:
		stride=fposmod(stride+distance/1.47,1.)
		frame += [0,1,0,2][floori(stride*4.)%4]
	else: stride=0.

func face_camera(cam:Rig, night:float, lamps:float, stairs:=Vector3.ZERO) -> void:
	var eye := cam.global_basis.z
	var yaw := atan2(eye.x,eye.z)
	var b := Basis(Vector3.UP,yaw) * Basis(Vector3.RIGHT,cam.sprite_pitch)
	var lift:=step_lag
	if stairs.x>0.:
		# Both shoe pixels must occupy the same tread, even when the follow
		# camera turns across a flight. Ease back into the billboard on landings.
		var up:=cam.global_basis.y
		var height:=up.dot(b.y)
		b=b.slerp(Basis.IDENTITY,stairs.x)
		# Keep the rows of the sprite level in screen space without moving
		# either sole into the riser. The widest planted pose spans 8 pixels.
		b.x.y-=up.dot(b.x)/up.y
		b.x/=cam.global_basis.x.dot(b.x)
		b.y*=height/up.dot(b.y)
		lift=maxf(lift,absf(b.x.y)*4.*UNIT-.019)
	art.basis=b
	var offset:=Vector3(0.,lift,stairs.z)
	art.position=b.y*((anchor-16.)*UNIT)+offset
	shadow.rotation.y=yaw*(1.-stairs.x)
	shadow.position.z=stairs.y
	shadow.scale.z=lerpf(1.,.43,stairs.x)
	paint.set_shader_parameter("night",night)
	paint.set_shader_parameter("lamps",lamps)
	paint.set_shader_parameter("frame",float(frame))
	if key in GRIPS:
		var grip:Vector2=GRIPS[key][frame] if frame<6 else PROFILE_GRIPS[frame%3]
		if frame>=9: grip.x=32.-grip.x
		grip.y+=.25 # Centre the bar inside the palm.
		paint.set_shader_parameter("grip_px",grip)
		var palm:=art.to_global(Vector3(grip.x-16.,16.-grip.y,0.)*UNIT)
		# Project along the view ray. More depth clearance on stairs keeps
		# the lower corners clear of the stone caps without losing the grip.
		hand_position=palm+palm.direction_to(cam.global_position)*lerpf(.11,.23,stairs.x)
