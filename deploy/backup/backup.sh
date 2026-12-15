#!/usr/bin/env sh
# Encrypted Postgres + optional uploads backup. Run on the VPS via cron.
# Requires: docker, openssl (or gpg). Does not publish DB ports.
set -eu

COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.prod.yml}"
ENV_FILE="${ENV_FILE:-.env.prod}"
BACKUP_DIR="${OLDB_BACKUP_DIR:-/var/backups/oldb}"
PASSPHRASE="${OLDB_BACKUP_PASSPHRASE:?OLDB_BACKUP_PASSPHRASE required}"
KEEP_DAYS="${OLDB_BACKUP_KEEP_DAYS:-14}"
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
WORKDIR="${BACKUP_DIR}/tmp-${STAMP}"
mkdir -p "$BACKUP_DIR" "$WORKDIR"

echo "Dumping Postgres via compose exec ..."
docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T db \
  pg_dump -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" -Fc > "$WORKDIR/db.dump"

if docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T api true 2>/dev/null; then
  echo "Archiving uploads volume snapshot (best-effort via api container) ..."
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T api \
    sh -c 'cd /var/oldb && tar -cf - uploads' > "$WORKDIR/uploads.tar" || true
fi

ARCHIVE="$BACKUP_DIR/oldb-${STAMP}.tar"
ENC="$ARCHIVE.enc"
tar -C "$WORKDIR" -cf "$ARCHIVE" .
openssl enc -aes-256-cbc -salt -pbkdf2 -in "$ARCHIVE" -out "$ENC" -pass "pass:${PASSPHRASE}"
rm -rf "$WORKDIR" "$ARCHIVE"

# Prune old encrypted backups
find "$BACKUP_DIR" -name 'oldb-*.tar.enc' -mtime +"$KEEP_DAYS" -delete 2>/dev/null || true

echo "Wrote $ENC"
echo "Copy this file off-box (scp/rsync). Keep OLDB_BACKUP_PASSPHRASE separately."
