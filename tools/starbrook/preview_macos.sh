#!/bin/sh
# Local internal preview. Uses the installed Godot executable + an exported PCK.
# Neither the installed .app nor the previous preview is modified.
set -eu
tool=$(cd "$(dirname "$0")" && pwd -P)
root=$(cd "$tool/../.." && pwd -P)
engine=
for candidate in "${GODOT:-}" "/Applications/Godot.app/Contents/MacOS/Godot" "$HOME/Applications/Godot.app/Contents/MacOS/Godot" "$HOME/Downloads/Godot.app/Contents/MacOS/Godot"; do
  if [ -x "$candidate" ] && [ -f "$candidate" ]; then engine=$candidate; break; fi
done
if [ -z "$engine" ]; then echo "请设置 GODOT 指向 Godot 4.8 的可执行文件。" >&2; exit 1; fi
if [ ! -f "$root/build/StarIsles.jar" ]; then sh "$root/build.sh"; fi
mkdir -p "$root/build"
out=$(mktemp -d "$root/build/starbrook-app.XXXXXXXX")
echo "输出目录 $out"
app="$out/Pokémong.app"
contents="$app/Contents"
res="$contents/Resources"
mkdir -p "$contents/MacOS" "$res" "$out/godot" "$out/Starbrook.iconset"
rsync -a --exclude=.godot --exclude=.DS_Store "$root/godot/" "$out/godot/"
"$engine" --headless --path "$out/godot" --import
"$engine" --headless --path "$out/godot" --script res://tests/verify.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_lobby.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_menu.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_set.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_train.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_boarding.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_shadows.gd
"$engine" --headless --path "$out/godot" --script res://tests/verify_stairs.gd -- extended
"$engine" --headless --path "$out/godot" --script res://tests/walk_scan.gd
"$engine" --headless --path "$out/godot" --export-pack "Starbrook macOS" "$res/Starbrook.pck"
"$engine" --headless --path "$out/godot" --script "$tool/app_assets.gd" -- "$out"
cp "$out/Starbrook.icns" "$res/Starbrook.icns"
cp "$tool/Info.plist" "$contents/Info.plist"
cp "$out/Godot.txt" "$out/godot/README.md" "$out/godot/art/sources.json" "$res/"
cp -R "$out/godot/art/fonts/LICENSES" "$out/godot/art/fonts/OFL.txt" "$res/"
cp "$out/godot/arena/sources.json" "$res/arena-sources.json"
cp "$root/build/StarIsles.jar" "$res/"
cp "$root/tools/audio/README.md" "$res/Audio.md"
if [ -f "$root/assets/audio/sources.csv" ]; then cp "$root/assets/audio/sources.csv" "$res/audio-sources.csv"; fi
cp "$engine" "$contents/MacOS/Starbrook"
plutil -lint "$contents/Info.plist"
codesign --force --sign - "$app"
codesign --verify --strict "$app"
# Check the auto-detected resource pack without a project path or .godot cache.
cd "$out"
"$contents/MacOS/Starbrook" --headless --quit-after 3 --verbose > "$out/startup.log" 2>&1
grep -q 'res://title.tscn' "$out/startup.log"
if grep -Eq 'SCRIPT ERROR:|ERROR:' "$out/startup.log"; then
  cat "$out/startup.log" >&2
  exit 1
fi
"$contents/MacOS/Starbrook" --headless --max-fps 60 --script "$out/godot/tests/verify_express.gd"
echo "本机预览 $app"
