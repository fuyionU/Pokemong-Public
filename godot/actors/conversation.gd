## One scene owns the conversation and each guest's last completed exchange.
extends RefCounted
const Cast = preload("res://actors/cast.gd")
const Stories = preload("res://actors/stories.gd").STORIES

var guest := ""
var line := ""
var options:Array = []
var selected := 0
var _topic := ""
var _trainer := ""
var _memory := {}

func begin(id:String, trainer:String) -> void:
	if not guest.is_empty() or id not in Cast.GUESTS or trainer not in Cast.PLAYERS: return
	guest=id
	_trainer=trainer
	var story:Dictionary=Stories[id]
	var opening:String=_memory.get(id,story.get(trainer,story.hello))
	line=opening.replace("{名字}",Cast.PLAYERS[trainer])
	options=story.topics.keys()
	selected=0

func advance() -> void:
	if options.is_empty():
		finish()
		return
	var reply:String=options[selected]
	var topics:Dictionary=Stories[guest].topics
	if _topic.is_empty():
		_topic=reply
		line=topics[_topic].get(_trainer,topics[_topic].line)
		options=topics[_topic].replies.keys()
	else:
		var outcome:Array=topics[_topic].replies[reply]
		line=outcome[0]
		_memory[guest]=outcome[1]
		options=[]
	selected=0

func finish() -> void:
	guest=""
	line=""
	options=[]
	selected=0
	_topic=""
	_trainer=""

func visited(id:String)->bool:
	return _memory.has(id)
