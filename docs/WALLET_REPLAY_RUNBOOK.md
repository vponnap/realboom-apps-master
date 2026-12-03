# Wallet replay runbook (matrimony postings that never reached the wallet)

Purpose: post, exactly once, the offline collections and referral rewards that matrimonial-api could not post because it
called `localhost` for the wallet and then got "Authentication required" (both fixed in configuration).
Known backlog: 2 offline collections, 3 referral rewards. Nothing here touches a database by itself; every SQL file is
read-only and the replay goes through the normal wallet API.

## How a missing posting is identified

Matrimony has no "unposted" flag, outbox or retry table. The original code logged `WALLET LEDGER NOT POSTED` /
`REFERRAL REWARD NOT DELIVERED` with the key and moved on. So:

| Kind | Candidate in the matrimony DB | Wallet call (same as the original) | Idempotency-Key |
|---|---|---|---|
| Offline collection | `payment_transactions`: `gateway_type=OFFLINE`, `type=ONBOARDING_FEE`, status PENDING/SUCCEEDED, `gateway_reference` ends `collected by agent <userId>` (fees "paid to the team" are never posted) | `POST /api/v1/wallet/internal/offline-collections` `{collectorUserId, appCode, amount, note="<MODE> collected by <agent>", referenceType=MATRIMONY_ONBOARDING_FEE, referenceId=<profileId>}` | `MATRIMONY:OFFLINE_COLLECTION:<profileId>` |
| Referral reward, agent | `referrals.reward_credits IS NULL`, `agent_user_id` set, referred user `ACTIVE` | `POST .../internal/agent-links` (idempotent) then `POST .../internal/agent-activations` `{customerUserId, appCode, referenceId=<referredUserId>}` | `MATRIMONY:ACTIVATION:<referredUserId>` |
| Referral reward, customer | `referrals.reward_credits IS NULL`, `referrer_profile_id` set, referred user `ACTIVE`, Operational Settings customer reward credits > 0 | `POST .../internal/grants` `{userId=<referrer user>, appCode, amount = referral-reward-amount x credits, referenceType=MATRIMONY_REFERRAL, referenceId=<referralId>}` | `MATRIMONY:REFERRAL:<referralId>` |

Whether a candidate is really missing is decided in the **wallet** DB: it holds one journal per
`(tenant_id, idempotency_scope='SERVICE', idempotency_key)`. No journal for the key = missing.

Application code: `PASUPU_KUMKUMA_MATRIMONY_APP` (matrimony `WALLET_APP_CODE`, the default). The legacy wallet app row
`MATRIMONY` kept by wallet migration V8 is **not** used; it only exists because old data references it. Organization:
the matrimony client sends no `X-Tenant-Id`, so the wallet uses its default tenant (`WALLET_DEFAULT_TENANT`, `default`).
The replay runs through the same client, so it lands in the same organization as the original calls would have.

## What could double-post, and how it is prevented

1. **Same key, same request** (normal retry): the wallet returns the original journal with `replayed=true`; nothing is added.
   The tool reports `ALREADY_POSTED`.
2. **Same key, different request** (amount, collector, note or app code differ from an earlier posting): the wallet refuses
   with `IDEMPOTENCY_CONFLICT`; nothing is added. Reported `CONFLICT`: it means the posting probably already exists, investigate.
3. **Different key for the same business object** (someone already granted/collected it by hand, or an older code version
   used another key): NOT detectable by the wallet. This is the one real risk. Prevented by pre-check B in
   `scripts/wallet-replay/02_wallet_check.sql` (look up the reference ids regardless of key). Do not skip it.
4. **Wrong organization** (replaying into a tenant other than the original): the wallet would treat the key as new. The tool
   uses the matrimony API's own wallet client and config, so do not call the wallet directly with another `X-Tenant-Id`.
5. **Two operators at once**: the wallet re-checks the key under the account lock and has a unique constraint, so one wins
   and the other gets `replayed=true`.
6. **Referral already marked rewarded** (`reward_credits` not null): skipped by the tool. After a successful replay the
   referral is marked rewarded exactly as the normal path does, so the next run skips it.
7. The tool only touches ids you name (max 50 per kind), never scans, and is a dry run unless `"dryRun": false`.

## Steps

### 1. Pre-checks (nothing is changed)
1. Confirm the fixes are live: matrimony `WALLET_BASE_URL` points at the wallet, `RIDER_INTERNAL_SERVICE_TOKEN` equals the
   wallet's, and `WALLET_APP_CODE` is unset or `PASUPU_KUMKUMA_MATRIMONY_APP`. Make a harmless call, e.g. a normal action that
   reads the wallet balance, and check no `Authentication required` appears in the matrimony log.
2. Deploy a matrimonial-api build containing this change and the gateway/UAM `privilege.json` entry
   `MATRIMONY_WALLET_REPLAY_CREATE` (id 997). It is granted to nobody except SUPER_ADMIN; grant it to the person who runs the replay.
3. In the wallet admin, check the app `PASUPU_KUMKUMA_MATRIMONY_APP` is enabled and may issue credits (needed for customer referral grants),
   and that a commission rule `CUSTOMER_ACTIVATION` exists if agent referrals should pay (otherwise the wallet pays nothing; the tool says so).
4. Matrimony DB (read-only session): run `scripts/wallet-replay/01_matrimony_candidates.sql`. Expect the 2 collections and 3
   referrals among the rows (more rows is normal: they include already-posted ones). Save the output.
5. Wallet DB (read-only session): edit and run `scripts/wallet-replay/02_wallet_check.sql`:
   - A: every candidate key must show `MISSING` for what you will replay; `ALREADY POSTED` ones are dropped from the list.
   - B: must return **no rows** for the ids you will replay. Any row = stop and ask the owner.
   - C: the app is present/enabled.
   - D: save the balances (BEFORE snapshot).
6. If the amount of a SUCCEEDED collection may have been edited by Ops when settling, compare it with the agent's own record.

### 2. Dry run (default, sends nothing to the wallet)
```
curl -sS -X POST "$GATEWAY/api/v1/matrimony/ops/wallet-replay" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"offlineCollectionProfileIds":["<profileId1>","<profileId2>"],
       "referredUserIds":["<referredUserId1>","<referredUserId2>","<referredUserId3>"]}'
```
Expected: `"dryRun": true`, every item `WOULD_POST`, with `idempotencyKey` equal to the key from the SQL and `call` showing
collector, amount, app code and reference. Items `SKIPPED` explain why (not an agent collection, customer not active, reward
switched off in Operational Settings, already marked rewarded, other organization). Fix those before executing; do not
execute while an item you expect is not `WOULD_POST`.

### 3. Execute
Same body plus `"dryRun": false`. Expected per item: `POSTED` with a `journalId`. Statuses:

| Status | Meaning | Action |
|---|---|---|
| POSTED | wallet accepted a new posting; audit entry `WALLET_POSTING_REPLAYED` written | verify (step 4) |
| ALREADY_POSTED | wallet already had it (`replayed=true`); the referral is now marked rewarded | none |
| CONFLICT | key exists with a different request | do NOT retry; find the existing journal (SQL A) and compare |
| FAILED | wallet unreachable/refused; nothing was added | fix cause, run the same request again (safe) |
| SKIPPED | not owed / not eligible | read `detail` |

A POSTED agent referral with "paid no commission" means the wallet has no link or no `CUSTOMER_ACTIVATION` rule: the referral
is marked rewarded with 0 credits, exactly like the live path. Add the rule first if commission is expected, then
this referral can no longer be replayed by the tool (it is marked): raise it with the owner.

### 4. Verify
1. Run `02_wallet_check.sql` A again: every replayed key now has a journal; section E shows the journals with balanced
   debit/credit entries.
2. Section D again: collector cash-in-hand moved by the collection amount (debited), app revenue credited by the same amount;
   each customer referrer's wallet is up by the grant amount; the agent's commission account by the commission.
3. Run 01 query 2 again: the rewarded referrals no longer appear. Run the tool once more in dry run: those items are now `SKIPPED` or `ALREADY_POSTED`
   (a repeat is a no-op).
4. The AdminWeb audit screen shows the gateway call and the `WALLET_POSTING_REPLAYED` entries.

### Rollback / when a posting is wrong or fails
- Never delete journals: the ledger is append-only. A wrong collection is corrected in the wallet by its own reversal /
  write-off / adjustment features, approved per the wallet's maker-checker rules; a wrong grant by a reversal. Ask the
  wallet admin; do not repeat the replay with other numbers (that would hit CONFLICT or, with a new key, double-post).
- FAILED items: nothing was posted. Read `detail`, fix (token, app disabled, network), re-run the identical request.
- Never call the wallet directly with hand-made keys for these items; if you must, use exactly the keys above.

## What the owner must do
1. Review and approve the new privilege `MATRIMONY_WALLET_REPLAY_CREATE` (id 997, CREATE, both `privilege.json` copies) and grant it to the operator.
2. Deploy matrimonial-api with this change; follow steps 1-4; keep the saved SQL outputs and the tool response with the ticket.
3. Remove the privilege grant afterwards if the replay is a one-off.
4. AI-written text note: nothing user-facing was added (no screen, no i18n).
