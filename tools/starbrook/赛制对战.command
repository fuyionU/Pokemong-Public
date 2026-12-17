#!/bin/sh
# Launch offline practice with the JAR shipped inside the app.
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
exec "$java_bin" -Dfile.encoding=UTF-8 -cp "$jar" arena.client.ClientMain --formats
