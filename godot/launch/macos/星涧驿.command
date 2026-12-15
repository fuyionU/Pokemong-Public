#!/bin/sh
# Launch either the project containing this script, a local extracted copy or
# the developer's project. Java starts when connecting or boarding.
set -eu
here=$(cd "$(dirname "$0")" && pwd -P)
project=
for candidate in "$here/../.." "$here/godot" "$here/Starbrook-Godot" "$here/Starbrook-III/godot" "$HOME/Pokémong/godot" "$HOME/Poképong/godot"; do
  if [ -f "$candidate/project.godot" ] && [ -f "$candidate/starbrook.tscn" ]; then
    project=$(cd "$candidate" && pwd -P)
    break
  fi
done
if [ -z "$project" ]; then
  echo '找不到星涧驿工程。请解压 Starbrook-Godot.zip，在工程内启动。' >&2
  exit 1
fi
engine=
for app in "${GODOT:-}" "/Applications/Godot.app/Contents/MacOS/Godot" "$HOME/Applications/Godot.app/Contents/MacOS/Godot" "$HOME/Downloads/Godot.app/Contents/MacOS/Godot"; do
  if [ -n "$app" ] && [ -x "$app" ]; then
    engine=$app
    break
  fi
done
if [ -z "$engine" ]; then
  engine=$(command -v godot || true)
fi
if [ -z "$engine" ]; then
  echo "请用 Godot 4.8 打开 $project/project.godot 并按 F5。" >&2
  exit 1
fi
cd "$project"
if [ -f ../build.sh ] && [ -d ../src/main/java ] && command -v javac >/dev/null && { [ ! -f ../build/StarIsles.jar ] || [ -n "$(find ../src/main -type f -newer ../build/StarIsles.jar -print -quit)" ]; }; then
  echo '正在构建竞技场对战包。'
  sh ../build.sh || echo '对战包未能更新，仍可进入星涧驿。' >&2
fi
if [ ! -d .godot/imported ] || [ -z "$(find .godot/imported -name 'double_dragon.png-*.ctex' -print -quit 2>/dev/null)" ] || [ -z "$(find .godot/imported -name 'wind.png-*.ctex' -print -quit 2>/dev/null)" ] || [ -z "$(find .godot/imported -name 'skyla.png-*.ctex' -print -quit 2>/dev/null)" ] || [ -z "$(find .godot/imported -name 'day.wav-*.sample' -print -quit 2>/dev/null)" ] || [ ! -f .godot/uid_cache.bin ] || [ -z "$(find .godot/imported -name 'starbrook.svg-*.ctex' -print -quit)" ] || [ -z "$(find .godot/imported -name 'bianca_sheet.png-*.ctex' -print -quit)" ]; then
  echo '正在本机导入人物、贴图与像素字体。'
  "$engine" --headless --path "$project" --import
fi
echo 'Pokémong · 方向键选菜单，回车进入宝可梦对战。方向键或 1–4 选人，回车确认。Esc 打开菜单或返回，O 联机大厅，J 前往站台，E 登车或交谈，G 自动行走，0 原稿全景，V 切换光照，1–5 切换时段，F8 静音或恢复，I 查看操作。'
exec "$engine" --path "$project" "$@"
