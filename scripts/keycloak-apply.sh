#!/usr/bin/env bash
# Applies the sign-in page settings to a Keycloak that is ALREADY running with the uc34 realm:
# the UC34 login theme (logo), "Forgot password?" and the mail server used to send reset links.
# A fresh installation gets the same settings from deploy/keycloak/uc34-realm.json, so this script is
# only needed after an upgrade (Keycloak never re-imports a realm that exists). Safe to run again.
#   ./scripts/keycloak-apply.sh            (reads deploy/.env)
set -euo pipefail
cd "$(dirname "$0")/.."
source deploy/.env
DC=(docker compose -f deploy/docker-compose.yml --env-file deploy/.env)
KCADM=(/opt/keycloak/bin/kcadm.sh)
CFG=/tmp/kcadm.config

"${DC[@]}" exec -T -e KC_PW="$KEYCLOAK_ADMIN_PASSWORD" keycloak bash -c \
  "${KCADM[*]} config credentials --config $CFG --server http://localhost:8080/auth --realm master --user kcadmin --password \"\$KC_PW\"" >/dev/null

SMTP=$(printf '{"host":"%s","port":"%s","from":"%s","fromDisplayName":"Equipment Intelligence","ssl":"%s","starttls":"%s","auth":"%s","user":"%s","password":"%s"}' \
  "${SMTP_HOST:-mailpit}" "${SMTP_PORT:-1025}" "${SMTP_FROM:-no-reply@uc34.local}" "${SMTP_SSL:-false}" \
  "${SMTP_STARTTLS:-false}" "${SMTP_AUTH:-false}" "${SMTP_USER:-}" "${SMTP_PASSWORD:-}")

"${DC[@]}" exec -T -e SMTP_JSON="$SMTP" keycloak bash -c \
  "${KCADM[*]} update realms/uc34 --config $CFG -s displayName='Equipment Intelligence' -s loginTheme=uc34 -s resetPasswordAllowed=true -s loginWithEmailAllowed=true -s rememberMe=false -s actionTokenGeneratedByUserLifespan=300 -s \"smtpServer=\$SMTP_JSON\"; rm -f $CFG"
echo "Sign-in page updated: logo theme, Forgot password, mail server ${SMTP_HOST:-mailpit}:${SMTP_PORT:-1025}."
