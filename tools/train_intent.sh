#!/bin/sh
# 在 Apple Silicon 上重训 500 万参数的对手模型。保留候选与评估报告，不改运行版。
set -eu
cd "$(dirname "$0")/.."
mkdir -p build
dir=$(mktemp -d build/intent-run.XXXXXXXX)
work="$dir/work"
mkdir -p "$work/tmp" "$work/classes"
export TMPDIR="$PWD/$work/tmp" PYTHONDONTWRITEBYTECODE=1
trap 'rm -rf "$work"' EXIT
printf '候选目录 %s\n' "$dir"
if [ -n "${INTENT_PYTHON:-}" ]; then
    py="$INTENT_PYTHON"
else
    python3.13 -m venv "$work/env"
    py="$work/env/bin/python"
    "$py" -m pip install --no-cache-dir --disable-pip-version-check mlx==0.32.5 numpy==2.5.5
fi
# 没有缓存时，只下载清单列出的比赛，重新核验去身份事件的摘要。
"$py" tools/import_tournament.py --pinned
"$py" tools/m5_frames.py "$work/human.tsv"
find src/main/java src/test/java/arena/server -name '*.java' > "$work/sources"
javac --release 17 -encoding UTF-8 -d "$work/classes" @"$work/sources"
intent_java() {
    main=$1
    shift
    java -Xmx1500m -Djava.awt.headless=true -Djava.util.concurrent.ForkJoinPool.common.parallelism=5 \
        -cp "$dir:$work/classes:src/main/resources" "arena.server.$main" "$@"
}
intent_java IntentData "$work/human.tsv" "$work/frames.bin" 5200
caffeinate -i "$py" -u tools/train_intent.py "$work/frames.bin" "$work/export"
cp "$work/export/arena-intent.bin" "$dir/"
cp "$work/export/metrics.json" "$dir/"
intent_java IntentTest "$work/export/vectors.bin" > "$dir/isolation.txt"
intent_java IntentReport "$work/frames.bin" > "$dir/holdout.txt"
intent_java ArenaTrials 1300 127387 previous > "$dir/matches.txt"
cat "$dir/isolation.txt" "$dir/holdout.txt"
tail -n 1 "$dir/matches.txt"
