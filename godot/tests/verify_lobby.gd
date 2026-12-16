## Exercise actual scene input, every player/guest pair, all conversation
## branches and the pixel font used by the HUD. No network or saves.
extends SceneTree

const Game = preload("res://main.gd")
const Scene = preload("res://starbrook.tscn")
const Desk = preload("res://arena/reception.gd")
const Cast = preload("res://actors/cast.gd")
const Nav = preload("res://map/walkways.gd")
const FontFace = preload("res://system/interface.gd").PIXELS
const CONTACTS := {
	"professor_juniper":Vector2(-23.,12.), "cilan":Vector2(-19.4,11.4),
	"elesa":Vector2(-11.2,-7.4), "clay":Vector2(11.8,13.8),
	"skyla":Vector2(-11.2,-16.4), "alder":Vector2(19.2,-5.4)
}

var game:Game
var checks:=0
var errors:=0
var paths:=0
var continuations:=0
var openings:Dictionary={}
var leads:=0
var invitations:=0
var endings:Dictionary={}
var glyphs:Dictionary={}
var turns:=0

func _initialize() -> void:
	call_deferred("run")

func check(ok:bool, message:String) -> void:
	checks+=1
	if not ok:
		if errors<10: push_error(message)
		errors+=1

func tap(key:Key) -> void:
	var event:=InputEventKey.new()
	event.keycode=key
	event.pressed=true
	root.push_input(event,true)

func click(point:Vector2) -> void:
	var event:=InputEventMouseButton.new()
	event.button_index=MOUSE_BUTTON_LEFT
	event.pressed=true
	event.position=point
	root.push_input(event,true)

func text_fits(value:String, size:int, width:int) -> void:
	var lines:=value.split("\n")
	check(not value.is_empty() and not "{" in value and lines.size()<=2,"bad text "+value)
	for line in lines:
		check(FontFace.get_string_size(line,HORIZONTAL_ALIGNMENT_LEFT,-1,size).x<=width,"overflow: "+line)
		for c in line:
			if glyphs.has(c): continue
			glyphs[c]=true
			check(FontFace.has_char(c.unicode_at(0)),"missing glyph "+c)

func check_typing() -> void:
	var speech:=preload("res://system/typewriter.gd").new()
	speech.start("甲乙，丙\n丁戊己庚辛")
	check(speech.visible_text=="甲","first glyph appears immediately")
	speech.tick(speech.LETTER_TIME,false)
	check(speech.visible_text=="甲乙","one glyph per normal step")
	speech.tick(speech.LETTER_TIME*2,false)
	check(speech.visible_text=="甲乙，","comma pause")
	speech.tick(.05,false)
	check(speech.visible_text=="甲乙，丙","resume after punctuation")
	speech.tick(speech.LETTER_TIME,false)
	check(speech.visible_text=="甲乙，丙\n丁","no blank tick at a line break")
	speech.tick(1.,false)
	check(not speech.reading and speech.visible_text==speech.text,"natural completion")
	speech.start("甲乙丙丁戊己庚辛")
	speech.tick(speech.LETTER_TIME,true)
	check(speech.visible_text=="甲乙丙丁戊","four times speed")
	speech.start("甲乙丙丁戊己庚辛")
	for i in 8:speech.tick(speech.LETTER_TIME*.5,false)
	check(speech.visible_text=="甲乙丙丁戊","frame rate independent reveal")
	check(speech.reveal() and not speech.reveal(),"skip once")
	speech.start("")
	check(not speech.reading and speech.visible_text=="","empty line")
	text_fits("E  结束交谈",24,264)

func read_line() -> void:
	var hud:=game.hud
	var chat:=hud.chat
	var line:=chat.line
	var options:=chat.options.duplicate()
	check(chat.speech.reading and chat.speech.visible_text==line.left(1),"restart at first character")
	var focus:=0 if options.is_empty() else 1
	tap(KEY_RIGHT)
	check(chat.selected==focus and chat.speech.reading,"navigate while typing without advancing")
	tap(KEY_LEFT)
	var clicked_second:=turns%5==4 and not options.is_empty()
	match turns%5:
		0:tap(KEY_E)
		1:tap(KEY_SPACE)
		2:tap(KEY_ENTER)
		3:click(hud.DIALOGUE.get_center())
		4:click(hud.response_rect(1).get_center())
	turns+=1
	check(not chat.speech.reading and chat.speech.visible_text==line,"reveal without advancing")
	check(chat.line==line and chat.options==options and chat.selected==int(clicked_second),"reveal preserves choices and focuses clicked answer")
	if clicked_second:tap(KEY_LEFT)

func inspect_turn(guest:String, count:int) -> void:
	var hud:=game.hud
	check(hud.speaker==Cast.GUESTS[guest] and hud.contact.key==guest,"wrong speaker "+guest)
	check(hud.chat.options.size()==count and hud.chat.selected==0,"option count or focus")
	read_line()
	text_fits(hud.chat.line,24,772)
	for reply in hud.chat.options:
		check(not "\n" in reply,"single-line option")
		text_fits(reply,24,268)
	if count==2: check(hud.chat.options[0]!=hud.chat.options[1],"different choices")

func visit(guest:String) -> void:
	game.foot=Nav.support(CONTACTS[guest])
	game.camera.follow(game.foot,0.,true)
	game.update_scene()
	var hud:=game.hud
	check(hud.nearby==Cast.GUESTS[guest],"actual contact "+guest)
	click(hud.prompt_rect().get_center())
	inspect_turn(guest,2)
	var first:=hud.chat.line
	check(game.player.nameplate in first,"greeting uses chosen name")
	var normalized:=first.replace(game.player.nameplate,"")
	check(not openings.has(normalized),"trainer-specific opening "+guest)
	openings[normalized]=true
	check(not hud.chat.visited(guest),"first visit")
	var initial:=hud.chat.options.duplicate()
	var npc_leads:=guest not in ["cilan","elesa"]
	if guest=="elesa" and game.player.key=="bianca":
		check("爸爸" not in first and "爸爸" in initial[1],"Bianca chooses whether to bring up her father")
	var foot:=game.foot
	tap(KEY_G)
	game.simulate(.1,Vector2.RIGHT)
	check(game.foot==foot and game.waypoint<0,"conversation blocks movement")
	tap(KEY_E)
	tap(KEY_ESCAPE)
	check(hud.speaker=="" and hud.chat.options.is_empty(),"cancel")
	tap(KEY_E)
	check(first==hud.chat.line and not hud.chat.visited(guest),"cancelling leaves no memory")
	check(hud.chat.options==initial,"greeting options restored")
	click(hud.response_rect(1).get_center())
	check(hud.chat.selected==1 and hud.chat.speech.visible_text==first,"first click reveals and focuses second answer")
	click(hud.response_rect(1).get_center())
	check(hud.chat.line!=first and hud.chat.speech.reading,"second click enters the branch")
	tap(KEY_ESCAPE)
	tap(KEY_E)
	game.simulate(.1)
	var normal:=hud.chat.speech.visible_text.length()
	check(normal>1 and normal<first.length(),"town ticks while speaking")
	tap(KEY_ESCAPE)
	check(not hud.chat.speech.reading and hud.speaker=="","cancel during reveal")
	tap(KEY_E)
	game.simulate(.1,Vector2.ZERO,true)
	check(hud.chat.speech.visible_text.length()>normal,"Shift speeds up town speech")
	if hud.chat.speech.reading:tap(KEY_E)
	# A greeting is reversible. Both replies should get their own response.
	if npc_leads:
		var lead_lines:Dictionary={}
		for i in 2:
			click(hud.response_rect(i).get_center())
			inspect_turn(guest,2)
			check(hud.chat.options!=initial and not hud.chat.visited(guest),"small talk before the main topic")
			if guest=="alder" and game.player.key=="cheren":
				check("5号道路" in hud.chat.line,"Alder brings up Cheren's history")
			lead_lines[hud.chat.line]=true
			leads+=1
			tap(KEY_ESCAPE)
			tap(KEY_E)
			check(hud.chat.line==first and hud.chat.options==initial,"restart without recording a greeting")
			read_line()
		check(lead_lines.size()==2,"distinct responses to both greetings")
	else:
		invitations+=1
	var outcomes:Dictionary={}
	var greetings:Dictionary={}
	for topic in 2:
		for reply in 2:
			if topic==0 and reply==0 and npc_leads:
				tap(KEY_E)
				inspect_turn(guest,2)
			if topic==1: tap(KEY_RIGHT)
			tap(KEY_ENTER)
			inspect_turn(guest,2)
			if guest=="elesa" and game.player.key=="bianca" and topic==1:
				check("雷文市" in hud.chat.line and "爸爸" in hud.chat.line,"Elesa recalls Bianca's father")
			if guest=="alder" and game.player.key=="cheren" and topic==0:
				check("黑连" in hud.chat.line,"Alder recalls the question")
			click(hud.response_rect(reply).get_center())
			inspect_turn(guest,0)
			outcomes[hud.chat.line]=true
			tap(KEY_SPACE)
			check(hud.speaker=="" and hud.chat.line.is_empty(),"finish")
			tap(KEY_E)
			inspect_turn(guest,2)
			check(hud.chat.line!=first,"revisit remembers response")
			greetings[hud.chat.line]=true
			paths+=1
			var callback:=hud.chat.line
			var choices:=hud.chat.options.duplicate()
			# Switching topics and backing out must preserve the pending line.
			click(hud.response_rect(1-topic).get_center())
			inspect_turn(guest,2)
			tap(KEY_ESCAPE)
			tap(KEY_E)
			check(hud.chat.line==callback and hud.chat.options==choices,"cancel preserves follow-up")
			read_line()
			if topic: tap(KEY_RIGHT)
			tap(KEY_ENTER)
			inspect_turn(guest,0)
			check(not endings.has(hud.chat.line),"distinct follow-up ending "+guest)
			endings[hud.chat.line]=true
			continuations+=1
			tap(KEY_E)
			tap(KEY_E)
			inspect_turn(guest,2)
			check(hud.chat.visited(guest) and hud.chat.line!=callback and hud.chat.line!=first,"follow-up consumed")
			check(hud.chat.options[topic]!=choices[topic] and hud.chat.options[1-topic]==choices[1-topic],"both topics available again")
	check(outcomes.size()==4 and greetings.size()==4,"distinct replies and callbacks for "+guest)
	click(hud.EXIT_CHAT.get_center())
	check(hud.contact==null and hud.speaker=="","mouse exit")

func check_trainer_memory() -> void:
	# Same scene, as when returning to the title and selecting another trainer.
	var chat:=preload("res://actors/conversation.gd").new()
	var callbacks:Dictionary={}
	for trainer in Cast.PLAYERS:
		chat.begin("elesa",trainer)
		check(Cast.PLAYERS[trainer] in chat.line,"fresh conversation after trainer change")
		chat.advance()
		chat.advance()
		chat.finish()
		chat.begin("elesa",trainer)
		callbacks[trainer]=chat.line
		chat.finish()
	for trainer in Cast.PLAYERS:
		chat.begin("elesa",trainer)
		check(chat.line==callbacks[trainer],"recover trainer's own branch")
		chat.selected=1
		chat.advance()
		check(chat.options.size()==2,"other topic available")
		chat.advance()
		chat.finish()
		chat.begin("elesa",trainer)
		check(chat.line!=callbacks[trainer],"new completed topic replaces prior callback")
		chat.selected=1
		chat.advance()
		check(chat.options.is_empty(),"follow-up now on second topic")
		chat.finish()

func check_lantern(sheet:Texture2D) -> void:
	var player:=game.player
	var lamp:=game.stage.props.lantern
	var glow:=game.lights.carried
	var bounds:=lamp.get_aabb()
	var image:=sheet.get_image()
	if image.is_compressed(): image.decompress()
	var icon:=game.stage.props.lamp_paint.albedo_texture.get_image()
	var bar:=game.stage.props.Lantern.GRIP_ROW
	check(bounds.size.y*lamp.scale.y<.31,"hand-sized lantern")
	check(icon.get_pixel(0,bar).a>.5 and icon.get_pixel(6,bar).a>.5 and
		icon.get_pixel(3,bar).r>icon.get_pixel(0,bar).r,"fingers over the handle")
	var poses:Array[Vector2]=[]
	for frame in 12:
		player.frame=frame
		player.stride=[0.,.25,.75][frame%3]
		game.update_scene()
		var label:="%s frame %d" % [player.key,frame]
		var grip:Vector2=player.paint.get_shader_parameter("grip_px")
		poses.append(grip)
		# Profiles borrow the cuff from the standing front view.
		var source:Vector2=grip if frame<6 else player.paint.get_shader_parameter("front_grip")
		var x:=(frame if frame<6 else 3)*32+floori(source.x-.5)
		var skin:=image.get_pixel(x,int(source.y))
		check(skin.a>.48 and skin.r>.75 and skin.r>skin.g,"palm pixel "+label)
		var palm:=player.art.to_global(Vector3(grip.x-16.,16.-grip.y,0.)*player.UNIT)
		# Measure the actual centre of the painted bar on the quad.
		var bar_y:=bounds.end.y-bounds.size.y*(bar+.5)/icon.get_height()
		var handle:=lamp.to_global(Vector3.UP*bar_y)
		var error:=game.camera.unproject_position(palm).distance_to(game.camera.unproject_position(handle))
		check(error<.1,"handle projection "+label)
		check(lamp.is_visible_in_tree() and glow.is_visible_in_tree() and
			glow.global_position.is_equal_approx(lamp.global_position),"lit lantern "+label)
	# In the side sheets the free hand travels backwards on pose 1,
	# forwards on pose 2. The carrying arm must oppose it in both views.
	for base in [6,9]:
		var facing:float=-1. if base==6 else 1.
		check((poses[base+1].x-poses[base].x)*facing>=1. and
			(poses[base+2].x-poses[base].x)*facing<=-1.,"counter-swing "+player.key)
	player.walk(0.,Vector2.DOWN)
	tap(KEY_L)
	game.update_scene()
	check(lamp.is_visible_in_tree() and not glow.visible,"unlit lantern in hand")
	tap(KEY_L)
	game.update_scene()

func run() -> void:
	check_typing()
	check(Cast.PLAYERS.values()==["斗也","斗子","黑连","白露"],"four fixed Chinese names")
	for i in Cast.PLAYERS.size():
		game=Scene.instantiate()
		game.capturing=true
		root.add_child(game)
		var hud:=game.hud
		var id:String=Cast.PLAYERS.keys()[i]
		var desk:=game.journey.desk
		desk.history_path=""
		for page in [Desk.SURPRISE,Desk.EXPLAIN,Desk.INVITE,Desk.TALK]:
			desk.page=page
			var speech:=desk.dialogue(id)
			text_fits(speech,24,772)
			if page in [Desk.SURPRISE,Desk.EXPLAIN]:
				check(speech.count("\n")==1 and desk.count()==1,"two spoken lines and only Continue")
			if page==Desk.SURPRISE:check("小菊儿" in speech and "怎么" in speech,"trainer asks why")
			if page==Desk.EXPLAIN:check("海报" in speech,"Elesa explains her appearance")
			if page==Desk.INVITE:check(speech.ends_with("要来竞技吗？"),"invitation")
			if page==Desk.TALK:check(speech=="嗨，%s。欢迎来星弧。你准备好了吗？"%Cast.PLAYERS[id],"exact repeat greeting")
		desk.page=Desk.FLOOR
		tap(KEY_G)
		tap(KEY_F)
		tap(KEY_ESCAPE)
		game.simulate(.2,Vector2.UP,true)
		check(hud.choosing and not game.player.visible and game.foot==Nav.SPAWN and game.seconds==0.,"entry gate")
		check(not game.stage.props.lantern.is_visible_in_tree() and not game.lights.carried.is_visible_in_tree(),"hidden until selection")
		check(hud.portraits[i].resource_path=="res://art/cast/"+id+".png","portrait matches id")
		if i%2==0:
			tap(KEY_1+i)
		else:
			click(hud.card_rect(i).get_center())
		check(hud.selection==i and hud.CONFIRM_LABEL=="Press Enter","selection and fixed prompt")
		text_fits(hud.CONFIRM_LABEL,hud.CONFIRM_SIZE,int(hud.CONFIRM.size.x)-20)
		click(Vector2(hud.CONFIRM.position.x-10,hud.CONFIRM.get_center().y))
		check(hud.choosing and hud.selection==i,"click outside button must not confirm")
		if i%2==0:
			tap(KEY_ENTER)
		else:
			click(hud.CONFIRM.get_center())
		check(not hud.choosing and game.player.visible and game.player.key==id,"entry "+id)
		check(game.player.nameplate==Cast.PLAYERS[id] and hud.trainer==id,"immutable name")
		var sheet:Texture2D=game.player.paint.get_shader_parameter("sheet")
		check(sheet.resource_path=="res://art/cast/"+id+"_sheet.png" and sheet.get_width()>=12*32,"walk sheet")
		check(game.player.paint.get_shader_parameter("hero")==1.,"lantern")
		check_lantern(sheet)
		var seen:Dictionary={}
		for npc in game.actors:
			if npc==game.player: continue
			check(npc.key in Cast.GUESTS and npc.key not in Cast.PLAYERS and npc.nameplate not in Cast.PLAYERS.values(),"reserved identity")
			check(npc.nameplate==Cast.GUESTS[npc.key] and not seen.has(npc.key),"named NPC")
			var art:Texture2D=npc.paint.get_shader_parameter("sheet")
			check(art.resource_path=="res://art/cast/"+npc.key+"_sheet.png","NPC sheet")
			if npc.key=="cilan": check(art.get_width()==9*32 and npc.front_frame==2,"green-haired Cilan")
			seen[npc.key]=true
			visit(npc.key)
		check(seen.size()==CONTACTS.size() and seen.size()==Cast.GUESTS.size(),"six unique guests")
		hud.chat.begin("hilbert",id)
		hud.chat.begin("hilda_cycling",id)
		check(hud.speaker=="","no player or alternate pose as guest")
		tap(KEY_R)
		tap(KEY_1)
		game.enter_lobby()
		check(hud.trainer==id and game.player.key==id and game.clock.phase==0,"no in-lobby reselection")
		game.free()
	check_trainer_memory()
	check(paths==96 and continuations==paths,"all player/guest conversations")
	check(leads==32 and invitations==8,"both styles of opening")
	print("OPENINGS ",leads," NPC replies, ",invitations," player-led pairs")
	print("TYPING ",turns," utterances")
	print("LOBBY ",paths," paths, ",continuations," follow-ups, ",checks," checks, ",errors," failures")
	quit(1 if errors else 0)
