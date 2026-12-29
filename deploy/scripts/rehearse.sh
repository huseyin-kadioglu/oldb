#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
umask 077
export MSYS_NO_PATHCONV=1
docker build -t oldb-rehearsal-api:local oldb-backend
project=oldb-drill-$(openssl rand -hex 6)
work=$(mktemp -d)
export OLDB_BACKUP_DIR=$work
export OLDB_BACKUP_PASSPHRASE=$(openssl rand -hex 32)
export COMPOSE_PROJECT_NAME=$project ENV_FILE=.env.prod.example
export COMPOSE_FILE=docker-compose.prod.yml
export OLD_B_DOMAIN=books.example.org ACME_EMAIL=ops@example.org SUPPORT_EMAIL=help@example.org
export POSTGRES_DB=oldb_prod POSTGRES_USER=oldb_prod POSTGRES_PASSWORD=$(openssl rand -hex 20)
export SECURITY_JWT_SECRET_KEY=$(openssl rand -base64 48)
export SPRING_MAIL_HOST=smtp.invalid SPRING_MAIL_USERNAME=mock SPRING_MAIL_PASSWORD=mock APP_AUTH_MAIL_FROM=sender@example.org
export APP_PUBLIC_BASE_URL=https://books.example.org APP_AUTH_ACTIVATION_BASE_URL=https://books.example.org/api/auth/activate
export APP_AUTH_PASSWORD_RESET_URL_TEMPLATE='https://books.example.org/reset-password?token={token}'
export APP_CORS_ALLOWED_ORIGIN_PATTERNS=https://books.example.org APP_AUTH_FRONTEND_LOGIN_URL=oldb://home
cat > "$work/override.yml" <<'YAML'
services:
  api:
    image: oldb-rehearsal-api:local
    environment:
      MANAGEMENT_HEALTH_MAIL_ENABLED: "false"
    healthcheck:
      interval: 4s
      start_period: 45s
  caddy:
    ports: !reset []
    environment:
      OLD_B_DOMAIN: http://:80
    healthcheck:
      interval: 3s
networks:
  oldb_net:
    internal: true
YAML
override=$work/override.yml
if command -v cygpath >/dev/null; then override=$(cygpath -m "$override"); fi
dc() {
  docker compose --env-file "$ENV_FILE" -f docker-compose.prod.yml -f "$override" -p "$project" "$@"
}
cleanup() {
  result=$?
  if [ "$result" != 0 ]; then dc logs --tail 90 api | grep -E 'ERROR|Caused by|Exception|failed' | tail -12 || true; fi
  dc down -v >/dev/null
  rm -rf "$work"
}
trap cleanup EXIT
sql() { dc exec -T db psql -XqAt -v ON_ERROR_STOP=1 -U oldb_prod -d oldb_prod -c "$1"; }
check() {
  dc exec -T caddy wget -qO- http://127.0.0.1/actuator/health | grep -q UP
  dc exec -T caddy wget -qO- http://127.0.0.1/books/98765 | grep -q OLDB-Drill
  dc exec -T caddy wget -qO- http://127.0.0.1/uploads/drill.txt | grep -q drill-content
  echo "Health, catalog and uploads OK"
}
up() { dc up -d --no-build --wait --wait-timeout 150; }
up
sql "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank"
sql "INSERT INTO books(id,title,editor_choice,is_won_nobel_prize,new_release,weekly_pick,publication_year) VALUES(98765,'OLDB-Drill',false,false,false,false,2026)"
dc exec -T api sh -ec 'echo drill-content > /var/oldb/uploads/drill.txt'
check
dc down
up
check
export OLDB_OVERRIDE="$override"
bash deploy/backup/backup.sh
dc down -v
dc up -d --no-build --wait db
if OLDB_BACKUP_PASSPHRASE=incorrect bash deploy/backup/restore.sh "$work"/oldb-*.tar.enc 2>/dev/null; then
  echo "Unexpected restore with wrong key"
  exit 1
fi
echo "PASS wrong passphrase rejected"
bash deploy/backup/restore.sh "$work"/oldb-*.tar.enc
up
check
echo "PASS isolated production rehearsal"
