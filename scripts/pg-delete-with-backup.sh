#!/usr/bin/env bash
# Delete rows from one table, but only after they are backed up to S3 and the upload is verified.
#
#   DB=realboom_prod_matrimonial TABLE=some_table WHERE="created_at < now() - interval '90 days'" \
#   S3_URI=s3://realboom-prod-dms-documents/db-backups/manual \
#   ./pg-delete-with-backup.sh            # dry run: counts only, nothing is backed up or deleted
#
#   ... APPLY=yes ./pg-delete-with-backup.sh   # backs up, uploads, verifies, asks you to confirm, then deletes
#
# What it writes to S3 (SSE-S3), under $S3_URI/<db>_<table>_<timestamp>/:
#   full-db.dump.gz     pg_dump -Fc of the whole database (restore with pg_restore)
#   rows.csv.gz         only the rows that will be deleted, with header (restore with \copy ... FROM ... CSV HEADER)
#   rows.sql            the exact SELECT / DELETE used
# The delete runs in ONE transaction and rolls back if the number of deleted rows differs from the number backed up.
set -euo pipefail

PG_CONTAINER="${PG_CONTAINER:-realboom-prod-postgres-container}"
PG_USER="${PG_USER:-realboom}"
DB="${DB:?set DB, e.g. realboom_prod_matrimonial}"
TABLE="${TABLE:?set TABLE, e.g. public.some_table}"
WHERE="${WHERE:?set WHERE, a SQL condition. An empty condition is refused on purpose}"
S3_URI="${S3_URI:?set S3_URI, e.g. s3://realboom-prod-dms-documents/db-backups/manual}"
APPLY="${APPLY:-no}"
WORK_DIR="${WORK_DIR:-$HOME/pg-delete-work}"

log() { printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }
fail() { log "ERROR: $*" >&2; exit 1; }
psqlc() { docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$DB" -v ON_ERROR_STOP=1 -qAt "$@"; }

command -v docker >/dev/null || fail "docker is not installed"
command -v aws >/dev/null || fail "the AWS CLI is not installed"
docker inspect -f '{{.State.Running}}' "$PG_CONTAINER" 2>/dev/null | grep -q true || fail "container $PG_CONTAINER is not running"
case "$WHERE" in *";"*) fail "WHERE must not contain ';'" ;; esac
[[ "$TABLE" =~ ^[A-Za-z0-9_.\"]+$ ]] || fail "TABLE has unexpected characters"

total="$(psqlc -c "SELECT count(*) FROM $TABLE")"
rows="$(psqlc -c "SELECT count(*) FROM $TABLE WHERE $WHERE")"
log "database=$DB table=$TABLE total_rows=$total rows_matching=$rows"
[ "$rows" -gt 0 ] || { log "nothing matches, nothing to do"; exit 0; }
[ "$rows" -lt "$total" ] || log "WARNING: the condition matches EVERY row of the table"

if [ "$APPLY" != "yes" ]; then
  log "dry run. Sample of what would be deleted:"
  psqlc -c "SELECT * FROM $TABLE WHERE $WHERE LIMIT 5"
  log "run again with APPLY=yes to back up and delete"
  exit 0
fi

stamp="$(date -u +%Y%m%d_%H%M%S)"
name="${DB}_${TABLE//[^A-Za-z0-9_]/_}_${stamp}"
dir="$WORK_DIR/$name"
mkdir -p "$dir"
chmod 700 "$WORK_DIR" "$dir"
dest="${S3_URI%/}/$name"

log "1/5 full database dump"
docker exec "$PG_CONTAINER" pg_dump -U "$PG_USER" -Fc "$DB" | gzip -1 > "$dir/full-db.dump.gz"
gzip -t "$dir/full-db.dump.gz" || fail "full dump is corrupt"

log "2/5 rows to be deleted"
docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$DB" -v ON_ERROR_STOP=1 \
  -c "\\copy (SELECT * FROM $TABLE WHERE $WHERE) TO STDOUT WITH (FORMAT csv, HEADER true)" | gzip -9 > "$dir/rows.csv.gz"
gzip -t "$dir/rows.csv.gz" || fail "rows file is corrupt"
backed_up="$(( $(gzip -dc "$dir/rows.csv.gz" | wc -l) - 1 ))"
printf 'SELECT * FROM %s WHERE %s;\nDELETE FROM %s WHERE %s;\n' "$TABLE" "$WHERE" "$TABLE" "$WHERE" > "$dir/rows.sql"
log "backed up $backed_up rows (expected about $rows; multi-line values can make the line count differ)"

log "3/5 upload to $dest"
for f in full-db.dump.gz rows.csv.gz rows.sql; do
  aws s3 cp "$dir/$f" "$dest/$f" --sse AES256 --only-show-errors || fail "upload of $f failed; nothing was deleted"
  local_size="$(stat -c %s "$dir/$f")"
  remote_size="$(aws s3api head-object --bucket "$(echo "$dest" | sed -E 's#s3://([^/]+)/.*#\1#')" \
    --key "$(echo "$dest/$f" | sed -E 's#s3://[^/]+/##')" --query ContentLength --output text)"
  [ "$local_size" = "$remote_size" ] || fail "size mismatch for $f (local $local_size, S3 $remote_size); nothing was deleted"
done
log "4/5 backup verified in S3: $dest/"

printf 'Type the number of rows to delete (%s) to confirm: ' "$rows"
read -r answer
[ "$answer" = "$rows" ] || fail "confirmation did not match; nothing was deleted (the backup stays in S3)"

log "5/5 deleting in one transaction"
docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$DB" -v ON_ERROR_STOP=1 -1 <<SQL
DO \$\$
DECLARE n bigint;
BEGIN
  DELETE FROM $TABLE WHERE $WHERE;
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> $rows THEN
    RAISE EXCEPTION 'deleted % rows but expected %, rolling back', n, $rows;
  END IF;
END \$\$;
SQL
log "done. Remaining rows: $(psqlc -c "SELECT count(*) FROM $TABLE")"
log "restore if needed: gunzip -c rows.csv.gz | psql -d $DB -c \"\\copy $TABLE FROM STDIN WITH (FORMAT csv, HEADER true)\""
