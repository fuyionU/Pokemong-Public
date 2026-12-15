## Flood-fill independent of the authored waypoints, including all six NPCs.
extends SceneTree
const Nav=preload("res://map/walkways.gd")
const Actor=preload("res://actors/resident.gd")
const CELL:=.2
func _initialize():
	var walkable:Dictionary={}
	for ix in range(-146,146):
		for iz in range(-114,92):
			var c:=Vector2i(ix,iz)
			var h:=Nav.floor_at(Vector2(c)*CELL)
			if h!=Nav.VOID:walkable[c]=h
	var total:=walkable.size()
	var first:=Vector2i(-115,60)
	var queue:Array[Vector2i]=[first]
	var visited:Dictionary={first:true}
	var i:=0
	var near:Dictionary={}
	var boarded:=false
	while i<queue.size():
		var cell:=queue[i]
		var h:float=walkable[cell]
		var p:=Vector3(cell.x*CELL,h,cell.y*CELL)
		if Nav.can_board(p):boarded=true
		for row in Actor.CROWD:
			if not near.has(row[0]) and Nav.sightline(p,row[1]):near[row[0]]=p
		for direction in [Vector2i.UP,Vector2i.RIGHT,Vector2i.DOWN,Vector2i.LEFT]:
			var other:Vector2i=cell+direction
			if not walkable.has(other) or visited.has(other):continue
			if absf(walkable[other]-h)>Nav.RISE:continue
			if Nav.xz(Nav.slide(p,Vector2(direction)*CELL)).distance_to(Vector2(other)*CELL)>.001:continue
			queue.append(other)
			visited[other]=true
		i+=1
	var isolated:=[]
	for c in walkable:
		if not visited.has(c):isolated.append(Vector2(c)*CELL)
	print("Reachable cells ",queue.size(),"/",total," at 20 cm spacing. Isolated: ",isolated.size()," ",isolated.slice(0,6))
	if isolated:
		var summary:Dictionary={}
		for p in isolated:
			var x:=snappedf(p.x,.1)
			if not summary.has(x):summary[x]=[p.y,p.y,0]
			summary[x][0]=minf(summary[x][0],p.y)
			summary[x][1]=maxf(summary[x][1],p.y)
			summary[x][2]+=1
		print("Isolated town slices X:[south_min,south_max,count] ",summary)
	print("Reachable contacts ",near)
	quit(0 if boarded and near.size()==Actor.CROWD.size() and isolated.is_empty() else 1)
