#!/bin/sh
# Always build in a fresh staging directory. Never overwrite the live game.
set -eu
tool=$(cd "$(dirname "$0")" && pwd -P)
root=$(cd "$tool/../.." && pwd -P)
export PP="$root"
engine=${GODOT:-"$HOME/Downloads/Godot.app/Contents/MacOS/Godot"}
blender=${BLENDER:-"/Applications/Blender.app/Contents/MacOS/Blender"}
if [ ! -x "$engine" ]; then engine=/Applications/Godot.app/Contents/MacOS/Godot; fi
if [ ! -x "$engine" ] || [ ! -x "$blender" ]; then
  echo '请将 GODOT 和 BLENDER 设为本机相应的可执行文件路径。' >&2
  exit 1
fi
mkdir -p "$root/build"
STAGE=$(mktemp -d "$root/build/starbrook.XXXXXXXX")
export STAGE
echo "输出目录 $STAGE"
mkdir -p "$STAGE/godot"
rsync -a --exclude=.godot --exclude=.DS_Store "$root/godot/" "$STAGE/godot/"
if [ "${1:-}" = "--from-models" ]; then
  "$blender" -b --factory-startup -noaudio --python-exit-code 1 -P "$tool/make_town.py"
  scene="$STAGE/Starbrook-Rail.blend"
else
  scene=${1:-"$root/assets/planning/starbrook/Starbrook-Rail.blend"}
fi
"$blender" -b --factory-startup -noaudio --disable-autoexec "$scene" --python-exit-code 1 -P "$tool/export_set.py"
cp "$STAGE"/houses/*.png "$STAGE/godot/art/houses/"
"$engine" --headless --path "$STAGE/godot" --import
"$engine" --headless --path "$STAGE/godot" --script "$tool/pack_set.gd" -- "$STAGE"
"$engine" --headless --path "$STAGE/godot" --script res://tests/verify_set.gd -- "$scene"
"$engine" --headless --path "$STAGE/godot" --script res://tests/verify.gd
"$engine" --headless --path "$STAGE/godot" --script res://tests/verify_lobby.gd
"$engine" --headless --path "$STAGE/godot" --script res://tests/verify_shadows.gd
"$engine" --headless --path "$STAGE/godot" --script res://tests/verify_stairs.gd -- extended
"$engine" --headless --path "$STAGE/godot" --script res://tests/walk_scan.gd
echo "请在 Godot 中检查 $STAGE/godot/project.godot"
