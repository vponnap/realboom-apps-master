# Matrimony → Enterprise platform: audit and phased plan

Status: draft from a read-only audit of `matrimonial-api` (CLAUDE.md, package layout, build.gradle, migrations).
The Rider shared services (UAM, DMS, NMS, Search, Onboarding, Payment, Audit) were **not** inspected yet. Step 0 below does that.

## 1. What matrimonial-api is today

A feature-rich Spring Boot 3.3 / Java 21 monolith (~900 files, 36 Flyway migrations), dual persistence (Mongo default, MySQL), with these concerns built in-house:

| Concern | Today in matrimonial-api | Rider shared service | Overlap |
|---|---|---|---|
| Identity, JWT, refresh tokens, sessions, TOTP, Google login, roles CUSTOMER/OPS, account lifecycle | `service/auth`, `service/account`, `config/Jwt*`, `User`, `UserSession` | UAM | High |
| Authorization | `@PreAuthorize hasRole('OPS')`, `/api/ops/**` | Gateway + `privilege.json` | High (model differs) |
| File storage | `FileStorageService` (Mongo bytes), photo blur, avatar | DMS | Medium (clean seam already exists) |
| Email / SMS / push | `service/mail`, `service/sms` (Digimiles, Twilio), `FcmNotificationService`, `DeviceToken` | NMS | Medium (seams exist) |
| Payments | `service/payment` (PayU, Razorpay, Toucan), subscriptions, credits, refunds | PaymentService | Medium |
| Search | `service/search`, `ProfileSearchCriteria` (repository-level filters, in-memory scoring) | Search API (not built yet) | Low, do last |
| Audit | `AuditLog`, login audit | AuditService | Medium |
| Config | `PlatformConfigService`, `OperationalSettings` | ConfigService | Low |
| Onboarding / KYC | profile review queue, photo and phone verification, agents, offline onboarding fee | OnboardingService, WorkflowService | Medium |
| Rate limiting | in-memory Bucket4j (single instance) | Gateway | Medium |
| i18n | EN/HI/TE/KN/ML/TA/OR bundles | Rider i18n convention (en,hi,ta,te,kn,ml,ar) | Partial: `or` vs `ar` differ |

Matrimony-only domain that stays in matrimonial-api: profiles, preferences, matching, interests, messaging (STOMP), blocks/reports, success stories, referrals, RM cases, match digests.

## 2. Key findings

1. **The seams are good.** `FileStorageService`, `NotificationService`, `EmailService`, SMS providers and payment gateways are all behind interfaces, so DMS/NMS/Payment can be adopted by adding adapter implementations, not rewriting callers.
2. **Auth is the hard part.** Matrimony's own JWT carries `roles` and `iat`, the filter reads `User` on every request (`tokensValidAfter`), WebSocket auth validates the same JWT, and Flutter relies on the refresh-token flow. Replacing it with UAM touches every client.
3. **Roles do not map one to one.** `CUSTOMER`/`OPS` is coarse. Rider is privilege-based (gateway-enforced). The matrimony `/api/ops/**` surface needs `privilege.json` entries and role grants.
4. **Not clean-architecture.** The layout is layered (controller/service/repository), not domain/application/adapter. The Rider CLAUDE.md applies that standard to *new and touched* code only, so keep the existing layout and apply it to new adapters.
5. **Dual persistence is an extra tax.** Every new persisted thing is written four times (domain, document, entity, mapper) plus a Flyway migration.
6. **`matrimonial-web-customer` is empty**, so the customer web app is a greenfield build.
7. **Single-instance assumptions**: in-memory rate limiter, simple STOMP broker. Both need replacing for enterprise scale (gateway limiter, broker relay).
8. **Search API is on the "pending" list** in `working_services.md`.

## 3. Integration principle: additive only

To honour "do not modify existing functionality":

- Rider services are consumed **only through their published APIs, via the gateway and `Rider_ResilientClient`**. No Rider service code is changed.
- Permitted additive changes to shared config (list them in the hand-over for approval): new `privilege.json` entries (both copies, byte-identical), new UAM roles/permission keys, new NMS templates, new DMS document types, new ConfigService keys.
- Inside matrimonial-api each swap sits behind a feature flag / Spring profile (e.g. `app.platform.auth=local|uam`), so the legacy path keeps working until cut-over. The existing `@Profile("mongo"|"mysql")` convention is followed: positive names, no negation.

## 4. Phases

**Phase 0 – Discovery (1 week)**
Read UAM, DMS, NMS, Payment, Onboarding, Audit, Search APIs. Produce the contract matrix (what matrimony needs vs what Rider offers) and a gap list. Decide tenancy: one UAM realm with a `matrimony` brand/service slug vs separate tenant.

**Phase 1 – Platform plumbing (2 weeks)**
Route matrimony through the API gateway; register in the service registry; add `privilege.json` entries for matrimony endpoints; correlation id propagation; audit-event feed; add `Rider_ResilientClient` to matrimonial-api.

**Phase 2 – Notifications and files (3 weeks, can run in parallel with 3)**
- NMS adapter behind `NotificationService`/`EmailService`/SMS, with origin metadata (source service, template code, entity id, correlation id). Move email templates to NMS templates. Keep FCM token registry decision explicit (NMS vs local `DeviceToken`).
- DMS adapter behind `FileStorageService`. Migrate existing Mongo/MySQL media with a one-off job. Keep photo blur/gating in matrimony (domain rule), serve bytes from DMS.

**Phase 3 – Identity (2 weeks)**
Greenfield: there are no existing users, so no data migration, no dual-mode flag and no cut-over/rollback.
- Remove matrimony's own login/JWT issuing. UAM issues tokens; matrimony validates them (gateway headers or JWT verification) and maps UAM user id → matrimony `userId`.
- Refresh-token flow, WebSocket STOMP CONNECT auth, mandatory ops TOTP and account deactivate/delete mapped to UAM.
- Ops roles → UAM roles + privileges; replace `hasRole` checks with gateway privilege enforcement.
- Flutter and ops web updated to the new login.

**Phase 4 – Payment, onboarding, config (4 weeks)**
Payment gateways delegated to PaymentService (keep subscriptions/credits/boost domain in matrimony). Profile review queue and agent/offline onboarding mapped to OnboardingService/WorkflowService. Platform config options to ConfigService where it fits.

**Phase 5 – Search (4–6 weeks, depends on Search API maturity)**
Define a generic Search API contract (index, filter, sort, paginate, facets). Index approved profiles (domain event → indexer). Keep the in-memory scoring/matching in matrimony. Fixes known gaps (short pages after block filtering, no total counts).

**Phase 6 – Enterprise hardening (2–3 weeks, overlaps 3–5)**
Screen-view audit events and screen keys for the Flutter app and ops web. Replace single-instance pieces (rate limiting, STOMP relay). Observability, load test, security review, runbook.
Out of scope for now: `matrimonial-web-customer` (the customer web app) is deferred.

Critical path: 0 → 1 → 3 → 5. Realistic total about 2.5–3 months with 3–4 engineers manually, or about 5–8 weeks with 1–2 engineers using Claude Code.

## 5. MVP cut (about 4–6 weeks manual, 3–4 with Claude Code)

Phases 0, 1, 2 and 3 (auth via UAM for everyone, since there is no migration to defer), plus gateway, audit and NMS/DMS. Payment, onboarding, search and hardening follow.

## 5a. Decisions taken and findings from reading the Rider services

- **Onboarding**: add a `MATRIMONY_MEMBER` applicant type to `Rider_OnboardingService` (own schema + workflow process). Provisioning today is `AccountProvisioningService` → `UserProvisioningClient.registerUamUser` then a per-type profile call. Matrimony needs one new branch that calls a new internal matrimonial-api "create profile" endpoint (idempotent, "already exists" = success, same contract as customer/driver). `SubmissionReference` and `ApplicantNotifier.typeName` get a prefix/label for the new type.
- **NMS**: new `MATRIMONY_ONBOARDING_{RECEIVED,RETURNED,APPROVED,REJECTED}` events with their own seeds on EMAIL, SMS, IN_APP, FCM_PUSH in 7 languages. Existing Rider templates are untouched (they hardcode "RailCab"). SMS wording needs DLT approval before SMS is enabled. Non-English text is AI-written and needs native-speaker review.
- **Identity across applications** (owner requirement): one UAM identity, many applications. Agents and associates of the RealBoom organisation get matrimony access by default; customers get access only to the applications they hold; a user may reuse the same credentials in other applications; ops configure all of this in the web admin.
  - UAM already has an `application` module (code, SSO enabled, MFA required, auth mode, base URL) with CRUD, but **no user-to-application grant and no login-time check**: `applicationId` appears only in audit, preferences and permissions.
  - This is therefore a new UAM feature, not config: application-access grants (user, role/group and default-by-organisation), enforcement at login/token issue (an `apps` claim or an application-scoped token), a login `applicationCode`, an AdminWeb screen, `privilege.json` entries, and an audit trail. It replaces the earlier "add MATRIMONY_MEMBER user type" idea.
  - Estimate: about 2–3 weeks manual, 1–2 with Claude Code. Needed before matrimony login can be switched to UAM.

## 6. Decisions needed from the owner

1. One UAM tenant for Rider and matrimony, or separate?
2. ~~Customer identity migration~~ Resolved: no existing customers, so no migration. Customer web app deferred.
3. i18n: keep Odia (`or`) and drop Arabic (`ar`), or align to the Rider seven?
4. Mongo only, or keep Mongo + MySQL dual mode for enterprise?
5. Who owns the shared-file changes (`privilege.json`, UAM roles), and may those be additive-only?
6. Is Search API to be finished first, or does matrimony keep its own search for release 1?
