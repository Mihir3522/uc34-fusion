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

for r in fleet-status alert-register alert-summary alarm-load health-trend mode-utilisation; do
  code=$(curl -s -o /dev/null -w '%{http_code}' "${H[@]}" "$B/api/v1/reports/run/$r")
  [[ $code == 200 ]] || fail "report $r returned $code"
done
pass "Reports run: 6 of 6"
curl -sf "${H[@]}" "$B/api/v1/reports/run/fleet-status?asset=PMP-07" | jq -e '.rows | length == 1' >/dev/null && pass "Report filter by asset" || fail "report asset filter"
curl -sf "${H[@]}" "$B/api/v1/reports/run/alert-register/csv" | head -1 | grep -q '^id,asset_id' && pass "Report CSV export" || fail "report CSV export"
code=$(curl -s -o /dev/null -w '%{http_code}' "${H[@]}" "$B/api/v1/admin/custom-roles"); [[ $code == 403 ]] && pass "Role administration refused to a non-admin (403)" || fail "custom-roles as engineer returned $code"

ATOKEN=$(curl -sf -d grant_type=password -d client_id=uc34-smoke -d username=admin \
  --data-urlencode "password=${DEMO_ADMIN_PASSWORD}" "$B/auth/realms/uc34/protocol/openid-connect/token" | jq -r .access_token) \
  || fail "Keycloak sign-in (admin)"
A=(-H "Authorization: Bearer $ATOKEN")
n=$(curl -sf "${A[@]}" "$B/api/v1/admin/users" | jq length) || fail "user list"
[[ "$n" -ge 4 ]] && pass "User management lists $n users" || fail "user list has $n users"
curl -sf "${A[@]}" -X DELETE "$B/api/v1/admin/custom-roles/SMOKE_TEST_ROLE" >/dev/null 2>&1 || true
curl -sf "${A[@]}" -H 'Content-Type: application/json' -d '{"name":"SMOKE_TEST_ROLE","title":"Smoke test role","description":"created by smoke_test.sh","permissions":["ALERT_RESOLVE","AUDIT_VIEW"]}' \
  "$B/api/v1/admin/custom-roles" | jq -e '.roles | map(.name) | index("SMOKE_TEST_ROLE") != null' >/dev/null && pass "Custom role created" || fail "custom role create"
curl -sf "${A[@]}" -X PUT -H 'Content-Type: application/json' -d '{"roles":["SMOKE_TEST_ROLE"]}' "$B/api/v1/admin/custom-roles/assignments/manager" \
  | jq -e '.roles[] | select(.name=="SMOKE_TEST_ROLE") | .users | index("manager") != null' >/dev/null && pass "Custom role given to a user" || fail "custom role assign"
curl -sf "${A[@]}" -X DELETE "$B/api/v1/admin/custom-roles/SMOKE_TEST_ROLE" | jq -e '.roles | map(.name) | index("SMOKE_TEST_ROLE") == null' >/dev/null && pass "Custom role deleted" || fail "custom role delete"
code=$(curl -s -o /dev/null -w '%{http_code}' "${A[@]}" "$B/api/v1/reports/run/user-activity"); [[ $code == 200 ]] && pass "Audit report (admin)" || fail "user-activity report returned $code"
curl -sf "$B/auth/realms/uc34/protocol/openid-connect/auth?client_id=uc34-web&response_type=code&scope=openid&code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM&code_challenge_method=S256&redirect_uri=${PUBLIC_BASE_URL}/" | grep -q "Forgot Password" && pass "Sign-in page offers Forgot Password" || echo "  WARN  sign-in page has no Forgot Password link (run scripts/keycloak-apply.sh)"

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
