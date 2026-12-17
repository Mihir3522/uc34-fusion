#!/usr/bin/env bash
# Post-deploy smoke test: sign-in, every module reachable, all assets have a health index, alert latency.
#   ./scripts/smoke_test.sh            (reads deploy/.env)
set -euo pipefail
cd "$(dirname "$0")/.."
source deploy/.env
B="${PUBLIC_BASE_URL}"
pass() { echo "  PASS  $*"; }
fail() { echo "  FAIL  $*"; exit 1; }

echo "UC34 smoke test against $B"
TOKEN=$(curl -sf -d grant_type=password -d client_id=uc34-smoke -d username=engineer \
  --data-urlencode "password=${DEMO_ENGINEER_PASSWORD}" "$B/auth/realms/uc34/protocol/openid-connect/token" | jq -r .access_token) \
  || fail "Keycloak sign-in"
[[ "$TOKEN" != null && -n "$TOKEN" ]] && pass "Keycloak sign-in (engineer)"
H=(-H "Authorization: Bearer $TOKEN")

code=$(curl -s -o /dev/null -w '%{http_code}' "$B/api/v1/assets"); [[ $code == 401 ]] && pass "API rejects anonymous calls (401)" || fail "anonymous call returned $code"
curl -sf "$B/" | grep -q "<div id=\"root\">" && pass "Dashboard served"

n=$(curl -sf "${H[@]}" "$B/api/v1/assets" | jq '[.[] | select(.healthIndex != null)] | length')
[[ "$n" -ge 20 ]] && pass "Assets with health index: $n/20" || fail "only $n assets have a health index (is the simulator running?)"

rps=$(curl -sf "${H[@]}" "$B/ai/v1/stats" | jq .readingsPerSecond)
pass "fusion-engine consuming ${rps} readings/s"
curl -sf "${H[@]}" "$B/ai/v1/models/active" | jq -r '"  PASS  Active model " + .version'

if [[ "${INJECT:-1}" == 1 ]]; then
  echo "  ....  injecting bearing fault on PMP-07 (simulator control port) and waiting for the alert"
  docker compose -f deploy/docker-compose.yml --env-file deploy/.env exec -T simulator python -c "
import json,os,urllib.request as u
r=u.Request('http://localhost:8090/inject',data=json.dumps({'assetId':'PMP-07','faultType':'bearing_wear','durationS':600,'delayS':100}).encode(),headers={'Authorization':'Bearer '+os.environ['SIM_CONTROL_TOKEN']})
print(u.urlopen(r).read().decode())" >/dev/null
  for i in $(seq 1 60); do
    a=$(curl -sf "${H[@]}" "$B/api/v1/alerts?assetId=PMP-07&status=OPEN" | jq '.[0] // empty')
    [[ -n "$a" ]] && break; sleep 10
  done
  [[ -n "$a" ]] || fail "no alert for injected fault within 10 min"
  echo "$a" | jq -r '"  PASS  Alert #\(.id): \(.explanation)"'
  lat=$(echo "$a" | jq .latencyMs); [[ $lat -le 5000 ]] && pass "Alert latency ${lat} ms (<= 5000)" || fail "alert latency ${lat} ms"
fi
echo "Smoke test OK"
