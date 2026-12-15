## Regenerate the bread and drink geometry offline. No swept surfaces are
## tessellated during the title screen or when the player picks a trainer.
extends SceneTree
func _initialize():
	var mesh=preload("res://map/bakes.gd").new().bake()
	print(mesh.surface_get_array_len(0)," vertices; ",mesh.surface_get_array_index_len(0)/3," triangles")
	var err:=ResourceSaver.save(mesh,"res://map/bakery_goods.res",ResourceSaver.FLAG_COMPRESS)
	quit(0 if err==OK else 1)
