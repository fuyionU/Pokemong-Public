#!/bin/sh
# 本机重训与换边评估。只把新参数写入独立目录，保留运行版模型。
set -eu
cd "$(dirname "$0")/.."
mkdir -p build
dir=$(mktemp -d build/ai-training.XXXXXXXX)
printf '训练目录 %s\n' "$dir"
mkdir -p "$dir/classes"
find src/main/java -name '*.java' -print > "$dir/sources"
printf '%s\n' src/test/java/arena/server/ArenaTraining.java src/test/java/arena/server/ArenaTrials.java \
    src/test/java/arena/server/ArenaAiTest.java src/test/java/arena/server/TeamTraining.java \
    src/test/java/arena/server/TeamTrials.java >> "$dir/sources"
javac --release 17 -encoding UTF-8 -d "$dir/classes" @"$dir/sources"
arena_train_java() {
    java -Djava.awt.headless=true -Xmx1500m -Djava.util.concurrent.ForkJoinPool.common.parallelism=5 \
        -cp "$dir/classes:src/main/resources" "$@"
}
arena_train_java arena.server.ArenaTraining 26000 20261217 "$dir/warm.txt" > "$dir/first.log"
arena_train_java arena.server.ArenaTraining 13000 170413 "$dir/classes/arena-value.txt" "$dir/warm.txt" > "$dir/second.log"
arena_train_java arena.server.TeamTraining 52000 275107 "$dir/classes/arena-builder.txt" > "$dir/team.log"
arena_train_java arena.server.ArenaAiTest > "$dir/check.log"
arena_train_java arena.server.ArenaTrials 1300 91837 > "$dir/trials.log"
arena_train_java arena.server.TeamTrials 6500 642370 > "$dir/teams-trials.log"
cat "$dir/check.log"
tail -n 1 "$dir/trials.log"
tail -n 1 "$dir/teams-trials.log"
if cmp -s "$dir/classes/arena-value.txt" src/main/resources/arena-value.txt &&
    cmp -s "$dir/classes/arena-builder.txt" src/main/resources/arena-builder.txt; then
    printf '与当前模型逐字节一致。\n'
else
    printf '新参数保存在 %s/classes/，当前模型保持不变。\n' "$dir"
fi
