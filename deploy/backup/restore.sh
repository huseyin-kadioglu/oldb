#!/usr/bin/env sh
# Restore an encrypted backup produced by backup.sh into the prod compose stack.
# WARNING: destructive to the target database. Confirm before running.
set -eu

COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.prod.yml}"
ENV_FILE="${ENV_FILE:-.env.prod}"
PASSPHRASE="${OLDB_BACKUP_PASSPHRASE:?OLDB_BACKUP_PASSPHRASE required}"
ENC_FILE="${1:?Usage: restore.sh /path/to/oldb-XXXX.tar.enc}"

WORKDIR=$(mktemp -d)
trap 'rm -rf "$WORKDIR"' EXIT

openssl enc -d -aes-256-cbc -pbkdf2 -in "$ENC_FILE" -out "$WORKDIR/bundle.tar" -pass "pass:${PASSPHRASE}"
tar -C "$WORKDIR" -xf "$WORKDIR/bundle.tar"

echo "Restoring database (destructive) ..."
docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T db \
  pg_restore -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" --clean --if-exists < "$WORKDIR/db.dump"

if [ -f "$WORKDIR/uploads.tar" ]; then
  echo "Restoring uploads ..."
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" exec -T api \
    sh -c 'rm -rf /var/oldb/uploads/*; tar -C /var/oldb -xf -' < "$WORKDIR/uploads.tar"
fi

echo "Restore complete. Restart API if needed:"
echo "  docker compose -f $COMPOSE_FILE --env-file $ENV_FILE restart api"
