#!/usr/bin/env bash
# Exercise the daily job with local test doubles only.
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export PATH="$work:$PATH" OLDB_BACKUP_DIR="$work/out" OLDB_KEY_FILE="$work/key"
export OLDB_ALERT_URL=https://alert.invalid OLDB_BACKUP_HOST=mock OLDB_BACKUP_KEEP_DAYS=14
export MOCK_ROOT="$work"
mkdir -p "$work/out" "$work/uploads" "$work/oldb-backups"
echo test-secret > "$work/key"
echo fixture > "$work/uploads/test"
cat > "$work/docker" <<'EOF'
#!/bin/sh
case "$*" in
  *pg_dump*) echo sample ;;
  *uploads*) test -z "${FAIL_ARCHIVE:-}" || exit 1; tar -C "$MOCK_ROOT" -cf - uploads ;;
  *) exit 1 ;;
esac
EOF
cat > "$work/scp" <<'EOF'
#!/bin/bash
dest=${!#}
cp "${@: -2:1}" "$MOCK_ROOT/${dest#*:}"
EOF
cat > "$work/ssh" <<'EOF'
#!/bin/bash
cd "$MOCK_ROOT"
test -z "${FAIL_VERIFY:-}" || exit 1
sh -c "${!#}"
EOF
cat > "$work/curl" <<'EOF'
#!/bin/sh
echo "$*" >> "$MOCK_ROOT/alerts"
EOF
chmod +x "$work"/{docker,scp,ssh,curl}
touch -d '15 days ago' "$work/out/oldb-expired.tar.enc"
touch -d '13 days ago' "$work/out/oldb-keep.tar.enc"
sh deploy/backup/daily.sh
test ! -e "$work/out/oldb-expired.tar.enc"
test -e "$work/out/oldb-keep.tar.enc"
test ! -e "$work/alerts"
openssl enc -d -aes-256-cbc -pbkdf2 -pass pass:test-secret < "$work"/oldb-backups/*.enc | tar -tf - | grep -q uploads.tar
if FAIL_ARCHIVE=1 sh deploy/backup/daily.sh; then exit 1; fi
grep -q 'during archive' "$work/alerts"
mkdir "$work/second"
if OLDB_BACKUP_DIR="$work/second" FAIL_VERIFY=1 sh deploy/backup/daily.sh; then exit 1; fi
grep -q 'during verification' "$work/alerts"
if OLDB_BACKUP_KEEP_DAYS=0 sh deploy/backup/daily.sh; then exit 1; fi
echo 'PASS encryption, retention, offsite verification and alerts'
