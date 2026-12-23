#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Brian Lantz

# Restarts the Poster Maker (launchd daemon net.blantz.poster-maker) and waits for its
# health endpoint.
exec "$(dirname "$0")/../cluster-build/ops/restart-service.sh" net.blantz.poster-maker \
  http://localhost:8087/actuator/health 'poster-maker-.*\.jar'
