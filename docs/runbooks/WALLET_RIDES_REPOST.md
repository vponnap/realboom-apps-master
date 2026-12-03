# Wallet rides paid without a Wallet journal: find and re-post

Why: until the Step 1 fix (docs/FRANCHISE_PLAN.md, Step 1; audit section 0), Rider_RideService sent wallet rides to
Rider_FranchiseService with a `payment` block while Franchise had its sales journal **off** by default. Franchise answered
`ORGANIZATION_SALE` or a commission status, Ride took any answer except `SALE_REVERSED` as booked, and closed the ride as paid.
No Wallet journal debited the rider. This runbook finds those rides and books them, by hand, through the normal posting API.

Since the fix, Franchise answers `SALES_JOURNAL_DISABLED` when its journal is off, and Ride completes a wallet ride only on
`SALE_BOOKED`, so no new rides are added to this list once both services run the fixed build with
`FRANCHISE_SALES_JOURNAL_ENABLED=true`.

Nothing here writes automatically. Both queries run in a read-only transaction; every re-post is a deliberate call by an
operator, and the posting API is idempotent on `eventId`, so repeating a call books nothing twice.

## 0. Before you start

- Deploy the fixed Rider_FranchiseService (journal on, startup log says `Sales journal ON`) and the fixed Rider_RideService.
  Re-posting while Franchise's journal is off only returns `SALES_JOURNAL_DISABLED`.
- Pick the start day (`since`): the first day the affected build ran in that environment. When unsure, use the day
  `RIDE_SALES_JOURNAL_ENABLED` was first deployed.
- Get the owner's decision on the late debit (see step 4): the riders were told these rides were paid.

## 1. Rides Ride shows as paid (Ride database)

```sh
psql "$RIDE_DB_URL" -v since=2026-10-01 -v ON_ERROR_STOP=1 --csv \
     -f scripts/franchise-ledger/wallet-rides-without-journal.sql -o rides.csv
```

`$RIDE_DB_URL` is the `realboom_<env>_ride` database. One row per wallet ride in `CLOSED` or `PAYMENT_COMPLETED` since that
day, with its `event_id` (`ride-completed:<rideId>`), organization, payer, driver, operator, city, gross and day.

## 2. Journals Wallet holds for rides (Wallet database)

```sh
psql "$WALLET_DB_URL" -v since=2026-09-29 -v ON_ERROR_STOP=1 --csv \
     -f scripts/franchise-ledger/wallet-ride-journals.sql -o journals.csv
```

`$WALLET_DB_URL` is the `realboom_<env>_wallet` database. Use a `since` a day or two earlier than in step 1. Lists `SALE`
journals whose `reference_id` is `ride-completed:<rideId>`, and the older `RIDE_SETTLEMENT` / `RIDE_CASH_SALE` /
`RIDE_GATEWAY_SALE` journals (reference type `RIDE`, reference id = ride id), each with its `ride_id` and `status`.

## 3. Compare the two lists

A ride from step 1 is **missing** when step 2 has no row with the same `tenant_id` and `ride_id` whose `journal_type` is
`SALE` or `RIDE_SETTLEMENT`. Any spreadsheet join works; for example with DuckDB (local, reads the two CSV files only):

```sh
duckdb -c "
  SELECT r.* FROM 'rides.csv' r
  WHERE NOT EXISTS (SELECT 1 FROM 'journals.csv' j
                    WHERE j.tenant_id = r.tenant_id AND j.ride_id = r.ride_id
                      AND j.journal_type IN ('SALE', 'RIDE_SETTLEMENT'))
  ORDER BY r.tenant_id, r.occurred_on" > missing.txt
```

Check before re-posting:

- A ride whose only journal is `REVERSED` was refunded on purpose: leave it, do not re-post.
- `split_missing = true`: the ride has no fixed platform fee / driver share. Do not re-post it by hand; ask the Ride owner
  (the posting must carry the split the ride was settled with).
- Each organization (`tenant_id`) is handled separately; never post one organization's ride under another.

## 4. Re-post each missing ride

Owner's decision first: re-posting debits the rider's wallet now for a ride they took earlier. A rider without enough balance
gets `409 SALE_REFUSED` (nothing is booked; the ride stays as it is in Ride). Decide per organization whether to re-post, write
the amounts off, or contact the riders.

For each approved row, call Franchise's internal posting with the shared service token, from inside the network (the path is
blocked at the gateway):

```sh
curl -sS -X POST "http://<franchise-host>:9124/api/v1/franchise/internal/ledger/postings" \
  -H "Content-Type: application/json" \
  -H "X-Rider-Service-Token: $RIDER_INTERNAL_SERVICE_TOKEN" \
  -d '{
        "tenantId": "<tenant_id>",
        "franchiseId": "<franchise_id or omit for a company-run ride>",
        "eventId": "ride-completed:<ride_id>",
        "eventType": "RIDE_COMPLETED",
        "vertical": "BESTRIDE_RIDER_APP",
        "gross": {"code": "<fare_currency>", "value": <gross>},
        "occurredOn": "<occurred_on>",
        "providerUserId": "<provider_user_id>",
        "cityCode": "<city_code>",
        "payment": {"source": "WALLET", "payerUserId": "<payer_user_id>"}
      }'
```

`vertical` is Ride's `WALLET_APP_CODE` (default `BESTRIDE_RIDER_APP`); use the value the environment runs with. Use exactly the
event id `ride-completed:<rideId>`: the commission ledger already holds that event (it answers `duplicate: true`, which is
expected) and Wallet keys the journal by it, so the same call can be repeated safely.

Read the answer's `responseObject.wallet`:

| Answer | Meaning | Action |
|---|---|---|
| `SALE_BOOKED` | The Wallet SALE journal now exists; the rider was debited. | Done. |
| `SALES_JOURNAL_DISABLED` | Franchise still runs with its journal off. | Stop; fix `FRANCHISE_SALES_JOURNAL_ENABLED` and redeploy. |
| `SALE_REVERSED` | The event was reversed in the ledger. | Leave it; check the refund with the Wallet owner. |
| HTTP 409 `SALE_REFUSED` | Wallet refused (not enough balance, frozen wallet). | Back to the owner's decision in step 4. |
| HTTP 404 / 400 | No commission plan in force for that day / invalid data. | Fix the plan or the data, then repeat. |
| HTTP 5xx / timeout | Outage. | Repeat later; the call is idempotent. |

## 5. Verify

Run step 2 again and step 3: every re-posted ride must now have a `SALE` journal. Keep `rides.csv`, `journals.csv`,
`missing.txt` and the answers with the incident record. Ride's own rows are not changed (they were already `CLOSED`); nothing
in Ride needs to be updated.
