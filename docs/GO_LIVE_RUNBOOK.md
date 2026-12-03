# Go-live runbook: what to run, set and check before real traffic

Companion to `REMAINING_GAPS_PRIORITIZED.md` (P0 and P1-2). Everything below was built and tested locally only (H2, embedded Mongo, mocks). Nothing has run against a real PostgreSQL, MongoDB, Redis, Config service, IRCTC or Razorpay. Do the steps in order, on a copy or staging first.

## 0. Before anything

- [ ] Take a database backup (or a snapshot) for every service listed in section 1.
- [ ] Commit or branch the working tree. Part of this work already sits in commits titled "Privilge changes!"; check `git log` so you know exactly what is being deployed.
- [ ] Run each changed service's tests on the machine that builds it (`./gradlew test`). Services that depend on `Rider_ResilientClient` (which also provides the config client, as module `realboom-config-client`) need that build on the host before `docker build`; the Jenkins workspace needs only `Rider_ResilientClient` beside the service, no separate config-client checkout.
- [ ] GitNexus impact analysis could not run during this work (the index build and MCP server failed). Caller checks were done by search and tests only; re-run `detect_changes` before committing.

## 1. Database migrations (P0-1, P0-2)

Each one converts money columns from `DOUBLE PRECISION` to exact `NUMERIC`, rounding existing values (to 2 decimals for amounts, 4 for per-unit rates and promo values). None has run on a real PostgreSQL. A failed `ALTER` rolls the statement back, but a successful one rewrites the table, so allow for lock time on large tables.

| Service | Migration | Columns |
|---|---|---|
| Payment | V11, V12, V13 | wallet ledger, payments, refunds, payouts, deposits, incentives, split fare (done earlier) |
| Ride | V6 | `ride_requests.estimated_fare`, `final_fare`, `discount_amount`, `cancellation_fee`; `trip_history.final_fare` |
| Pricing | V4 | `fare_config_vehicle_rates`, `promo_codes`, `promo_code_usages`, `geo_zones` money and rate columns |
| DriverEarnings | V2 | `driver_payouts.requested_amount`, `driver_incentives.bonus_amount` |
| Customer | V5 | `corporate_accounts.credit_limit`, `used_credit`; `promo_codes`, `promo_code_usages` |

- [ ] Run each on a copy of production data first. Compare row counts and a few sums before and after (`SUM(final_fare)` should match to the cent).
- [ ] Deploy order within a service: migration and new code go out together (the new entities expect `NUMERIC`). JSON stays a plain number, so callers do not need to change.
- [ ] Rollback if needed: restore the backup, or `ALTER COLUMN ... TYPE DOUBLE PRECISION` per column (rounded values stay rounded).
- [ ] Known gap: `Rider_AdminAPI` analytics and finance still use `double` and a hard-coded 15% commission. Convert them after the commission decision (section 5). `Rider_BookingsAPI` is not being converted (to be deleted).
- [ ] UAM's `FlywayMigrationValidationTest` fails on H2 (`V2__add_api_client_allowed_ips_table.sql` uses Postgres `do $$`). The migration is probably fine on PostgreSQL, but run UAM against a real PostgreSQL to confirm.

## 2. Gateway privilege catalogue (P0-3)

The gateway lets a request through with no privilege check when the path is in the catalogue but no entry matches the HTTP method. 18 entries were corrected (`operation` set to `CREATE`, all POST endpoints): pricing 436-438, dispatch 448/449/454, ride 459-461, 470, 472-476, 480, 483, split-fare pay 497. Both `privilege.json` copies (`Rider_ApiGateway`, `Rider_UAM`) must stay identical; they currently are.

- [ ] Before deploying the gateway, confirm the CUSTOMER and DRIVER roles in every environment hold those 18 codes. A new install seeds them, but an existing role is only topped up when `STRUCTURAL_ROLE_PERMISSIONS_VERSION` is higher than the role's stored version; check the stored role, do not assume.
- [ ] Check service-to-service callers that go through the gateway and hit these 18 paths (for example Dispatch or Payment calling Ride). Any such caller must hold the code, or call the service directly. This was not checked.
- [ ] Not corrected, because no role holds them and each needs a decision: 471 `RIDE_ASSIGN_DRIVER`, 477 `RIDE_PAYMENT_RESULT_UPDATE` (Payment callback), 486 driver incentive calculate, 495 `RIDER_PAYMENT_REFUND`, 535 `WORKFLOW_TASK_COMPLETE`, plus the 29 admin POSTs and the other mismatches in `PRIVILEGE_CATALOG_AUDIT.md`. For these, grant the privilege to the right roles first, then correct the operation.
- [ ] Grant the new privileges (config 647-672, audit 673-679, NMS attempts 680-681, train admin 682-688, web batch 689-697) to the admin roles that need them, through UAM's role admin. SUPER_ADMIN gets all automatically. Until granted, only super admins can use the new screens.
- [ ] Wallet (`Rider_WalletService`, privileges 850-880, module `WALLET`): grant 850-852 (`WALLET_SELF_*`) to CUSTOMER and AGENT, 853-858 (`WALLET_AGENT_*`) to AGENT (and ASSOCIATE if agents use it), and the admin/finance/ops codes 859-880 per `docs/WALLET_LEDGER_SERVICE_DESIGN.md` §11. Until granted, nobody but SUPER_ADMIN can use the wallet. Deploy UAM (adds `WALLET` to `ModuleCategory`) together with the new `privilege.json`, or UAM's catalog seeding fails on the unknown module. Set `RIDER_WALLET_SERVICE_URL` on the gateway (e.g. `http://rider-walletservice:9121`) and create the `rider_wallet` database.
- [ ] Wallet web (`realboom-wallet-web`, standalone portal for agents and admins): deploy its Docker image (`--build-arg PROFILE=realboom`), add its public origin to the gateway `CORS_ORIGINS` and, if its gateway host differs from `src/environments`, to `connect-src` in `security-headers.conf`. Deploy Rider_AuditService with the `WALLET_WEB` channel first, or the portal's screen-view events are rejected.
- [ ] Matrimony on the wallet (`docs/WALLET_LEDGER_SERVICE_DESIGN.md` §9.3, §16):
  - Set `WALLET_SERVICE_URL` and `RIDER_INTERNAL_SERVICE_TOKEN` on matrimonial-api, and confirm the prices (`WALLET_PRICE_*`, `WALLET_REFERRAL_REWARD_AMOUNT`, each 10.00 by default).
  - Deploy Rider_WalletService before matrimonial-api: with the wallet down, every matrimony charge returns 503.
  - Decide whether to migrate the existing matrimony credit balances into the wallet. Credit packs are discontinued (410).
  - Create the commission rules in the wallet portal.
  - Build matrimonial-flutter with `--dart-define=PKM_GATEWAY_ORIGIN=<gateway origin>`.
- [ ] Privilege 697 (`PLATFORM_ELEVATED_ACCESS`): grant it to every admin role that must act on other users' payments or workflow tasks. Set `GATEWAY_FORWARD_KEY` on Payment and Workflow to the same value as the gateway, or those services will ignore the elevated header.

## 3. Secrets and credentials (P0-4)

- [ ] Rotate the Mongo password and the Razorpay test secret that were committed in `Rider_AdminAPI`, `Rider_ApiGateway` and `Rider_BookingsAPI` dev properties. The old values are still in git history.
- [ ] Set: `ADMIN_MONGO_URI`, `BOOKINGS_MONGO_URI`, `MONGO_URI`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` (the code no longer has defaults).
- [ ] One `JWT_SECRET` shared by the gateway and every service.

## 4. Live config (P1-2): optional, off by default

Seven services can read tunables from `Rider_ConfigService`: Dispatch, Ride, Location, Pricing, Workflow, Onboarding, Train. With `CONFIG_LIVE_ENABLED=false` (the default) nothing changes.

- [ ] Do not enable it until Config's values equal what each deployment runs today. Config seeds the catalogue defaults at first start; any property a deployment overrides by environment variable would be silently replaced.
- [ ] Set `RIDER_INTERNAL_SERVICE_TOKEN` in each service where live is on (same value Config's internal chain accepts). Workflow and Train had no such token; with live on and no token, they fail at startup.
- [ ] Enable one service at a time, starting with a LOW-risk one (Location, Pricing quote TTL), then watch. Ride's cancellation fee and start-OTP limits are HIGH risk in Config, so later changes to them need maker-checker approval.
- [ ] Not wired yet (HIGH risk): train fees, refund-auto, reconciliation and IRCTC OTP; UAM OTP and login lockout; payment gateway, fare verification and settlement delay; pricing night window; driver incentives. They need a separate rollout decision.

## 5. Decisions only you can make

- [ ] **P0-7:** staff MFA policy and new-user sign-up by OTP. UAM phone OTP cannot sign up new users; deleting `Rider_BookingsAPI` may remove sign-up if it handled registration. See `RIDER_VS_ADITYA_GAP_ANALYSIS.md` section 5.
- [ ] **P0-8:** platform commission is 20%, 10% and 15% in different places (AdminAPI hard-codes 15%). Pick one, seed it in the config service, then convert AdminAPI money to `BigDecimal`.
- [ ] Whether the driver wallet is a stored-value balance (blocks P1-3).
- [ ] Tax supplier of record for GST invoices (blocks P1-7).

## 6. Smoke checks after deploy

- [ ] A customer can request, a driver can accept, start (OTP) and complete a ride; fares show two decimals and the totals match the estimate plus any override.
- [ ] A cancellation from DRIVER_ARRIVING charges the configured fee.
- [ ] A promo code applies and the discount is rounded to the paisa.
- [ ] A POST on one of the 18 corrected endpoints without the privilege returns 403; with the role it works.
- [ ] Admin screens load for a non-super-admin role that was granted the new privileges.
- [ ] The communication log shows `uam` and `rider-dispatch` as the source of their messages.
- [ ] Logs show no `Privilege denied` warnings for the mobile apps' normal calls.
