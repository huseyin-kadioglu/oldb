#!/usr/bin/env sh
set -eu
umask 077
stage=configuration
notify_failure() {
  result=$?
  trap - EXIT
  if [ "$result" -ne 0 ]; then
    echo "OLDB backup failed during $stage" >&2
    if [ -n "${OLDB_ALERT_URL:-}" ]; then
      curl -fsS --proto '=https' --max-time 15 --retry 2 -o /dev/null \
        -H 'Content-Type: application/json' \
        --data "{\"text\":\"OLDB backup failed during $stage\"}" "$OLDB_ALERT_URL" ||
        echo "Backup alert delivery failed" >&2
    fi
  fi
  exit "$result"
}
trap notify_failure EXIT
: "${OLDB_ALERT_URL:?Set HTTPS webhook}"
case "$OLDB_ALERT_URL" in https://*) ;; *) exit 1 ;; esac
: "${OLDB_BACKUP_HOST:?Set SSH alias}"
case "$OLDB_BACKUP_HOST" in -*|*[!a-zA-Z0-9._-]*) exit 1 ;; esac
OLDB_BACKUP_PASSPHRASE=$(cat "${OLDB_KEY_FILE:-/etc/oldb/backup-key}")
export OLDB_BACKUP_PASSPHRASE
stage=archive
archive=$(sh deploy/backup/backup.sh)
unset OLDB_BACKUP_PASSPHRASE
archive=${archive#Wrote }
test -s "$archive"
name=$(basename "$archive")
stage=upload
remote=oldb-backups/$name
digest=$(sha256sum < "$archive")
digest=${digest%% *}
scp -B -o StrictHostKeyChecking=yes -o ConnectTimeout=20 "$archive" "$OLDB_BACKUP_HOST:$remote.part"
stage=verification
ssh -o BatchMode=yes -o StrictHostKeyChecking=yes -o ConnectTimeout=20 "$OLDB_BACKUP_HOST" \
  "echo '$digest  $remote.part' | sha256sum -c - && mv '$remote.part' '$remote'"
echo "Verified remote archive $name"
