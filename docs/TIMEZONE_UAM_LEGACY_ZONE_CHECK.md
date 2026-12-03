# UAM legacy zone check: which zone wrote UAM's zone-less timestamps?

Purpose: decide the value of `RAILCAB_TIME_LEGACY_ZONE` for Rider_UAM (and the SearchSync `UAM_SOURCE_ZONE`). UAM stores `LocalDateTime` (wall-clock, no zone) in `timestamp(6)` columns, written with `LocalDateTime.now()`. The meaning of those values is the JVM zone of the UAM container at write time. The UAM image pins no zone, so UTC is the likely answer, but an orchestrator could set `TZ`; the repo cannot tell. This check answers it from data.

**Everything below is read-only.** There is no INSERT, UPDATE, DELETE, DDL or temp table. Run it on a read replica or off-peak, keep the `LIMIT`s, and use a date window (the queries on `audit_events` use the `(user_id, occurred_at)` index, so they are cheap).

Idea: for the SAME event, UAM recorded a zone-less wall-clock value and Rider_AuditService recorded a true UTC moment (`audit_events.occurred_at`, `timestamptz`). A session's `login_at` is followed within seconds by the same user's next authenticated API call, which the gateway audits. So `login_at` read as a UTC wall-clock, minus a candidate shift, must fall just before that user's next audit event. The candidate shift that matches almost every session is the offset of the zone that wrote the rows.

Tables (verified in the Flyway V1 schema and the entities):

| What | Postgres | MongoDB | Column / field |
|---|---|---|---|
| Sessions | `user_sessions` | `user_sessions` | `user_id` / `userId`, `login_at` / `loginAt` (`LoginSessionService.createSession`: `LocalDateTime.now()`) |
| Refresh tokens | `refresh_tokens` | `refresh_tokens` | `principal_id` / `principalId`, `issued_at` / `issuedAt`, `jwt_id` / `jwtId` |
| Audit | `audit_events` (Rider_AuditService DB) | `audit_events` | `user_id` / `userId`, `occurred_at` / `occurredAt` (true UTC moment) |

The login request itself is anonymous (`/api/v1/auth/login`, no `X-User-Id`), so it cannot be joined by user. That is why the join uses the user's next authenticated event. Before you trust the result, confirm that audit `user_id` equals UAM `user_id` for a known user (`SELECT user_id, path, occurred_at FROM audit_events WHERE user_id = '<id>' ORDER BY occurred_at DESC LIMIT 5;`). The UAM and Audit databases are normally different, so the steps use a pasted sample instead of a cross-database join.

## (a) PostgreSQL: sessions against audit events

**Step 1, in the UAM database.** Pick a window (change the dates; run it once per month, see "Finding when it changed"). It prints one text value, a `VALUES` list of up to 300 sessions:

```sql
SELECT 'VALUES ' || string_agg(format('(%L, %L::timestamp)', user_id, login_at), ', ')
FROM (
    SELECT user_id, login_at
    FROM user_sessions
    WHERE login_at >= timestamp '2026-09-01 00:00:00'
      AND login_at <  timestamp '2026-10-01 00:00:00'
      AND user_id IS NOT NULL
    ORDER BY login_at DESC
    LIMIT 300
) s;
```

**Step 2, in the Audit database.** Paste the text from step 1 where `<PASTE>` is. For every candidate shift from -14h to +14h in half-hour steps it counts the sessions whose user has an audit event in the 10 minutes after `login_at - shift`:

```sql
WITH s(user_id, login_at) AS ( <PASTE> ),
k AS (SELECT generate_series(-840, 840, 30) AS shift_min)
SELECT k.shift_min / 60.0 AS shift_hours,
       count(*) FILTER (WHERE EXISTS (
           SELECT 1 FROM audit_events e
           WHERE e.user_id = s.user_id
             AND e.occurred_at >= (s.login_at AT TIME ZONE 'UTC') - k.shift_min * interval '1 minute'
             AND e.occurred_at <  (s.login_at AT TIME ZONE 'UTC') - k.shift_min * interval '1 minute' + interval '10 minutes'
       )) AS sessions_matched,
       count(*) AS sessions_total
FROM s CROSS JOIN k
GROUP BY k.shift_min
ORDER BY sessions_matched DESC
LIMIT 5;
```

(`login_at AT TIME ZONE 'UTC'` turns the zone-less value into a UTC moment; it does not depend on the database session zone.)

**Step 3 (sanity check, optional).** For the winning shift (say 330 minutes), the median lag between the corrected login and the next event should be seconds:

```sql
WITH s(user_id, login_at) AS ( <PASTE> )
SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY lag_s) AS median_lag_seconds, count(*) AS sessions
FROM (
    SELECT extract(epoch FROM (
             (SELECT min(e.occurred_at) FROM audit_events e
              WHERE e.user_id = s.user_id
                AND e.occurred_at >= (s.login_at AT TIME ZONE 'UTC') - 330 * interval '1 minute'  -- winning shift
                AND e.occurred_at <  (s.login_at AT TIME ZONE 'UTC') - 330 * interval '1 minute' + interval '10 minutes')
             - ((s.login_at AT TIME ZONE 'UTC') - 330 * interval '1 minute'))) AS lag_s
    FROM s
) t WHERE lag_s IS NOT NULL;
```

### Reading the answer

The best row's `shift_hours` is `login_at (as written) - true UTC moment`, rounded to the half hour.

| Best shift | Meaning | `RAILCAB_TIME_LEGACY_ZONE` for UAM |
|---|---|---|
| 0 | rows are UTC wall-clock | `UTC` |
| +5.5 | rows are IST wall-clock | `Asia/Kolkata` |
| another round value (for example +1, -5) | the JVM ran in that zone's offset | the matching IANA zone; ask the platform team which zone |
| Two different values in different months | rows come from different eras (a `TZ` or image change in between) | see "Mixed" below |
| No clear peak (best row not far above the others, or `sessions_matched` low) | too little traffic after login, or the audit `user_id` is not the UAM id | widen the window, raise `LIMIT`, re-check the id mapping; do not decide yet |

A winning row with at least about 80% of `sessions_total` and a clear gap to the next row is conclusive. Fixed-offset shifts like +5:30 cannot come from daylight saving, so a result of +1 in summer and 0 in winter would mean a DST zone (for example Europe/London).

### Finding when it changed (mixed result)

Run steps 1 and 2 per month, then for the month where the winner changes, per week, then per day. Record the first day with the new winner and refine with an hour-level window on the boundary: the cut-over is the earliest `login_at` whose best shift is the new one. Write down the exact UAM timestamp as it is stored (a zone-less value) and the deploy date of the image or `TZ` change if known.

## (b) PostgreSQL: refresh tokens

Same two steps with `refresh_tokens` (`principal_id` is the user id, `issued_at` the zone-less issue time; keep `principal_type = 'USER'`):

```sql
SELECT 'VALUES ' || string_agg(format('(%L, %L::timestamp)', principal_id, issued_at), ', ')
FROM (
    SELECT principal_id, issued_at FROM refresh_tokens
    WHERE principal_type = 'USER'
      AND issued_at >= timestamp '2026-09-01' AND issued_at < timestamp '2026-10-01'
      AND principal_id IS NOT NULL
    ORDER BY issued_at DESC LIMIT 300
) t;
```

Then run the step 2 query above with `login_at` meaning `issued_at`. Refresh-token rows are written by the same `LocalDateTime.now()` (`RefreshTokenService`), so they must agree with the sessions result; a disagreement means the two tables were written in different eras or by different code paths.

**Exact check with the JWT `iat`.** An access token carries `iat` (a true UTC epoch second) and `jti`. For a token you have (a staging login, or one given by a user with their consent), decode the payload without any secret:

```bash
TOKEN='<access token>'
echo "$TOKEN" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null; echo
# take iat from the output, then
date -u -d @<iat> +%FT%TZ
```

Then in the UAM database `SELECT id, issued_at, jwt_id FROM refresh_tokens WHERE jwt_id = '<jti>';` (read-only). If `jwt_id` is not the access-token `jti` in your build, use the session instead: `SELECT login_at FROM user_sessions WHERE user_id = '<sub>' ORDER BY login_at DESC LIMIT 1;` right after the login. `issued_at` (or `login_at`) minus the `date -u` value is the shift: 0 = UTC, 5:30 = IST.

## (c) MongoDB deployments

BSON dates are UTC instants. Spring Data MongoDB converts a `LocalDateTime` to a BSON date using the JVM default zone and converts it back with the JVM default zone at read time. Therefore:

* The comparison against `audit_events` will show a shift of about 0 whatever zone the JVM had, because the writer converted its own wall-clock with its own zone. The stored value is a correct moment.
* So in Mongo the check does not reveal the "legacy zone" of the stored value; it confirms that the BSON dates are true instants. What the zone decides is the wall-clock the service shows after reading: the JVM zone at read time. A JVM zone change therefore does not corrupt Mongo data (it only changes the wall-clock shown), unlike Postgres `timestamp` columns.
* A clearly non-zero shift in Mongo means rows were written by something else (an import, a script, a different driver conversion). Treat it as a finding to investigate.

Sampler in `mongosh` on the UAM database (read-only aggregation):

```js
db.user_sessions.aggregate([
  { $match: { loginAt: { $gte: ISODate("2026-09-01T00:00:00Z"), $lt: ISODate("2026-10-01T00:00:00Z") }, userId: { $ne: null } } },
  { $sort: { loginAt: -1 } },
  { $limit: 300 },
  { $project: { _id: 0, userId: 1, loginAt: 1 } }
]).toArray()
```

Refresh tokens: same pipeline on `refresh_tokens` with `issuedAt`, `principalId` (add `principalType: "USER"` to the `$match`).

Audit side in `mongosh` on the audit database (paste the sampler output as `sample`; it only reads):

```js
const sample = [ /* paste the array from the sampler */ ];
const out = [];
for (let shiftMin = -840; shiftMin <= 840; shiftMin += 30) {
  let matched = 0;
  for (const s of sample) {
    const from = new Date(s.loginAt.getTime() - shiftMin * 60000);
    const to = new Date(from.getTime() + 10 * 60000);
    if (db.audit_events.countDocuments({ userId: s.userId, occurredAt: { $gte: from, $lt: to } }, { limit: 1 }) > 0) matched++;
  }
  out.push({ shiftHours: shiftMin / 60, matched, total: sample.length });
}
out.sort((a, b) => b.matched - a.matched).slice(0, 5)
```

If the audit service runs on Postgres while UAM runs on Mongo (or the reverse), take the sample from one and run the matching query of (a) on the other: print the sample as `VALUES` with `printjson`-to-text or by hand. The Postgres step 2 expects a zone-less `login_at`; for a BSON date use its UTC value (`ISODate` prints UTC), and expect shift 0.

## (d) Read one row directly and compare with `date -u`

The simplest check, on a staging or test environment you control (no production write is needed):

1. `date -u +%FT%T` (note the time), then sign in once through the normal login.
2. Straight away, in the UAM database: `SELECT session_id, user_id, login_at FROM user_sessions WHERE user_id = '<the user id>' ORDER BY login_at DESC LIMIT 1;`
3. Compare: `login_at` equal to the `date -u` time (within seconds) = UTC wall-clock; `login_at` ahead by 5:30 = IST.
4. Also useful: `SHOW timezone;` and `SELECT now(), now() AT TIME ZONE 'UTC';` show the database server zone. It does NOT decide the `timestamp` values written by Hibernate (they come from the JVM), but it does decide columns filled by `DEFAULT now()`/`CURRENT_TIMESTAMP` in SQL (UAM seed data). For an environment you cannot sign in to, `kubectl exec <uam-pod> -- date` / `docker exec <uam> date` and `... printenv TZ` show the container zone directly (no data access).

For a production row, take any session of a user you can reach (a colleague's login at a known moment, or your own) and apply step 3.

## What to do with the answer

1. Set `RAILCAB_TIME_LEGACY_ZONE` for Rider_UAM (default is `UTC`; the startup log line `Time zones: JVM default zone ...` and the gauge `railcab.time.legacy_zone.mismatch` show whether the JVM zone's offset differs from it). Use the same value for Rider_SearchSync's `UAM_SOURCE_ZONE` (the default in `searchsync-jobs.yml` is UTC, pending this check).
2. If the result is mixed: record the cut-over timestamp (the first stored `login_at` of the new era, as stored, plus the zones before and after). A later stage can support "rows before X use zone A, rows after X use zone B"; that is NOT implemented now. Until then, do not change the JVM zone of UAM.
3. Paste the result (best shift, matched/total, window, date, who ran it) into `docs/TIMEZONE_BACKEND_PLAN.md` open question 15 ("which zone wrote existing UAM rows") so the decision list item 7 can be closed.
