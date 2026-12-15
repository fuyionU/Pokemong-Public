#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
exec /bin/sh launch/macos/mac.sh arena.client.ClientMain --practice VGC
