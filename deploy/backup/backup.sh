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
dir=${OLDB_BACKUP_DIR:-/var/backups/oldb}
days=${OLDB_BACKUP_KEEP_DAYS:-14}
case "$days" in ''|*[!0-9]*|0*) echo "Invalid retention" >&2; exit 1 ;; esac
mkdir -p "$dir"
work=$(mktemp -d "$dir/tmp.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
enc="$dir/oldb-$(date -u +%Y%m%dT%H%M%SZ).tar.enc"
compose exec -T db sh -ec 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$work/db.dump"
compose exec -T api sh -ec 'cd /var/oldb && tar -cf - uploads' > "$work/uploads.tar"
test -s "$work/db.dump"
tar -tf "$work/uploads.tar" >/dev/null
tar -C "$work" -cf "$work/bundle.tar" db.dump uploads.tar
openssl enc -aes-256-cbc -salt -pbkdf2 -pass env:OLDB_BACKUP_PASSPHRASE < "$work/bundle.tar" > "$work/backup.enc"
ln "$work/backup.enc" "$enc"
find "$dir" -maxdepth 1 -type f -name 'oldb-*.tar.enc' -mtime +"$((days-1))" -delete
echo "Wrote $enc"
