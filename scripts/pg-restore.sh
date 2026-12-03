#!/usr/bin/env bash
# Restore from a backup made by pg-backup.sh (a pg_dumpall .sql.gz), from a local file or from S3.
#
# Mode 1, DRILL (default, safe): restores the whole dump into a NEW throwaway container and prints the databases and row counts.
# The live database is never touched. Do this regularly to prove the backups work.
#   BACKUP=~/pg-backups/realboom-prod-postgres-container_20261029_025000.sql.gz bash pg-restore.sh
#   BACKUP=s3://realboom-prod-dms-documents/db-backups/full/realboom-prod-postgres-container_20261029_025000.sql.gz bash pg-restore.sh
#
# Mode 2, ONE DATABASE into the live container (replaces that database):
#   BACKUP=... TARGET_DB=realboom_prod_matrimonial MODE=live bash pg-restore.sh
# It first saves the current state of that database to $BACKUP_DIR (and to S3_URI if set), then asks you to type the database name,
# drops it, recreates it and loads it from the backup. Stop the services that use the database first.
#
# Settings (environment variables):
#   BACKUP        local .sql.gz path or s3:// URI                  required (list S3: aws s3 ls <S3_URI>/)
#   PG_CONTAINER  live container                                   default: realboom-prod-postgres-container
#   PG_USER       superuser inside the container                   default: realboom
#   MODE          drill | live                                     default: drill
#   TARGET_DB     database to restore (MODE=live only)
#   BACKUP_DIR    where downloads and safety dumps go              default: $HOME/pg-backups
#   S3_URI        optional: also upload the safety dump there
#   KEEP          yes = keep the drill container for inspection   default: no
set -euo pipefail

PG_CONTAINER="${PG_CONTAINER:-realboom-prod-postgres-container}"
PG_USER="${PG_USER:-realboom}"
MODE="${MODE:-drill}"
BACKUP="${BACKUP:?set BACKUP to a local .sql.gz file or an s3:// URI}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/pg-backups}"
KEEP="${KEEP:-no}"
DRILL_NAME="pg-restore-drill-$$"

log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }
fail() { log "ERROR: $*" >&2; exit 1; }
cleanup() { [ "$KEEP" = "yes" ] || docker rm -f "$DRILL_NAME" >/dev/null 2>&1 || true; }
trap cleanup EXIT

command -v docker >/dev/null || fail "docker is not installed or not on PATH"
mkdir -p "$BACKUP_DIR"

# 1. get the file
file="$BACKUP"
if [[ "$BACKUP" == s3://* ]]; then
  command -v aws >/dev/null || fail "BACKUP is an S3 URI but the AWS CLI is not installed"
  file="$BACKUP_DIR/$(basename "$BACKUP")"
  log "downloading $BACKUP"
  aws s3 cp "$BACKUP" "$file" --only-show-errors || fail "download failed"
fi
[ -s "$file" ] || fail "$file does not exist or is empty"
gzip -t "$file" || fail "$file is corrupt (gzip -t failed); do not restore from it"
log "backup file ok: $file ($(stat -c %s "$file") bytes)"

image="$(docker inspect -f '{{.Config.Image}}' "$PG_CONTAINER" 2>/dev/null)" || fail "container $PG_CONTAINER not found (needed to learn the Postgres image version)"

if [ "$MODE" = "drill" ]; then
  log "starting throwaway container from $image"
  docker run -d --name "$DRILL_NAME" -e POSTGRES_USER="$PG_USER" -e POSTGRES_PASSWORD="$(head -c 18 /dev/urandom | base64 | tr -d '/+=')" "$image" >/dev/null
  for _ in $(seq 1 60); do docker exec "$DRILL_NAME" pg_isready -U "$PG_USER" >/dev/null 2>&1 && break; sleep 1; done
  docker exec "$DRILL_NAME" pg_isready -U "$PG_USER" >/dev/null || fail "drill container did not become ready"
  log "restoring the full dump (errors about the already-existing role $PG_USER are normal)"
  gzip -dc "$file" | docker exec -i "$DRILL_NAME" psql -U "$PG_USER" -d postgres -q -v ON_ERROR_STOP=0 >/dev/null 2>"$BACKUP_DIR/restore-drill.err" || true
  log "databases restored:"
  docker exec "$DRILL_NAME" psql -U "$PG_USER" -d postgres -Atc "SELECT datname FROM pg_database WHERE NOT datistemplate AND datname <> 'postgres' ORDER BY 1" | while read -r d; do
    n="$(docker exec "$DRILL_NAME" psql -U "$PG_USER" -d "$d" -Atc "SELECT count(*) FROM pg_stat_user_tables" 2>/dev/null || echo '?')"
    rows="$(docker exec "$DRILL_NAME" psql -U "$PG_USER" -d "$d" -Atc "SELECT coalesce(sum(n_live_tup),0)::bigint FROM pg_stat_user_tables" 2>/dev/null || echo '?')"
    printf '  %-36s tables=%s approx_rows=%s\n' "$d" "$n" "$rows"
  done
  log "restore messages saved to $BACKUP_DIR/restore-drill.err ($(grep -c . "$BACKUP_DIR/restore-drill.err" || true) lines)"
  [ "$KEEP" = "yes" ] && log "container kept: docker exec -it $DRILL_NAME psql -U $PG_USER   (remove: docker rm -f $DRILL_NAME)"
  log "drill finished; the live database was not touched"
  exit 0
fi

[ "$MODE" = "live" ] || fail "MODE must be drill or live"
db="${TARGET_DB:?set TARGET_DB for MODE=live}"
[[ "$db" =~ ^[A-Za-z0-9_]+$ ]] || fail "TARGET_DB has unexpected characters"
docker inspect -f '{{.State.Running}}' "$PG_CONTAINER" 2>/dev/null | grep -q true || fail "container $PG_CONTAINER is not running"

# 2. cut this database's section out of the dump (it starts at "\connect <db>")
section="$BACKUP_DIR/${db}_section_$$.sql"
gzip -dc "$file" | awk -v db="$db" '/^\\connect /{p = ($2 == db || $2 == "\"" db "\"")} p' > "$section"
[ -s "$section" ] || { rm -f "$section"; fail "database $db is not in this backup"; }
log "found $db in the backup ($(wc -l < "$section") lines)"

# 3. safety dump of what is there now
stamp="$(date -u +%Y%m%d_%H%M%S)"
safety="$BACKUP_DIR/${db}_before_restore_${stamp}.dump"
if docker exec "$PG_CONTAINER" psql -U "$PG_USER" -d postgres -Atc "SELECT 1 FROM pg_database WHERE datname='$db'" | grep -q 1; then
  log "saving the current $db to $safety"
  docker exec "$PG_CONTAINER" pg_dump -U "$PG_USER" -Fc "$db" > "$safety"
  [ -s "$safety" ] || fail "safety dump is empty; nothing was changed"
  if [ -n "${S3_URI:-}" ]; then aws s3 cp "$safety" "${S3_URI%/}/" --sse AES256 --only-show-errors || fail "safety upload failed; nothing was changed"; fi
fi

printf 'This DROPS and recreates "%s" on %s. Type the database name to continue: ' "$db" "$PG_CONTAINER"
read -r answer
[ "$answer" = "$db" ] || fail "confirmation did not match; nothing was changed"

log "dropping and recreating $db"
docker exec "$PG_CONTAINER" psql -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS \"$db\" WITH (FORCE)" -c "CREATE DATABASE \"$db\""
log "loading the backup"
docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$db" -q -v ON_ERROR_STOP=0 < "$section" >/dev/null 2>"$BACKUP_DIR/restore-$db.err" || true
rm -f "$section"
log "restored $db; messages in $BACKUP_DIR/restore-$db.err. Tables now: $(docker exec "$PG_CONTAINER" psql -U "$PG_USER" -d "$db" -Atc "SELECT count(*) FROM pg_stat_user_tables")"
log "undo: docker exec -i $PG_CONTAINER pg_restore -U $PG_USER -d $db --clean --if-exists < $safety   (after recreating the database)"
