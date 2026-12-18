#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Brian Lantz

# Restarts the Poster Maker (launchd daemon com.lantz.poster-maker) and waits for its
# health endpoint.
exec "$(dirname "$0")/../cluster-build/ops/restart-service.sh" com.lantz.poster-maker \
  http://localhost:8087/actuator/health 'poster-maker-.*\.jar'
