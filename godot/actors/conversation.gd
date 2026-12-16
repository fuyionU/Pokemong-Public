## The journal counts guests across the trip. Only the trainer who had a
## conversation can pick it up again after a trip back to the title screen.
extends RefCounted
const Cast = preload("res://actors/cast.gd")
const Stories = preload("res://actors/stories.gd").STORIES

var speech:=preload("res://system/typewriter.gd").new()
var guest := ""
var line := ""
var options:Array = []
var selected := 0
var _greeting := false
var _topic := -1
var _trainer := ""
var _memory := {}
signal changed

func begin(id:String, trainer:String) -> void:
	if not guest.is_empty() or id not in Cast.GUESTS or trainer not in Cast.PLAYERS: return
	guest=id
	_trainer=trainer
	var story:Dictionary=Stories[id][trainer]
	var visits:Dictionary=_memory.get(id,{})
	var pending:Dictionary=visits.get(trainer,{})
	var returning:=visits.has(trainer)
	line=story.again if returning else story.hello
	_greeting=not returning and story.has("greetings")
	if _greeting:
		options=story.greetings.keys()
	else:
		options=[]
		for topic in story.topics:
			options.append(topic.reopen if returning else topic.ask)
	if not pending.is_empty():
		# Only the topic just discussed changes into a short follow-up.
		line=pending.outcome.later
		options[pending.slot]=pending.outcome.reply
	speech.start(line)
	selected=0

func advance() -> void:
	if options.is_empty():
		finish()
		return
	var story:Dictionary=Stories[guest][_trainer]
	var topics:Array=story.topics
	var pending:Dictionary=_memory.get(guest,{}).get(_trainer,{})
	if _greeting:
		line=story.greetings[options[selected]]
		options=[]
		for topic in topics: options.append(topic.ask)
		_greeting=false
	elif _topic>=0:
		var outcome:Dictionary=topics[_topic].replies[options[selected]]
		line=outcome.line
		if not _memory.has(guest): _memory[guest]={}
		_memory[guest][_trainer]={"slot":_topic,"reply":selected,"outcome":outcome}
		changed.emit()
		options=[]
	elif selected==pending.get("slot",-1):
		line=pending.outcome.end
		_memory[guest][_trainer]={}
		changed.emit()
		options=[]
	else:
		_topic=selected
		line=topics[_topic].line
		options=topics[_topic].replies.keys()
	speech.start(line)
	selected=0

func finish() -> void:
	guest=""
	line=""
	options=[]
	speech.start(line)
	selected=0
	_greeting=false
	_topic=-1
	_trainer=""

func visited(id:String)->bool:
	return _memory.has(id)

# Store topic and reply indices only. The current story supplies the actual text.
func snapshot() -> Dictionary:
	var records:={}
	for npc in _memory:
		records[npc]={}
		for trainer in _memory[npc]:
			var visit:Dictionary=_memory[npc][trainer]
			records[npc][trainer]=[] if visit.is_empty() else [visit.slot,visit.reply]
	return records

func restore(records:Dictionary) -> bool:
	var restored:={}
	for npc in records:
		if npc not in Cast.GUESTS or not records[npc] is Dictionary or records[npc].is_empty():return false
		restored[npc]={}
		for trainer in records[npc]:
			var visit=records[npc][trainer]
			if trainer not in Cast.PLAYERS or not visit is Array:return false
			restored[npc][trainer]={}
			if visit.is_empty():continue
			if visit.size()!=2:return false
			for v in visit:
				if typeof(v) not in [TYPE_INT,TYPE_FLOAT] or v<0 or v>100 or v!=int(v):return false
			var topics:Array=Stories[npc][trainer].topics
			var slot:=int(visit[0])
			var reply:=int(visit[1])
			if slot>=topics.size() or reply>=topics[slot].replies.size():return false
			restored[npc][trainer]={"slot":slot,"reply":reply,"outcome":topics[slot].replies.values()[reply]}
	_memory=restored
	return true
