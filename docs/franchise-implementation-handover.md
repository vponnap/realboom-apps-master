# Franchise model: implementation hand-over

Status: code written 2026-11-09 and 2026-11-10 on branch `master`, nothing committed. Companion to [franchise-gap-analysis.md](franchise-gap-analysis.md), which describes the starting point (its status table is **not** updated for the work below).

## 0. Read this first

- **Nothing here has been tested.** No unit, integration, e2e or UI test was written or run. Every change was only compiled (Java: `./gradlew compileJava compileTestJava`; Angular: `tsc --noEmit`). Flutter was **never compiled** (`flutter` failed to start in the build environment). Angular templates were never rendered.
- **No Flyway migration has been run.** Ten migrations (seven in matrimonial-api per database, three in the Franchise service) were written blind. Run them on a copy of production data first.
- **GitNexus impact analysis never ran.** The index reported "No indexed repositories" throughout, so the repo rule "impact before editing" was met only by text-searching callers. Run `gitnexus analyze` and `detect-changes --scope all` before committing.
- **Coverage rules in `CLAUDE.md` are not met.** New code has no tests, so the 70% floor and 90% target are not reached for what was touched. This was a stated choice ("I will do the testing manually").
- **Translations are AI-written** for hi, ta, te, kn, ml, ar (and or in Flutter and backend) and need native-speaker review.
- **Several defaults changed behaviour for existing users** (section 4). Read them before deploying.

## 1. What was built, by area

### 1.1 Privacy and contact masking (matrimonial-api, customer web, Flutter)
- `GET /profiles/{id}` no longer returns the owner's phone or email, whatever the privacy setting, payment or flag. It returns `managingAgent {agentUserId, name, phoneNumber, email}` instead (`OtherProfileResponse`, `ProfileService`, `ProfileController`).
- `ContactRevealService` is `@Deprecated` and unused. The `CONTACT_REVEAL` credit price, the `contactViews` plan field and `contact_reveals` rows are **not** removed.
- Free-text filter `ContactInfoDetector` (phone-like digit runs, spelled-out digits, e-mail, links, `@handles`) refuses text in `aboutMe`, chat (REST and WebSocket via `MessagingService`), success stories and complaint-free fields. Error `CONTACT_INFO_NOT_ALLOWED` (400).
- `InterestService` refuses interest when the receiver is agent-led (`forPair`).
- Browse limits (`BrowseRateLimiter`): profile views 40/min and 600/day, searches 30/min, photos 240/min per customer, 429 over the limit. Search page size capped at 50. Limits are in memory per instance.
- Success-story public list no longer returns `reviewerUserId` / `reviewNotes`.

### 1.2 Agent ownership, scoping and reassignment
- `customer_agent_assignments` (one current row per customer; null agent = franchise pool), backfilled from earliest referral. `CustomerAgentDirectory` reads the assignment first, referral as fallback (covers Mongo, which has no backfill).
- `POST /agent/franchise/agents/{agentUserId}/reassign-customers`, `PUT /agent/franchise/customers/{userId}/agent`. Screen: `/matrimony/agent/reassign` (user ids are typed by hand).
- **Per-agent scoping**: the token's `ownedFranchiseIds` / `agentFranchiseIds` claims are now parsed. A person who is an agent and owns no franchise sees only customers they manage (biodata, consent, media, proposals). Owners, HQ and services are not narrowed. Tokens without the agent claim are never narrowed.

### 1.3 Consent (DPDP) and onboarding
- `customer_consents` (purposes `PROFILE_CREATE`, `PROFILE_PUBLISH`, `CONTACT_VIA_AGENT`, `SUCCESS_STORY`; method OTP / SIGNED_FORM / IN_APP; notice version; withdrawal keeps the row).
- OTP goes to the mobile stored on the customer's account (never one the agent supplies). Endpoints under `/agent/customers/{userId}/consent/...` and `/consents`. Screen: `/matrimony/agent/consent`.
- Activation gate `app.customer-consent.required-for-activation` (**off**). When on, agent-created customers wait for `PROFILE_PUBLISH` consent and `addCustomer` no longer auto-activates.
- Duplicate mobile: `addCustomer` refuses (409 `DUPLICATE_MOBILE`) a mobile already in the organization. Index on `users.phone_number`.
- Same-picture warning: perceptual hash (`photo_hashes`, four 16-bit bands, distance <= 3). Agent photo uploads return `possibleDuplicates`; customers are never told. Only photos uploaded after deployment are compared.
- Agent portal uploads for a customer: photo, horoscope (PDF/JPEG/PNG to DMS, attached to biodata), partner preferences (`/agent/customers/{userId}/photos|horoscope|preference`). Screen: `/matrimony/agent/profile-media`. The preference save **replaces** all preferences with the form's fields.
- Activation also sends an SMS notice (no password in it; the email still carries the temporary password).

### 1.4 Lead pipeline and notifications
- Stage chain unchanged (`ProposalStage`). Handover works through reassignment: notifications look up each customer's current agent when sent.
- Pushes to the agents of both customers on every stage change (not to the actor), meeting reminder 24 h before, overdue alert when a customer request is not acted on in 24 h (`ProposalReminderJob`, `ProposalStageNotifier`). New columns on `franchise_proposals`.
- Pushes to customers (`INTRODUCTION_UPDATE`): meeting set, marriage fixed/confirmed (both), decline (requester only, without saying who declined). No names or contact in them.
- Agent dashboard `GET /agent/dashboard` and cards on the agent home screen. Funnel report `GET /agent/franchise/reports/funnel` and screen `/matrimony/agent/funnel` (counts by current stage, approximate for ended proposals, 5000-proposal cap, franchise ids only).

### 1.5 Success stories, ratings, complaints
- `POST /agent/franchise/proposals/{id}/success-story` (confirmed proposal, both customers' `SUCCESS_STORY` consent, proof document id). On HQ approval both profiles become `ReviewStatus.MARRIED` and disappear from search, matches, interest, favourites and detail. MySQL V60 alters the native `profiles.review_status` enum.
- Ratings (`POST /agent-ratings`, staff read `GET /agent/franchise/agents/{id}/ratings`) and complaints (`POST /complaints`, `GET /complaints/mine`, staff `GET/PUT /agent/franchise/complaints`; franchise first, HQ after 72 h or on escalation, hourly job).
- Screens: staff complaints and ratings (`matrimonial-web-ops`), customer "My agent" page (`matrimonial-web-customer`), Flutter "My agent" screen under Settings.

### 1.5a Commissions
- Success fee between two franchises: one ledger posting per franchise (`...:B` suffix for the second), second franchise gets `success-fee-side-b-percent` (default 50). Fee amount is still `0` (nothing booked until configured).
- **Franchise service `franchise.sales-journal.enabled` default flipped to `true`** to match ride and matrimony (fixes the audit's section 0 finding). Needs Wallet ready (section 4).

### 1.6 Franchise service
- Hierarchy: `franchise.parent_franchise_id` (V22), `FranchiseHierarchyService`, `PUT /franchise/{id}/parent`, `GET /franchise/{id}/hierarchy`, max depth 3, no loops. Optional `owner-sees-descendants` for token claims (off). Rider_Web page `/access-management/franchises/{id}/hierarchy`.
- `PINCODE` place type (V23), Indian pincodes validated as six digits (create, edit, CSV import). Not preloaded; matrimony and ride do not route by pincode.
- Agent KYC: `franchise_agent_kyc_document` (V24), admin and owner endpoints under `/franchise/{id}/agents/{memberId}/kyc...`, internal `GET /internal/agents/{userId}/kyc-status`. Rider_Web page `.../agents/{memberId}/kyc`. **Nothing requires a verified agent yet.**

## 2. Database migrations (never run)

| Service | MySQL | PostgreSQL | Content |
|---|---|---|---|
| matrimonial-api | V56 | V21 | `customer_agent_assignments` + backfill from referrals |
| matrimonial-api | V57 | V22 | `customer_consents` |
| matrimonial-api | V58 | V23 | index on `users.phone_number` |
| matrimonial-api | V59 | V24 | proposal reminder / SLA columns and indexes |
| matrimonial-api | V60 | V25 | `success_stories.proposal_id`, `proof_document_id`; MySQL also `profiles.review_status` enum + `MARRIED` |
| matrimonial-api | V61 | V26 | `agent_ratings`, `complaints` |
| matrimonial-api | V62 | V27 | `photo_hashes` |
| Rider_FranchiseService | V22 | | `franchise.parent_franchise_id` |
| Rider_FranchiseService | V23 | | `PINCODE` in two check constraints |
| Rider_FranchiseService | V24 | | `franchise_agent_kyc_document` |

Mongo (matrimonial default profile) gets matching documents and indexes but **no backfill**: assignments fall back to referrals.

## 3. New privileges (ids 1192 to 1217, both `privilege.json` copies, identical)

All are granted to SUPER_ADMIN only. **Grant them to roles** or the features return 403. `cmp` the two copies after any merge; `PrivilegeCatalogConventionsTest` has not been run.

| Id | Name | Who needs it |
|---|---|---|
| 1192 | MATRIMONY_FRANCHISE_CUSTOMER_AGENT_UPDATE | franchise owner, HQ |
| 1193 | MATRIMONY_FRANCHISE_AGENT_CUSTOMER_REASSIGN_CREATE | franchise owner, HQ |
| 1194 | MATRIMONY_AGENT_CUSTOMER_CONSENT_OTP_CREATE | AGENT, franchise |
| 1195 | MATRIMONY_AGENT_CUSTOMER_CONSENT_OTP_VERIFY_CREATE | AGENT, franchise |
| 1196 | MATRIMONY_AGENT_CUSTOMER_CONSENT_SIGNED_FORM_CREATE | AGENT, franchise |
| 1197 | MATRIMONY_AGENT_CUSTOMER_CONSENT_LIST | AGENT, franchise |
| 1198 | MATRIMONY_AGENT_CUSTOMER_CONSENT_DELETE | whoever records withdrawals |
| 1199 | MATRIMONY_AGENT_DASHBOARD_READ | AGENT |
| 1200 | MATRIMONY_FRANCHISE_PROPOSAL_SUCCESS_STORY_CREATE | AGENT, franchise |
| 1201 | MATRIMONY_AGENT_RATING_CREATE | **CUSTOMER** |
| 1202 | MATRIMONY_FRANCHISE_AGENT_RATING_LIST | franchise owner, HQ |
| 1203 | MATRIMONY_COMPLAINT_CREATE | **CUSTOMER** |
| 1204 | MATRIMONY_COMPLAINT_MINE_LIST | **CUSTOMER** |
| 1205 | MATRIMONY_FRANCHISE_COMPLAINT_LIST | franchise owner, HQ |
| 1206 | MATRIMONY_FRANCHISE_COMPLAINT_UPDATE | franchise owner, HQ |
| 1207 | MATRIMONY_FRANCHISE_FUNNEL_READ | franchise owner, HQ |
| 1208 | FRANCHISE_HIERARCHY_READ | HQ admin |
| 1209 | FRANCHISE_PARENT_UPDATE | HQ admin |
| 1210 | MATRIMONY_AGENT_CUSTOMER_PHOTO_CREATE | AGENT |
| 1211 | MATRIMONY_AGENT_CUSTOMER_HOROSCOPE_CREATE | AGENT |
| 1212 | MATRIMONY_AGENT_CUSTOMER_PREFERENCE_UPDATE | AGENT |
| 1213 | FRANCHISE_AGENT_KYC_READ | HQ admin |
| 1214 | FRANCHISE_AGENT_KYC_DOCUMENT_CREATE | HQ admin |
| 1215 | FRANCHISE_AGENT_KYC_DOCUMENT_REVIEW_UPDATE | HQ admin |
| 1216 | FRANCHISE_MINE_AGENT_KYC_READ | franchise owner |
| 1217 | FRANCHISE_MINE_AGENT_KYC_DOCUMENT_CREATE | franchise owner |

## 4. Settings and defaults

| Setting | Default | Notes |
|---|---|---|
| `app.franchise-matrimony.agent-led-engagement-enabled` | **true (was false)** | Only affects organizations whose UAM operating model is FRANCHISE, or HYBRID with a franchise. UAM is now on the interest/chat/profile-edit path for **every** organization (60 s cache); a UAM outage breaks those calls |
| `app.franchise-matrimony.agent-scoping-enabled` | **true** | Agents (owning no franchise) see only their own customers. Applies after their next sign-in |
| `franchise.sales-journal.enabled` (Franchise) | **true (was false)** | Wallet's `/internal/sales`, `SYS_SALES`, `SYS_OFFLINE_SALES` must be live first. Set `FRANCHISE_SALESJOURNAL_ENABLED=false` where Wallet is not ready. Run `GET /franchise/internal/ledger/sale-checks` over past sales |
| `app.customer-consent.required-for-activation` | false | Turn on after agents use the consent screen |
| `app.franchise-matrimony.success-fee-amount` | 0 | Nothing is booked until set |
| `app.franchise-matrimony.success-fee-side-b-percent` | 50 | Second franchise's share |
| `app.franchise-matrimony.first-response-hours` / `meeting-reminder-lead-hours` / `reminders-enabled` | 24 / 24 / true | Existing requests have no deadline |
| `app.complaints.franchise-response-hours` / `escalation-enabled` | 72 / true | |
| `app.browse-rate-limit.*` | enabled | in-memory, per instance |
| `app.photo-duplicates.enabled` / `max-distance` | true / 3 | capped at 3 |
| `franchise.hierarchy.owner-sees-descendants` / `max-depth` / `max-claim-ids` | false / 3 / 50 | |

Other behaviour changes: a mobile already registered in the organization is refused when an agent adds a customer; a married profile gets `MARRIED` (check the customer web and Flutter clients cope with the new status value); direct interest and chat are off for FRANCHISE organizations.

## 5. Deployment order and steps

1. Back up databases. Run the migrations on a copy and check row counts (assignments should match agent-referred customers).
2. Rebuild the shared library: `Rider-angular-common/build.sh`, then `npm install` in `Rider_Web`, `Rider_AdminWeb`, `matrimonial-web-ops`, `matrimonial-web-customer` (update the `integrity` of `node_modules/rou-shared-lib` in each `package-lock.json` if stale). Without this the new menu items do not appear.
3. Deploy in the repo's order: Eureka registry, **UAM** (new `privilege.json`; set each organization's operating model: FRANCHISE / DIRECT), **Rider_FranchiseService** (V22 to V24; confirm Wallet is ready or set the sales-journal env to false), gateway (new `privilege.json`), NMS and matrimonial-api, then the web apps and Flutter build.
4. Run `flutter gen-l10n`, `flutter analyze`, `flutter test`; fix what they report.
5. Grant the privileges in section 3, then switch on `required-for-activation` once agents use the consent screen.
6. Migrate existing customers (analysis section 8): create a house agent per organization and assign self-registered customers; run a consent campaign for existing customers.

## 6. Verification checklist (no automated tests exist for any of this)

Each slice's own manual checks were given when it was delivered. The ones that matter most before release:
- A customer's phone/email never appears in any customer-facing response (profile detail, search, matches, interests, chat, stories, notifications). Try a self-registered, an agent-added and a HYBRID customer.
- Agent A cannot open agent B's customer (biodata, consent, proposals, media); the franchise owner and HQ can. Reassigning moves access.
- Add customer, then consent OTP (SMS to the customer's number), then activation; with the gate on and off.
- Mobile duplicate, same-picture warning, browse limit (429), contact filter in `aboutMe` and chat.
- Proposal to confirmed marriage: stage pushes to both agents and both customers, meeting reminder, overdue alert, success story with consent and proof, approval hides both profiles, success fee posts one ledger entry per franchise.
- Complaint: customer files, franchise resolves or escalates, 72 h auto-escalation; rating once per agent.
- Franchise hierarchy: parent set, loop and depth refused, claim expansion with the setting on. Pincode create/import validation. Agent KYC verify/reject.
- Wallet journal exists for a sale with the sales-journal flag on.
- Run `PrivilegeCatalogConventionsTest` and `cmp` the two catalogs. Run each Flyway chain on blank MySQL and PostgreSQL databases.

## 7. Known gaps and things not done

- **Not built (waiting on business decisions)**, see the open questions in the analysis: agent share on matrimony sales (a recorded owner decision says none), master/state commission tier, TDS, GST invoices, franchise fee charging and renewal alerts, payout disbursement.
- **Not built (engineering):** gate on a verified agent KYC; agent and franchise pickers (reassign, ratings, complaints screens take user ids typed by hand); owner entry point to agent KYC; franchise names in reports (ids only); per-agent report; ops-feed or franchise-admin alerts for overdue requests; a customer-side screen refresh when a complaint changes; backfill of photo hashes; public (unauthenticated) success-story page; unhide button for ops beyond re-approving a profile; contact-reveal data cleanup; demand alerts for pincodes; Mongo backfill of assignments.
- **QA catalog:** the agent KYC route has two ids and cannot be expressed in the one-`{id}` catalog format, so it has no screen row. Other new screens have rows (`ROU_MO_024` to `ROU_MO_029`, `ROU_MC_024`, `ROU_RW_079`).
- **Audit trail:** the new screens are reported by the existing screen-view mechanism; agent KYC reviews and complaint actions have no domain audit events.
- **`CLAUDE.md` rules not satisfied:** tests and coverage, i18n parity checks by script, Java test conventions (clock injection in places uses `Instant.now()` as the surrounding code does), impact analysis. A few existing tests were edited only so the test build compiles (`AgentServiceTest`, `ProfileServiceTest`, `ProfileControllerTest`, `PhotoControllerTest`, `FranchiseProposalServiceTest`, `FranchiseCustomerAccessTest`, `CustomerActivationServiceTest`); several others may fail at runtime and were not run, in particular tests of the removed contact reveal in `ProfileService`.
- **Windows tooling note:** several files were rewritten with LF endings; Git normalises line endings, but expect CRLF warnings.

## 8. Where things are

- Backend: `matrimonial-api/src/main/java/com/matrimonial/api/` (new packages `service/quality`, `service/agent`, `controller/quality`, `controller/agent`, `controller/franchise`; `util/ContactInfoDetector`, `util/PhotoHasher`), `Rider_FranchiseService/src/main/java/com/railcab/franchise/`.
- Staff UI: `matrimonial-web-ops/src/app/agent/` (consent, reassign, quality, reports, customers, dashboard); `Rider_Web/src/app/access-management/franchises/` and `franchise-onboarding/` (hierarchy, agent KYC).
- Customer UI: `matrimonial-web-customer/src/app/features/my-agent/`, `.../members/detail/member-detail.html`; Flutter `matrimonial-flutter/lib/features/agent_feedback/`, `profile_detail_screen.dart`.
- Privileges: `Rider_ApiGateway/src/main/resources/privilege.json` and the identical `Rider_UAM` copy.
