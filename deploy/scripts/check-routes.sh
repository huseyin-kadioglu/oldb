#!/bin/sh
# Run in a network-isolated Caddy container with deploy mounted read-only.
set -eu
export OLD_B_DOMAIN=http://127.0.0.1:8090 ACME_EMAIL=ops@example.org SUPPORT_EMAIL=help@example.org
sed 's/api:8080/127.0.0.1:8080/g' /checks/Caddyfile > /tmp/Caddyfile
cat >> /tmp/Caddyfile <<'EOF'

http://127.0.0.1:8080 {
    respond "backend {method} {uri}"
}
EOF
caddy start --config /tmp/Caddyfile >/tmp/start.log 2>&1 || { cat /tmp/start.log; exit 1; }
wget -qO- http://127.0.0.1:8081/healthz | grep -qx ok
base=$OLD_B_DOMAIN
for path in api/auth/providers uploads/a.jpg activity admin/users author-approvals authors/1 blocks book-approvals books books/1 comments community/stats community/reviews discover gamification genres home notifications profile/ rankings reports 'search?q=test' userActivity users actuator/health; do
    result=$(wget -qO- "$base/$path")
    [ "$result" = "backend GET /$path" ] || { echo "Unexpected route $path: $result"; exit 1; }
done
[ "$(wget -qO- --post-data=x "$base/api/auth/login")" = 'backend POST /api/auth/login' ]
for path in / /community /community/ /privacy /terms /reset-password /support; do
    wget -qO- "$base$path" | grep -qi '<html'
done
wget -qO- "$base/support" | grep -q 'help@example.org'
wget -qO- "$base/.well-known/apple-app-site-association" | grep -q applinks
for path in /unknown /bookshelf /actuator/env /healthz /support-other; do
    wget -SO- "$base$path" 2>&1 | grep -q '404 Not Found'
done
echo 'Routing checks passed'
