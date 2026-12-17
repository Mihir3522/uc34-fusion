#!/bin/sh
# Writes runtime config from environment so one image serves every environment.
set -eu
cat > /usr/share/nginx/html/config.js <<CFG
window.__UC34__ = { oidcAuthority: "${OIDC_AUTHORITY}", oidcClientId: "${OIDC_CLIENT_ID:-uc34-web}", mock: ${UI_MOCK:-false} };
CFG
exec nginx -g 'daemon off;'
