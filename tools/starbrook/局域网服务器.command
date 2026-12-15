#!/bin/sh
# Start the same Java server as the developer launcher, using the packaged JAR.
set -eu
cd "$(dirname "$0")"
jar="Pokémong.app/Contents/Resources/StarIsles.jar"
if [ ! -f "$jar" ]; then
    printf '%s\n' '请完整解压，将本启动器和「Pokémong.app」放在同一个文件夹中。' >&2
    exit 1
fi
if home=$(/usr/libexec/java_home -v '17+' 2>/dev/null); then
    java_bin="$home/bin/java"
elif [ -x "${JAVA_HOME:-}/bin/java" ]; then
    java_bin="$JAVA_HOME/bin/java"
else
    java_bin=/usr/bin/java
fi
printf '%s\n' '启动后请保持本窗口打开。结束联机时按 Control+C 停止服务器。'
exec "$java_bin" -Dfile.encoding=UTF-8 -cp "$jar" arena.server.ServerMain 24680
