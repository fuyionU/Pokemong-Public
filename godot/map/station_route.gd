## J joins the station route from the current foot position. Use the exact
## authored path at spawn, and find a path around stalls and NPCs elsewhere.
extends RefCounted
const Nav=preload("res://map/walkways.gd")
const CELL:=.2
var grid:AStarGrid2D

func _build() -> void:
	grid=AStarGrid2D.new()
	grid.region=Rect2i(-146,-114,292,206)
	grid.cell_size=Vector2.ONE*CELL
	grid.diagonal_mode=AStarGrid2D.DIAGONAL_MODE_NEVER
	grid.default_compute_heuristic=AStarGrid2D.HEURISTIC_MANHATTAN
	grid.default_estimate_heuristic=AStarGrid2D.HEURISTIC_MANHATTAN
	grid.update()
	for i in range(grid.region.position.x,grid.region.end.x):
		for j in range(grid.region.position.y,grid.region.end.y):
			var cell:=Vector2i(i,j)
			if Nav.floor_at(Vector2(cell)*CELL)==Nav.VOID:grid.set_point_solid(cell)

func _clear(a:Vector2,b:Vector2) -> bool:
	var from:=Nav.support(a)
	var steps:=maxi(1,ceili(a.distance_to(b)/Nav.MAX_SUBSTEP))
	for i in range(1,steps+1):
		var next:=Nav.support(a.lerp(b,float(i)/steps))
		if absf(next.y-from.y)>Nav.RISE:return false
		from=next
	return true

func plan(foot:Vector3) -> Array:
	if foot.is_equal_approx(Nav.SPAWN):return Nav.EXPRESS
	if Nav.can_board(foot):return []
	if not grid:_build()
	var p:=Nav.xz(foot)
	var initial:=Vector2i((p/CELL).round())
	var dest:=Vector2i((Nav.PLATFORM/CELL).round())
	var points:=PackedVector2Array()
	for offset in [Vector2i.ZERO,Vector2i.UP,Vector2i.RIGHT,Vector2i.DOWN,Vector2i.LEFT]:
		var cell:Vector2i=initial+offset
		if grid.is_point_solid(cell) or not _clear(p,Vector2(cell)*CELL):continue
		points=grid.get_point_path(cell,dest)
		if not points.is_empty():break
	if points.is_empty():return []
	points.append(Nav.PLATFORM)
	# Remove the grid's zigzags, but never shortcut a stair or corner.
	var result:=[p]
	var first:=0
	while first<points.size():
		var last:=first
		var limit:=points.size()
		while limit-last>1:
			var mid:=(limit+last)>>1
			if _clear(p,points[mid]):last=mid
			else:limit=mid
		p=points[last]
		result.append(p)
		first=last+1
	return result
