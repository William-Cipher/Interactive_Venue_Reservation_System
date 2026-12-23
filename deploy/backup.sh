#!/usr/bin/env sh
# Back up the MySQL database inside the running Compose stack without exposing passwords in host argv.
set -eu

BACKUP_DIR="${BACKUP_DIR:-./backups}"
STAMP="$(date +%Y%m%d_%H%M%S)"
mkdir -p "$BACKUP_DIR"
OUT="$BACKUP_DIR/civrs_${STAMP}.sql.gz"

docker compose ps --services --filter status=running | grep -q '^mysql$' || {
  echo "mysql service is not running" >&2
  exit 1
}

docker compose exec -T mysql sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --events --default-character-set=utf8mb4 civrs' | gzip > "$OUT"
echo "Backup written to $OUT"
