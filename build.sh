#!/bin/sh
# 使用系统的 JDK，不需要 Maven、Gradle 或联网下载。
set -eu
cd "$(dirname "$0")"
out="$(mktemp -d "${TMPDIR:-/tmp}/starisles.XXXXXXXX")"
trap 'rm -rf "$out"' EXIT
mkdir -p build
find src/main/java -name '*.java' -print > "$out/sources.txt"
javac --release 17 -encoding UTF-8 -d "$out/classes" @"$out/sources.txt"
printf 'Implementation-Title: Pokémong\nImplementation-Version: 2.3\nImplementation-Build: 732\n' > "$out/manifest"
jar --create --file build/StarIsles.jar --manifest "$out/manifest" --main-class arena.client.ClientMain -C "$out/classes" . -C src/main/resources .
printf '构建完成  build/StarIsles.jar\n'
if [ "${1:-}" = "test" ]; then
  find src/test/java -name '*.java' -print > "$out/tests.txt"
  javac --release 17 -encoding UTF-8 -cp build/StarIsles.jar -d "$out/tests" @"$out/tests.txt"
  for main in arena.server.RulesTest arena.server.FormTest arena.server.UnovaTest arena.server.HiddenAbilityTest arena.server.OrdinaryAbilityTest arena.server.PlatinumTest arena.server.MoveInteractionTest arena.server.ItemTest arena.server.UnovaItemTest arena.server.WeatherTest arena.server.FormatTest arena.server.BlackWhiteTest arena.server.ArenaAiTest arena.server.IntentTest arena.server.TcpTest arena.server.StationTest arena.client.SaveArchiveTest; do
    java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" "$main"
  done
  shift
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.WeatherUiTest "$@"
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.FxTest "$@"
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.BattleHudTest "$@"
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.StarbrookTest
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.BattleAudioTest
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.FormatUiTest "$@"
  java -Djava.awt.headless=true -cp "build/StarIsles.jar:$out/tests" arena.client.UiTest "$@"
fi
