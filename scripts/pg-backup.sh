#!/usr/bin/env bash
# Nightly backup of a Postgres container that runs in Docker: every database and role (pg_dumpall), gzip-compressed,
# checked, old copies removed, optionally copied to S3.
#
#   scripts/pg-backup.sh                       # RealBoom Postgres, into ~/pg-backups, keep 14 days
#   PG_CONTAINER=attendancetracker-postgres-container PG_USER=attendancetracker scripts/pg-backup.sh
#
# Settings (environment variables):
#   PG_CONTAINER  container name                      default: realboom-postgres-container
#   PG_USER       superuser inside the container      default: postgres  (use the user of the Jenkins credential)
#   BACKUP_DIR    where the .sql.gz files go          default: $HOME/pg-backups
#   KEEP_DAYS     how long local copies are kept      default: 14
#   S3_URI        e.g. s3://my-bucket/pg/             optional; needs the AWS CLI and an instance role or keys
#   PING_URL      URL fetched after a good run        optional; a "dead man's switch" (e.g. healthchecks.io), so a
#                                                     missed run raises an alert even when cron itself is broken
#
# Exit code 0 only when the backup file exists, is non-trivial in size and passes `gzip -t`.
# See docs/POSTGRES_BACKUP.md for the cron entry and the restore drill.
set -euo pipefail

PG_CONTAINER="${PG_CONTAINER:-realboom-postgres-container}"
PG_USER="${PG_USER:-postgres}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/pg-backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
MIN_BYTES=2048   # a real dump of even an empty cluster is bigger than this; smaller means something went wrong

log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }
fail() { log "ERROR: $*" >&2; exit 1; }

command -v docker >/dev/null || fail "docker is not installed or not on PATH"
docker inspect -f '{{.State.Running}}' "$PG_CONTAINER" 2>/dev/null | grep -q true \
  || fail "container $PG_CONTAINER is not running"

mkdir -p "$BACKUP_DIR"
stamp="$(date -u +%Y%m%d_%H%M%S)"
final="$BACKUP_DIR/${PG_CONTAINER}_${stamp}.sql.gz"
tmp="$final.partial"

log "dumping all databases from $PG_CONTAINER as $PG_USER"
# Write to a .partial file first so a failed run never leaves something that looks like a good backup.
if ! docker exec "$PG_CONTAINER" pg_dumpall -U "$PG_USER" | gzip -9 > "$tmp"; then
  rm -f "$tmp"
  fail "pg_dumpall failed"
fi

size="$(stat -c %s "$tmp")"
[ "$size" -ge "$MIN_BYTES" ] || { rm -f "$tmp"; fail "backup is only $size bytes, refusing to keep it"; }
gzip -t "$tmp" || { rm -f "$tmp"; fail "backup file is corrupt (gzip -t failed)"; }
mv "$tmp" "$final"
log "wrote $final ($size bytes)"

# Remove local copies older than KEEP_DAYS (only this container's files).
find "$BACKUP_DIR" -maxdepth 1 -name "${PG_CONTAINER}_*.sql.gz" -type f -mtime +"$KEEP_DAYS" -print -delete \
  | sed 's/^/removed old backup: /' || true

if [ -n "${S3_URI:-}" ]; then
  command -v aws >/dev/null || fail "S3_URI is set but the AWS CLI is not installed"
  aws s3 cp "$final" "${S3_URI%/}/" --only-show-errors || fail "upload to $S3_URI failed (the local copy is kept)"
  log "copied to ${S3_URI%/}/"
fi

if [ -n "${PING_URL:-}" ]; then
  curl -fsS -m 10 --retry 3 "$PING_URL" >/dev/null || log "warning: could not reach PING_URL"
fi

log "backup finished"
