#!/bin/sh
# 从游戏目录运行。优先使用可选的 Apple 芯片运行环境，其次使用系统 JDK。
set -eu
if [ ! -f build/StarIsles.jar ]; then
    if [ ! -f build.sh ]; then
        echo '缺少 build/StarIsles.jar，请完整解压游戏。' >&2
        exit 1
    fi
    sh build.sh
fi
if [ -x runtime/bin/java ] && [ "$(uname -m)" = arm64 ]; then
    java_bin=./runtime/bin/java
elif home=$(/usr/libexec/java_home -v '17+' 2>/dev/null); then
    java_bin="$home/bin/java"
elif [ -x "${JAVA_HOME:-}/bin/java" ]; then
    java_bin="$JAVA_HOME/bin/java"
else
    java_bin=java
fi
if ! "$java_bin" --dry-run -cp build/StarIsles.jar arena.client.ClientMain >/dev/null 2>&1; then
    echo '未找到可用的 Java，请安装桌面版 Java 17 或更高版本。' >&2
    exit 1
fi
exec "$java_bin" -Dfile.encoding=UTF-8 -cp build/StarIsles.jar "$@"
