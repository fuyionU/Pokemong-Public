## The town and arena share one 3D viewport. Only change it at startup
## and on confirmation, so moving the cursor never rebuilds render targets.
extends RefCounted

enum {OFF, SMAA, TAA, MSAA_4X}
const IDS:=["off","smaa","taa","msaa_4x"]
const LABELS:=["关闭","SMAA","TAA","MSAA 4×"]
var path:="user://graphics.cfg"
var mode:=TAA
var saved:=true
var config:=ConfigFile.new()

func restore(view:Viewport) -> void:
	var index:=-1
	if config.load(path)==OK:
		index=IDS.find(config.get_value("graphics","antialiasing",""))
	apply(view,index if index>=0 else TAA)

func select(view:Viewport,index:int) -> void:
	apply(view,index)
	if path.is_empty():return
	config.set_value("graphics","antialiasing",IDS[mode])
	saved=config.save(path)==OK

func apply(view:Viewport,index:int) -> void:
	mode=index
	view.use_taa=mode==TAA
	view.screen_space_aa=Viewport.SCREEN_SPACE_AA_SMAA if mode==SMAA else Viewport.SCREEN_SPACE_AA_DISABLED
	view.msaa_3d=Viewport.MSAA_4X if mode==MSAA_4X else Viewport.MSAA_DISABLED
