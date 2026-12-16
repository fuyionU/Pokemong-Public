@tool
## One set of actors, lights, props and shaders for the editor and the game.
## Preview nodes have no owner. They are never packed back into starbrook.tscn.
extends Node3D

const Clock = preload("res://system/day_cycle.gd")
const Lighting = preload("res://system/lighting.gd")
const Rig = preload("res://system/camera_rig.gd")
const Resident = preload("res://actors/resident.gd")
const Props = preload("res://map/ornaments.gd")
const Nav = preload("res://map/walkways.gd")

## 默认使用经典配色与滤镜。开启后使用 Blender 材质和 AgX 对照，两者共用投影。
@export var blender_lighting := false:
	set(value):
		blender_lighting=value
		refresh_preview()

@export_group("编辑器预览")
## 选中 Camera 并打开预览即可查看。只影响编辑器，游戏仍从夜市开始。
@export_enum("原稿全景", "夜市跟随", "西桥门", "灯石桥", "水岸灯台", "星纹夜市", "双段石阶", "琴手街", "站钟前庭", "听车步道", "水车磨坊", "两岸全景")
var preview_camera := 0:
	set(value):
		preview_camera=value
		refresh_preview()
## 拖动查看昼夜。19.5 表示 19:30。
@export_range(0.,24.,.05) var preview_hour := 19.5:
	set(value):
		preview_hour=value
		refresh_preview()
## 调整演出时刻，查看列车、水车、火光和河面，无需运行游戏。
@export_range(0.,28.,.01,"suffix:s") var preview_seconds := 13.5:
	set(value):
		preview_seconds=value
		refresh_preview()
@export_enum("跟随机位", "开启", "关闭") var preview_dof := 0:
	set(value):
		preview_dof=value
		refresh_preview()
@export_enum("跟随机位", "开启", "关闭") var preview_mist := 0:
	set(value):
		preview_mist=value
		refresh_preview()

@onready var town:Node3D = $Town
@onready var camera:Rig = $Camera

var actors:Array[Resident] = []
var player:Resident
var clock := Clock.new()
var lights:Lighting
var props:Props
var shared_platform:=false

func _ready() -> void:
	camera.source_view=town.get_meta("blender").camera
	lights=Lighting.new()
	add_child(lights)
	lights.build(town,camera,blender_lighting)
	player=Resident.new()
	add_child(player)
	player.build("hilbert",Nav.SPAWN,true)
	actors.append(player)
	for row in Resident.CROWD:
		if not row[0] in Resident.Cast.GUESTS or row[0] in Resident.Cast.PLAYERS:
			push_error("Invalid NPC: "+row[0])
			continue
		var npc:=Resident.new()
		add_child(npc)
		npc.build(row[0],row[1])
		actors.append(npc)
	props=Props.new()
	props.name="RiverAndClock"
	add_child(props)
	props.build(town)
	if Engine.is_editor_hint(): show_preview()

func refresh_preview() -> void:
	if Engine.is_editor_hint() and is_node_ready():
		show_preview()

func show_preview() -> void:
	var id:String=Rig.PREVIEW[preview_camera]
	var foot:Vector3=Nav.SPAWN
	player.frame=3
	if id=="follow":
		camera.follow(foot,0.,true)
	else:
		camera.pose(id)
		if id!="blender":
			foot=Rig.SHOTS[id][0]
			player.frame=Rig.SHOTS[id][4]
	clock.seek(preview_hour)
	lights.set_source(blender_lighting)
	lights.dof=preview_dof!=2
	lights.mist_enabled=preview_mist!=2
	lights.original_dof=preview_dof==1
	lights.original_mist=preview_mist==1
	draw_frame(foot,preview_seconds)

func draw_frame(foot:Vector3,seconds:float) -> void:
	# During boarding the door must occlude the traveller completely.
	var reveal:=Vector3(0,-50,0) if camera.gallery in ["express","departure"] else foot
	lights.update(clock,seconds,camera,reveal,camera.focus,camera.is_overview())
	player.position=foot
	for actor in actors:
		var stairs:=Nav.stair_pose(Nav.xz(foot)) if actor==player else Vector3.ZERO
		actor.face_camera(camera,lights.night,lights.lit,stairs)
	props.update(seconds,clock.hour,lights.night,shared_platform or (foot.z< -15. and absf(foot.x)<9.))
	if props.reflection:
		props.reflection.sync(camera,lights.night,lights.lit)
		props.river.set_shader_parameter("sun",lights.key.global_basis.z)
		props.river.set_shader_parameter("sky",lights.environment.fog_light_color)
	props.lantern.visible=player.visible
	props.carry(player.hand_position,player.art.global_basis,lights.lit)
