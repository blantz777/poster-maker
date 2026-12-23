#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Brian Lantz

# Starts the Poster Maker in the foreground (launchd supervises it:
# deploy/net.blantz.poster-maker.plist). Runs the jar next to this script (deployed: ~/ai-env/poster-maker)
# or build/libs (dev).
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="$(ls -1 "$DIR"/poster-maker-*.jar "$DIR"/build/libs/poster-maker-*.jar 2>/dev/null | head -1 || true)"
[[ -n "$JAR" ]] || { echo "No poster-maker jar next to $DIR or in build/libs" >&2; exit 1; }
mkdir -p "$DIR/logs"
[[ -e "$DIR/logs/poster-maker.log" ]] && mv "$DIR/logs/poster-maker.log" "$DIR/logs/poster-maker.log.last"
# A ceiling on the heap: without one Java takes a quarter of the machine (30 GB on defiant) as
# its limit, so a leak or a request built to use memory could grow that far beside the models.
# The most used in two weeks was 503 MB (cluster-build#47). At the ceiling the app stops and
# launchd starts it again, rather than carrying on after an OutOfMemoryError in some thread.
exec java -Xmx1g -XX:+ExitOnOutOfMemoryError -jar "$JAR" "$@" >"$DIR/logs/poster-maker.log" 2>&1 </dev/null
