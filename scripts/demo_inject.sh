#!/usr/bin/env bash
# Jury demo step 2-4: inject a bearing fault on one asset (default PMP-07) in 30 s.
set -euo pipefail
cd "$(dirname "$0")/.."
ASSET="${1:-PMP-07}"; FAULT="${2:-bearing_wear}"
docker compose -f deploy/docker-compose.yml --env-file deploy/.env exec -T simulator python -c "
import json,os,urllib.request as u
r=u.Request('http://localhost:8090/inject',data=json.dumps({'assetId':'$ASSET','faultType':'$FAULT','durationS':900,'delayS':30}).encode(),headers={'Authorization':'Bearer '+os.environ['SIM_CONTROL_TOKEN']})
print(u.urlopen(r).read().decode())"
