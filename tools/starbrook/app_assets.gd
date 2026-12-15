## Build the local app icon and include notices from the engine we embed.
extends SceneTree

func _initialize() -> void:
	var dest:=OS.get_cmdline_user_args()[0]
	var icon:=FileAccess.get_file_as_string("res://art/starbrook.svg")
	var chunks:={16:["ic04","ic11"],32:["ic05","ic12"],128:["ic07","ic13"],256:["ic08","ic14"],512:["ic09","ic10"]}
	var icns:=FileAccess.open(dest.path_join("Starbrook.icns"),FileAccess.WRITE)
	if not icns:
		quit(FileAccess.get_open_error())
		return
	icns.big_endian=true
	icns.store_buffer("icns".to_ascii_buffer())
	icns.store_32(0)
	for n in chunks:
		for scale in [1,2]:
			var file:="icon_%dx%d%s.png"%[n,n,"@2x" if scale==2 else ""]
			var image:=Image.new()
			var side:int=n*scale
			# Keep the 16-cell grid exact. Large Finder sizes have room for
			# a white margin of 1/16 per edge while still using whole pixels.
			var pad:int=side/16 if side>=128 else 0
			var error:=image.load_svg_from_string(icon,(side-2*pad)/256.)
			if error==OK and pad>0:
				var tile:=Image.create(side,side,false,image.get_format())
				tile.fill(Color.WHITE)
				tile.blit_rect(image,Rect2i(Vector2i.ZERO,image.get_size()),Vector2i(pad,pad))
				image=tile
			if error==OK: error=image.save_png(dest.path_join("Starbrook.iconset/"+file))
			if error!=OK:
				push_error("Icon generation failed: "+file)
				quit(error)
				return
			var payload:=small_argb(image) if n<=32 and scale==1 else image.save_png_to_buffer()
			icns.store_buffer(chunks[n][scale-1].to_ascii_buffer())
			icns.store_32(payload.size()+8)
			icns.store_buffer(payload)
	var length:=icns.get_position()
	icns.seek(4)
	icns.store_32(length)
	icns.close()
	var notices:=FileAccess.open(dest.path_join("Godot.txt"),FileAccess.WRITE)
	if not notices:
		quit(FileAccess.get_open_error())
		return
	notices.store_line("Godot Engine "+Engine.get_version_info().string+"\n")
	notices.store_line(Engine.get_license_text())
	for module in Engine.get_copyright_info():
		notices.store_line("\n"+module.name)
		for part in module.parts:
			notices.store_line("Files: "+", ".join(part.files))
			for value in part.copyright: notices.store_line("Copyright "+value)
			notices.store_line("License: "+part.license)
	var licenses:=Engine.get_license_info()
	for license in licenses:
		notices.store_line("\n"+license+"\n"+licenses[license])
	notices.close()
	quit()

# The ic04 and ic05 chunks use planar ARGB. Literal runs preserve the
# final white pixels that iconutil drops when encoding the last blue run.
func small_argb(image:Image) -> PackedByteArray:
	image.convert(Image.FORMAT_RGBA8)
	var rgba:=image.get_data()
	var bytes:="ARGB".to_ascii_buffer()
	for channel in [3,0,1,2]:
		for i in range(channel,rgba.size(),4):
			if i%512<4: bytes.append(127) # 128 literal samples per packet.
			bytes.append(rgba[i])
	bytes.append(0) # Trailing guard for decoders that stop one byte early.
	return bytes
