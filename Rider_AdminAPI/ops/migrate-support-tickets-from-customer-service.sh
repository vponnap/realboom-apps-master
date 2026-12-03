#!/usr/bin/env bash
# One-off copy of the support tickets stored by Rider_CustomerService (Postgres table customer_support_tickets) into
# Rider_AdminAPI's support ticket store (Mongo collection support_tickets, or the jsonb table support_tickets when
# AdminAPI runs with rider.admin.persistence.type=postgres). AdminAPI owns support tickets from now on
# (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md, decision 2); the Customer service ticket API is deprecated and is
# removed once this copy is verified.
#
#   1. On the Customer service database (reads only; nothing in Rider_CustomerService is changed or dropped):
#        CUSTOMER_DB_URL=postgresql://... ops/migrate-support-tickets-from-customer-service.sh export
#      writes support_tickets.ndjson (one AdminAPI ticket document per line) and expected_count.txt into WORK_DIR.
#   2a. AdminAPI on Mongo (the default):
#        ADMIN_MONGO_URI=mongodb://.../rider_admin ops/migrate-support-tickets-from-customer-service.sh import-mongo
#   2b. AdminAPI on Postgres (after AdminAPI has started once, so Flyway V1..V4 created the table and its indexes):
#        ADMIN_DB_URL=postgresql://... ops/migrate-support-tickets-from-customer-service.sh import-postgres
#   3. Check: the same URL as step 2 and
#        ops/migrate-support-tickets-from-customer-service.sh verify-mongo     (or verify-postgres)
#      prints the exported count and the number of copied tickets in AdminAPI; they must be equal.
#
# Safe to re-run: every ticket keeps the Customer service id as its id and as legacyId, and the import only inserts a
# ticket whose id is not there yet (Mongo $setOnInsert upsert, Postgres "on conflict do nothing"). Running it again,
# or after support staff already replied on a copied ticket, changes nothing that exists.
#
# What each copied ticket looks like: requesterType CUSTOMER, requesterId = the old user_id, tenantId = the old
# tenant_id (rows stored before organizations get LEGACY_TENANT_ID, default "default", the default organization's id),
# category OTHER (the old API had none), status OPEN / IN_PROGRESS / RESOLVED / CLOSED unchanged (anything else becomes
# OPEN), the old message as the first REQUESTER message, lastMessageAt = created_at, unreadForStaff for open tickets.
# The old created_at / updated_at have no zone; they are read in SOURCE_TZ (default Asia/Kolkata, the zone the Customer
# service runs in).
#
# Needs: psql for export and import-postgres, mongosh for import-mongo. Run it only against the intended environment.

set -euo pipefail

PHASE="${1:-}"
WORK_DIR="${WORK_DIR:-.}"
SOURCE_TZ="${SOURCE_TZ:-Asia/Kolkata}"
LEGACY_TENANT_ID="${LEGACY_TENANT_ID:-default}"
EXPORT_FILE="$WORK_DIR/support_tickets.ndjson"
COUNT_FILE="$WORK_DIR/expected_count.txt"

need() {
  if [ -z "${!1:-}" ]; then
    echo "Set $1 first." >&2
    exit 2
  fi
}

export_tickets() {
  need CUSTOMER_DB_URL
  mkdir -p "$WORK_DIR"
  # psql variables keep the zone and the fallback organization out of the SQL text.
  psql "$CUSTOMER_DB_URL" -v ON_ERROR_STOP=1 -X -q -A -t -v tz="$SOURCE_TZ" -v legacy_tenant="$LEGACY_TENANT_ID" \
    -o "$EXPORT_FILE" <<'SQL'
with t as (
  select s.*,
         (extract(epoch from (coalesce(s.created_at, s.updated_at, now()::timestamp) at time zone :'tz')) * 1000)::bigint as created_ms,
         (extract(epoch from (coalesce(s.updated_at, s.created_at, now()::timestamp) at time zone :'tz')) * 1000)::bigint as updated_ms,
         case upper(coalesce(s.status, ''))
           when 'OPEN' then 'OPEN' when 'IN_PROGRESS' then 'IN_PROGRESS'
           when 'RESOLVED' then 'RESOLVED' when 'CLOSED' then 'CLOSED' else 'OPEN' end as mapped_status
  from customer_support_tickets s
)
select json_build_object(
         'id', t.id,
         'legacyId', t.id,
         'ticketReference', 'TKT-' || upper(substr(replace(t.id, '-', ''), 1, 8)),
         'tenantId', coalesce(nullif(t.tenant_id, ''), :'legacy_tenant'),
         'requesterId', t.user_id,
         'requesterType', 'CUSTOMER',
         'raisedById', t.user_id,
         'raisedByType', 'USER',
         'relatedRideId', nullif(t.ride_id, ''),
         'subject', coalesce(t.subject, ''),
         'category', 'OTHER',
         'issueType', 'OTHER',
         'status', t.mapped_status,
         'slaBreach', false,
         'messages', json_build_array(json_build_object(
             'id', t.id || '-0',
             'senderId', t.user_id,
             'senderType', 'CUSTOMER',
             'sender', 'REQUESTER',
             'messageText', coalesce(t.message, ''),
             'internal', false,
             'sentAt', t.created_ms)),
         'lastMessageAt', t.created_ms,
         'unreadForRequester', false,
         'unreadForStaff', t.mapped_status in ('OPEN', 'IN_PROGRESS'),
         'createdAt', t.created_ms,
         'updatedAt', t.updated_ms
       )::text
from t
where t.id is not null and t.user_id is not null
order by t.id;
SQL
  psql "$CUSTOMER_DB_URL" -v ON_ERROR_STOP=1 -X -q -A -t \
    -c "select count(*) from customer_support_tickets where id is not null and user_id is not null" > "$COUNT_FILE"
  local skipped
  skipped=$(psql "$CUSTOMER_DB_URL" -v ON_ERROR_STOP=1 -X -q -A -t \
    -c "select count(*) from customer_support_tickets where id is null or user_id is null")
  echo "Exported $(wc -l < "$EXPORT_FILE" | tr -d ' ') tickets to $EXPORT_FILE (expected $(cat "$COUNT_FILE"); $skipped rows without id or user skipped)."
}

import_mongo() {
  need ADMIN_MONGO_URI
  [ -f "$EXPORT_FILE" ] || { echo "Run the export first ($EXPORT_FILE is missing)." >&2; exit 2; }
  local js="$WORK_DIR/import-support-tickets.js"
  cat > "$js" <<'JS'
// Inserts each exported ticket unless a ticket with its id already exists (never overwrites).
const fs = require('fs');
const lines = fs.readFileSync(process.env.EXPORT_FILE, 'utf8').split('\n').filter(l => l.trim().length > 0);
const asDate = ms => (ms === null || ms === undefined ? null : new Date(Number(ms)));
let inserted = 0, existing = 0;
for (const line of lines) {
  const doc = JSON.parse(line);
  const id = doc.id;
  delete doc.id;
  doc._class = 'com.rider.admin.support.model.SupportTicket';
  for (const f of ['createdAt', 'updatedAt', 'lastMessageAt']) doc[f] = asDate(doc[f]);
  for (const m of doc.messages || []) m.sentAt = asDate(m.sentAt);
  const r = db.support_tickets.updateOne({ _id: id }, { $setOnInsert: doc }, { upsert: true });
  if (r.upsertedCount === 1) inserted++; else existing++;
}
print(`Read ${lines.length} tickets: ${inserted} inserted, ${existing} already present.`);
JS
  EXPORT_FILE="$EXPORT_FILE" mongosh "$ADMIN_MONGO_URI" --quiet --file "$js"
}

import_postgres() {
  need ADMIN_DB_URL
  [ -f "$EXPORT_FILE" ] || { echo "Run the export first ($EXPORT_FILE is missing)." >&2; exit 2; }
  # \copy does not expand psql variables, so the file path is written into the script here (single quotes doubled).
  # CSV with quote/delimiter characters that never occur in JSON text, so each line arrives as one jsonb value untouched.
  local file_sql="${EXPORT_FILE//\'/\'\'}"
  psql "$ADMIN_DB_URL" -v ON_ERROR_STOP=1 -X -q <<SQL
create temp table stg_support_ticket (doc jsonb);
\copy stg_support_ticket (doc) from '${file_sql}' with (format csv, quote e'\x01', delimiter e'\x02')
begin;
with ins as (
  insert into support_tickets (id, doc, created_at, updated_at)
  select doc ->> 'id', doc,
         to_timestamp(((doc ->> 'createdAt')::numeric) / 1000), to_timestamp(((doc ->> 'updatedAt')::numeric) / 1000)
  from stg_support_ticket
  on conflict do nothing
  returning 1)
select (select count(*) from stg_support_ticket) as read, (select count(*) from ins) as inserted;
commit;
SQL
}

verify_mongo() {
  need ADMIN_MONGO_URI
  echo "Exported: $(cat "$COUNT_FILE" 2>/dev/null || echo '?')"
  mongosh "$ADMIN_MONGO_URI" --quiet --eval \
    'print("Copied tickets in AdminAPI: " + db.support_tickets.countDocuments({ legacyId: { $exists: true, $ne: null } }))'
}

verify_postgres() {
  need ADMIN_DB_URL
  echo "Exported: $(cat "$COUNT_FILE" 2>/dev/null || echo '?')"
  psql "$ADMIN_DB_URL" -v ON_ERROR_STOP=1 -X -q -A -t \
    -c "select 'Copied tickets in AdminAPI: ' || count(*) from support_tickets where doc ->> 'legacyId' is not null"
}

case "$PHASE" in
  export) export_tickets ;;
  import-mongo) import_mongo ;;
  import-postgres) import_postgres ;;
  verify-mongo) verify_mongo ;;
  verify-postgres) verify_postgres ;;
  *)
    echo "Usage: $0 export | import-mongo | import-postgres | verify-mongo | verify-postgres" >&2
    echo "Environment: CUSTOMER_DB_URL, ADMIN_MONGO_URI or ADMIN_DB_URL; optional WORK_DIR, SOURCE_TZ, LEGACY_TENANT_ID" >&2
    exit 2
    ;;
esac
