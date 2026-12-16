@tool
extends Camera3D
# Values in Godot metres. X is east, -Z is north, Y is elevation.
# [player, camera, target, horizontal span at target, facing frame]
const GALLERY := ["gate","bridge","jetty","market","steps","crest","station","sky","mill","town","blender"]
const PREVIEW := ["blender","follow","gate","bridge","jetty","market","steps","crest","station","sky","mill","town"]
const SHOTS := {
	"jetty": [Vector3(0,.058,14.14),Vector3(0.,5.63,29.6),Vector3(0.,1.78,13.1),21.59,3],
	"market": [Vector3(-23,.057,12), Vector3(-20.61,8.79,28.1), Vector3(-21.,1.73,10.78), 20.3, 3],
	"steps": [Vector3(-14,1.234,5.12),Vector3(-7.4,11.9,22),Vector3(-12.74,3.71,1.7),22.85,1],
	"crest": [Vector3(-10,4.845,-4.22),Vector3(-23.5,15.,4.9),Vector3(-10.47,6.62,-6.93),22.21,0],
	"gate": [Vector3(-8.65,4.85,-5.86),Vector3(-22.66,11.92,4.11),Vector3(-4.71,6.58,-7.9),21.3,10],
	"bridge": [Vector3(-.68,4.865,-5.88),Vector3(-17.4,13.49,8.7),Vector3(-.71,6.48,-6.11),21.92,10],
	"station": [Vector3(19.28,4.85,-5.51),Vector3(25,17.25,13.5),Vector3(19.86,6.68,-6.73),20.8,9],
	"sky": [Vector3(-2.93,8.05,-16.88),Vector3(-11.23,17.57,-2.84),Vector3(-1.,9.73,-17.3),21.,10],
	"mill": [Vector3(6.82,.055,14),Vector3(9.4,14.4,20.3),Vector3(6.5,.44,10.36),17.3,6],
	"town": [Vector3(-23,.057,12),Vector3(6.,55.,85.),Vector3(0.,4.5,-1.),83.5,3]
}
var focus := 19.0
const SPRITE_PITCH := -.227
var sprite_pitch := SPRITE_PITCH
var gallery := ""
var anchor := Vector3.ZERO
var source_view: Dictionary
const FOLLOW_AIM := Vector3(0.,1.40,-.61)
const FOLLOW_RANGE := 18.7
var track := Vector3.ZERO
var travel := Vector3.ZERO

func is_overview() -> bool:
	return gallery in ["town","blender"]

func vector(values:Array) -> Vector3:
	return Vector3(values[0],values[1],values[2])

func _ready():
	if not Engine.is_editor_hint(): current = true
	near = .19
	far = 185.

func frame(eye:Vector3, sight:Vector3, span:float, focus_point:Vector3) -> void:
	look_at_from_position(eye, sight, Vector3.UP)
	fov = rad_to_deg(2.*atan(span*9./32./eye.distance_to(sight)))
	focus = (eye-focus_point).dot(global_basis.z)

func pose(id:String) -> void:
	gallery=id
	travel=Vector3.ZERO
	if id=="blender":
		var axes:Array=source_view.axes
		transform=Transform3D(Basis(vector(axes[0]),vector(axes[1]),vector(axes[2])),vector(source_view.origin))
		fov=source_view.fov
		focus=(position-Vector3(0,4.8,-6)).dot(basis.z)
		return
	var row: Array = SHOTS[id]
	var focal_point:Vector3=row[0]+Vector3.UP*.83
	if id=="town": focal_point=row[2]
	# Keep the trainer and the wheel on opposite sides of the focus plane.
	if id=="mill": focal_point=focal_point.lerp(Vector3(5.04,-.375,9.12),.5)
	frame(row[1],row[2],row[3],focal_point)

func follow(point:Vector3,delta:float,snap:=false) -> void:
	gallery = ""
	# Measure actual motion after resolving walls and steps. Includes automatic walks.
	travel=Vector3.ZERO if snap or delta<=0. else ((point-track)/delta).limit_length(6.5)
	track=point
	if snap: anchor=point
	else: anchor=anchor.lerp(point,1.-exp(-delta*8.))
	var aim:=anchor+FOLLOW_AIM
	frame(aim+back_at(anchor)*FOLLOW_RANGE,aim,20.24,point+Vector3.UP*.84)

func back_at(p:Vector3) -> Vector3:
	var crossing := (1.-smoothstep(7.,15.,absf(p.x))) * (1.-smoothstep(2.,9.,absf(p.z+6.)))
	var mill := (1.-smoothstep(3.,15.,absf(p.x-4.))) * smoothstep(6.,13.,p.z)
	var overlook := (1.-smoothstep(4.,15.,absf(p.x))) * smoothstep(9.,16.,-p.z)
	var turn := deg_to_rad(31.*crossing+17.*mill+12.*overlook)
	var roof := (1.-smoothstep(2.,8.,absf(p.x+12.4))) * smoothstep(12.,16.3,-p.z)
	# Raise the sightline at the near parapet. Keep depth testing on the
	# stone and use the same camera curve when predicting light coverage.
	var parapet:=(1.-smoothstep(6.6,8.8,absf(p.x)))*smoothstep(-6.,-4.78,p.z)*(1.-smoothstep(-4.5,-3.,p.z))
	var pitch := deg_to_rad(28.5-7.0*crossing-7.5*mill+14.2*roof+14.*parapet)
	return Vector3(-sin(turn)*cos(pitch),sin(pitch),cos(turn)*cos(pitch))

func forecast(seconds:float) -> Transform3D:
	if gallery!="" or travel.is_zero_approx():return global_transform
	var p:=track+travel*seconds
	var back:=back_at(p)
	return Transform3D(Basis.looking_at(-back),p+FOLLOW_AIM+back*FOLLOW_RANGE)
