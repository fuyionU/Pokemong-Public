## One reveal per utterance. Keep the complete line for layout and the story.
extends RefCounted

const LETTER_TIME:=1.0/32.0
const FAST_FACTOR:=4.0

var text:=""
var _cursor:=0
var _elapsed:=0.0
var reading:bool:
	get:return _cursor<text.length()
var visible_text:String:
	get:return text.left(_cursor) if reading else text

func start(value:String) -> void:
	text=value
	_cursor=mini(1,text.length())
	_elapsed=0.0

func tick(delta:float,fast:bool) -> void:
	if not reading:return
	_elapsed+=delta*(FAST_FACTOR if fast else 1.0)
	while reading:
		var duration:=LETTER_TIME
		match text[_cursor-1]:
			"、","，","：":duration+=.04
			"。","！","？","…":duration+=.08
		if _elapsed<duration:break
		_elapsed-=duration
		# Line breaks consume no extra beat.
		if text[_cursor]=="\n":_cursor+=1
		_cursor=mini(_cursor+1,text.length())

## True means the input was consumed by this line, never by its choices.
func reveal() -> bool:
	if not reading:return false
	_cursor=text.length()
	return true
