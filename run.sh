#!/bin/bash
# Starts the Poster Maker in the foreground (launchd supervises it:
# deploy/com.lantz.poster-maker.plist). Runs the jar next to this script (deployed: ~/ai-env/poster-maker)
# or build/libs (dev).
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="$(ls -1 "$DIR"/poster-maker-*.jar "$DIR"/build/libs/poster-maker-*.jar 2>/dev/null | head -1 || true)"
[[ -n "$JAR" ]] || { echo "No poster-maker jar next to $DIR or in build/libs" >&2; exit 1; }
mkdir -p "$DIR/logs"
[[ -e "$DIR/logs/poster-maker.log" ]] && mv "$DIR/logs/poster-maker.log" "$DIR/logs/poster-maker.log.last"
exec java -jar "$JAR" "$@" >"$DIR/logs/poster-maker.log" 2>&1 </dev/null
