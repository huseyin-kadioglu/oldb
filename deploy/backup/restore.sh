#!/usr/bin/env sh
set -eu
umask 077
: "${OLDB_BACKUP_PASSPHRASE:?Set OLDB_BACKUP_PASSPHRASE}"
compose() {
  if [ -n "${OLDB_OVERRIDE:-}" ]; then
    set -- -f "$OLDB_OVERRIDE" "$@"
  fi
  docker compose -f "${COMPOSE_FILE:-docker-compose.prod.yml}" --env-file "${ENV_FILE:-.env.prod}" "$@"
}
# Restore only trusted archives into an empty project with only db started.
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
openssl enc -d -aes-256-cbc -pbkdf2 -pass env:OLDB_BACKUP_PASSPHRASE < "${1:?Specify encrypted archive}" > "$work/bundle.tar"
tar -C "$work" -xf "$work/bundle.tar" db.dump uploads.tar
tar -tf "$work/uploads.tar" >/dev/null
test -s "$work/db.dump"
running=$(compose ps --services --status running)
test "$running" = db || { echo "Start only db in a fresh project"; exit 1; }
tables=$(compose exec -T db sh -ec 'psql -XAt -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT count(*) FROM pg_tables WHERE schemaname=current_schema()"')
test "$tables" = 0 || { echo "Target database must be empty"; exit 1; }
api() { compose run --rm --no-deps -T --entrypoint sh api -ec "$1"; }
api 'test -z "$(ls -A /var/oldb/uploads)"'
compose exec -T db sh -ec 'pg_restore --single-transaction --exit-on-error -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < "$work/db.dump"
api 'tar -C /var/oldb -xf -' < "$work/uploads.tar"
echo "Restored database and uploads"
