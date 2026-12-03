# Matrimony franchise model: gap analysis and implementation plan

Status: read-only analysis, written 2026-11-09 from `master` (working tree has an unrelated `Default.json` change). No code was modified.

How this was produced: four parallel code reads (matrimonial-api flow, matrimonial-api privacy, Rider_FranchiseService/UAM/Wallet/NMS, the three matrimony front ends). The privacy headline (finding P-1) was re-verified by hand in `ProfileService.java:243-246`, `ProfileController.java:131-147` and `application.properties:205`. All other line numbers come from the agents' reads and are approximate (marked `~`); re-check before editing. Items an agent could not confirm are labelled **unclear**, not guessed.

**Important context:** the platform is NOT a plain company-run system. A broker-led franchise flow for matrimony already exists in code but is switched **off by default**. This analysis therefore measures "what exists but is off or incomplete" as well as "what is missing". Existing docs: `FRANCHISE_AUDIT.md`, `FRANCHISE_PLAN.md`, `FRANCHISE_MODEL_SPEC.md`, `OPERATING_MODEL_DESIGN.md`, `MATRIMONY_SELF_REGISTRATION_DESIGN.md`. Where they disagree with code, this document follows the code.

Abbreviations: **MA** = `matrimonial-api/src/main/java/com/matrimonial/api/`; **FS** = `Rider_FranchiseService/src/main/java/com/railcab/franchise/`; **WO** = `matrimonial-web-ops/src/app/`; **WC** = `matrimonial-web-customer/src/app/`.

---

## 1. Executive summary

**Readiness against the target flow: roughly 40% overall, but very uneven.**

| Area | Rough readiness | Why |
|---|---|---|
| Agent-led onboarding (steps 1-2) | ~65% | Agent creates the customer through UAM, profile, fee, activation all exist. Missing: photos/preferences in the agent UI, customer OTP, DPDP consent, duplicate checks, SMS credential delivery. |
| Contact masking (steps 3-5) | ~15% | **Backend still returns the customer's phone and email to other customers, and sells that as a paid feature.** The protective "agent-led" mode is off by default and there is no "managing agent contact" in any customer-facing DTO. |
| Lead pipeline, meetings (step 6) | ~55% | `FranchiseProposal` with 11 stages, two-franchise support and an event trail exist. Missing: reminders, SLA, handover, "agent contacted" stage, lead dashboards. |
| Success story (step 7) | ~30% | Stories are member-submitted and ops-approved; marriage confirmation exists on proposals but is not linked to stories, no proof, no consent, no auto-hide. |
| Franchise hierarchy, territory, KYC | ~50% | Flat franchise with legal profile, KYC, bank, agreement and activation gate. No parent/master level, no pincode, no agent KYC, exclusivity unclear. |
| Commercials | ~45% | Commission plans, offline collection, Wallet exist. Franchise fee never charged, no master tier, no TDS, no GST invoices, no payout disbursement, and a critical sales-journal default mismatch. |
| Dashboards, ratings, complaints | ~15% | Org-wide ops analytics only. |

**Top 10 gaps (in order of launch risk):**

1. **P0, privacy:** `GET /profiles/{id}` returns the owner's `phoneNumber` and `email` to other customers (`ProfileService.java:243-246`), unless agent-led mode is on, which it is not by default (`application.properties:205`, flag `MATRIMONY_AGENT_LED_ENGAGEMENT_ENABLED=false`). Protection depends on UAM's per-organization operating model, so a DIRECT/unknown model, or a HYBRID user with no franchise, is unprotected.
2. **P0, privacy:** contact reveal is a sold product (`ContactRevealService`, plan field `contactViews`, wallet `CONTACT_REVEAL`). This is the opposite of the franchise rule.
3. **P0, privacy:** no phone/email filter in `aboutMe`, chat (REST and WebSocket), or success-story text. Customers can bypass the agent by typing a number.
4. **P0:** no "managing agent" on a customer or profile. The only link is `Referral.agentUserId`; `User.franchiseId` is franchise-level only. So "show the agent's name/phone/email" cannot be built without a data model change. `FranchiseAgentContact` has no name field and is staff-facing.
5. **P0:** no DPDP consent record for the customer (timestamp, method, notice version) and no OTP verification of the mobile an agent typed. Only franchise biodata has a consent block (`FranchiseBiodata.consentAt/consentMode`), and its "OTP" mode is only a label.
6. **P0:** no agent deactivation or customer reassignment (`FranchiseService.takeOutAgent` only sets `REMOVED`).
7. **P0:** data scoping is franchise-wide, not agent-wide: anyone with the franchise in their `franchiseIds` token claim sees all of that franchise's customers.
8. **P0 (money):** sales-journal default mismatch (`FRANCHISE_AUDIT.md` section 0): matrimony posts with the journal on, Franchise has it off, so offline collections can be treated as booked while no Wallet journal is written. Fix before any commercial rollout.
9. **P1:** no franchise hierarchy (no parent franchise, no master roll-up commission, no pincode territory), no agent-level KYC.
10. **P1:** no meeting reminders, lead SLA, agent ratings, complaint/escalation flow, franchise or agent dashboard, TDS, GST invoices.

**Recommended Phase 1 scope (MVP):** (a) make contact masking unconditional and add `managingAgent` to the profile response; (b) retire contact reveal; (c) free-text contact filter; (d) managing-agent and consent data model with customer OTP verification; (e) agent deactivation with reassignment and agent-level scoping; (f) switch agent-led engagement on for franchise organizations and fix the sales-journal default; (g) a minimal parent link on franchises (State -> District) only if a master tier is a launch requirement (see open questions).

---

## 2. Current system overview

### 2.1 Stack and modules
- Backend microservices (Java 21, Spring Boot, Gradle composite build with `Rider_ResilientClient`), Eureka registry, `Rider_ApiGateway` enforcing `privilege.json` (1159 entries; method must match `operation`), JWT from `Rider_UAM` with `tenantId`, `apps` and `franchiseIds` claims.
- **matrimonial-api** (MongoDB default, or MySQL/PostgreSQL via Flyway; MySQL V1-V55, PostgreSQL V1-V13). Owns profiles, interests, matches, agent customers, broker-led proposals, success stories, payment attempts, sales.
- **Rider_UAM** owns identity, roles, tenants, memberships, `privilege.json`. matrimonial-api mirrors users (`UamUserMirror`) and provisions customers through `UamProvisioningClient`.
- **Rider_FranchiseService** (Java 21, plain JDBC on PostgreSQL, 21 Flyway migrations V1-V21; the README's "V1-V4" is stale): franchises, locations, plans, legal profile, KYC, bank, agreement, commission plans, a parallel commission ledger, payouts.
- **Rider_WalletService** (money has one writer), **Rider_PaymentService** (gateway), **Rider_NMS** (EMAIL, SMS, WHATSAPP, FCM_PUSH, IN_APP, VOICE), **Rider_DMS** (files), **Rider_WorkflowService** (review tickets), **Rider_AuditService**, **Rider_SearchAPI**.
- Front ends: `matrimonial-web-customer` (Angular standalone), `matrimonial-web-ops` (Angular, federated into `Rider_Web` at `/matrimony`, includes the agent portal at `/matrimony/agent`), `matrimonial-flutter` (customer), `Rider_Web` (franchise owner/agent money screens, franchise/location/package admin), `Rider_AdminWeb` (HQ commission plans, payout rules, ledger).

### 2.2 The current flows as implemented
There are three coexisting flows:

1. **Self-registration (company-run):** the customer signs up, a profile is created (`ProfileProvisioningService.provision`), goes to review (`ReviewStatus` PENDING_REVIEW -> APPROVED/REJECTED via `OpsProfileReviewController`, optionally through `Rider_WorkflowService`), then activation (`OpsCustomerActivationController`). The customer searches, sends interest (`InterestService`), mutual match on accept, then chat. The customer can pay (subscription, credits) and **buy contact reveal**.
2. **Agent-led onboarding:** an agent signs in with a UAM account (role AGENT). `POST /agent/customers` (`AgentService.addCustomer`, ~161-230) validates fee consent and mode, resolves the franchise, normalises the mobile, has UAM create the login with a temporary password (`UamProvisioningClient.provisionCustomer`), mirrors the user, tags `User.franchiseId`, saves a `Referral` (agent link), creates the profile, optionally skips review (`profileReviewRequired`), records the offline fee, and activates unless approval is required. On activation `AccountActivationNotifier` emails the sign-in details (email only).
3. **Broker-led introduction (`FranchiseProposal`):** the flow in `FranchiseMatrimonyController` (`/agent/franchise/**`): biodata with consent, proposals through 11 stages, two-sided confirmation, success fee booked through the franchise ledger. When `agent-led-engagement-enabled` is true, a customer's "send interest" is diverted into `AgentRequestService.requestAsInterest`, which creates a proposal in stage REQUESTED and notifies the agents (no interest is sent to the other customer, no credit spent). **This is off by default.**

Money: gateway purchases and offline fees become `matrimony_sales`, posted by `MatrimonySalesJournalJob` to `Rider_FranchiseService /internal/ledger/postings`, which splits by commission plan and books one Wallet `SALE`. A matrimony sale never names an agent (owner decision), so the AGENT line goes to `SYS_UNASSIGNED_SHARES` or the plan's remainder party.

---

## 3. Requirement-to-code mapping

Status: **Exists** (file evidence), **Partial**, **Missing**. "Off" means implemented but disabled by default.

### 3.1 Target flow (section 1 of the brief)

| # | Requirement | Status | Evidence | Notes |
|---|---|---|---|---|
| 1 | Customers onboarded only through an agent; agent enters details, photos, horoscope, preferences | **Partial** | `AgentController` `POST /agent/customers`; `AgentService.addCustomer`; WO `agent/add-customer/add-customer.ts` (schema-driven form from Rider_OnboardingService); WO `agent/franchise/biodata/agent-biodata.html` | Self-registration is still open (`SelfRegistrationConfigController`, `WC auth/register`), so "only through an agent" is a configuration decision, not enforced. Agent UI has **no photo upload, no preferences step**; horoscope is a free-text document id, no upload widget. |
| 2 | Login created and credentials shared | **Partial** | `UamProvisioningClient.provisionCustomer`, `issueTemporaryPassword`; `AccountActivationNotifier.notifyActivated` (EMAIL via NMS, event `ACCOUNT_ACTIVATED`) | Email only; no email means nothing is sent; no SMS/WhatsApp; no delivery to the agent as fallback. Forced password change exists in the UI (`WC auth/change-password`, `auth.guard.ts`) and as `User.forcePasswordChange`; whether UAM enforces it for provisioned accounts is **unclear**. |
| 3 | Customer logs in and browses | **Exists** | `WC features/search`, `members/:id`; `ProfileSearchService`; Flutter `search`, `matches` | |
| 4 | Another customer's mobile/email never exposed | **Missing (leaks)** | `ProfileService.java:243-246`, `ProfileController.java:131-147`, `dto/OtherProfileResponse.java:63-64` | See section 4. |
| 5 | Click photo/Contact shows the managing agent's name, phone, email | **Missing** | No `managingAgent` in `OtherProfileResponse` or `AgentRequestResponse`; `FranchiseAgentContact` (staff-facing, no name); WC `member-detail.html` shows "Ask my agent" and request status only; no agent contact panel (grep of agentContact/managedBy/agentName found nothing) | Strings say "Contact your agent" but no widget shows phone/email. |
| 6a | Interested customer contacts the agent; agent liaises with both parties and other agent | **Partial (off by default)** | `AgentRequestService.requestAsInterest`, `FranchiseProposalService`, `FranchiseProposal.franchiseId/franchiseBId`, `CustomerAgentDirectory`, `notifyAgents` (Ops notification + push to agent) | Gated by `app.franchise-matrimony.agent-led-engagement-enabled=false` and UAM operating model. |
| 6b | Agent arranges a meeting | **Partial** | `ProposalStage.MEETING_SET/MET`; `meetingAt`, `meetingVenue`; WO `agent-proposal-detail.*` | No reminders, no standalone meetings screen, no calendar. |
| 7 | Agent records success story | **Partial** | `ProposalStage.CONFIRMED` + two-sided confirmation (`confirmedAAt/B...`), `FranchiseCommissionService`; separate `SuccessStoryService` (member-submitted, mutual-match required, ops-approved) | The two are not linked: CONFIRMED does not create a story, hide profiles or ask consent. |

### 3.2 Additional capabilities

| # | Requirement | Status | Evidence | Notes |
|---|---|---|---|---|
| A1 | Hierarchy HQ -> Master/State -> District -> Agent | **Missing** | FS `franchise` table (V1) has no parent/level; `franchise_member` for agents; hierarchy exists only in `location` (STATE>DISTRICT>CITY>WARD) | A state franchise can be modelled only as an ordinary franchise holding a STATE place. No master override, no roll-up commission, no master party in `CommissionCalculator` (parties: PLATFORM, OWNER, AGENT, REFERRER, PROVIDER, TAX). |
| A2 | Territory state/district/pincode | **Partial** | `location` table + `LocationType`; `franchise_application.location_id` (V7, nullable) | **No PINCODE type**; `franchise_address.postal_code` not used for routing. `location_id` is optional and often dropped by the form (`FRANCHISE_AUDIT.md` s2). |
| A3 | Same territory to more than one franchise | **Partial / unclear** | FS `FranchiseStore.holderOfPlaceForUpdate` (one ACTIVE holder per place per application, per README); `franchise.core.exclusive-territory` "stored, not used"; `franchise_agreement.exclusive_territory` recorded only | README and `FRANCHISE_AUDIT.md` contradict each other; rule is exact-place only (a district holder does not block a town inside it). Needs a test and a product decision. |
| A4 | KYC (PAN, Aadhaar-masked, GST) | **Partial** | FS `franchise_tax_id` (PAN, GSTIN, TAN), `franchise_kyc_document` (V16, DMS file, status, reviewer, masked number), `franchise_legal_profile` | No Aadhaar type or masking logic; no external PAN/GST verification; **owner-level only, no agent KYC** (`franchise_member` has name/email/phone). |
| A5 | Bank details | **Exists** (franchise) | `franchise_bank_account` (IFSC routing, DMS proof, review status) | None for agents. |
| A6 | Agreement upload | **Exists** | `franchise_agreement` (V16), `PUT /{id}/agreement` | Expiry not enforced (no scheduler found, unclear). |
| A7 | Approval workflow, activation/suspension | **Partial** | `PUT /{id}/activation` gated by `OnboardingChecklist.missing`; `PUT /{id}/status` ACTIVE/SUSPENDED/CLOSED | Single admin action, no maker-checker, no application stage. A new franchise is created ACTIVE + ONBOARDING and **already receives sales** before activation. |
| A8 | Fee / term / renewal tracking | **Partial** | `franchise_application.fee`, `franchise_fee_schedule`, `franchise_agreement.renewal` | Fee "stored, never charged"; no renewal alerts. |
| B1 | Separate roles/permissions | **Partial** | UAM `BootstrapRoleConstants` (CUSTOMER, AGENT, SUPER_ADMIN, DRIVER); FS role ensure for `FRANCHISE_OWNER_<APP>`, `FRANCHISE_AGENT_<APP>`; matrimony `MATRIMONY_AGENT_*` (804-807, 885), `MATRIMONY_FRANCHISE_*` (1092-1099, 1191) | No seeded HQ-franchise-admin role (SUPER_ADMIN or a custom role). No state/master roles. |
| B2 | Data scoping agent/franchise/HQ | **Partial** | `JwtAuthenticationFilter` -> `CallerSession`; `FranchiseCustomerAccess.require`; `User.franchiseId` | **Franchise-granular only.** All agents of a franchise see all its customers. Empty claim = sees whole organization (HQ by design). The claim is refreshed only on login/refresh. |
| B3 | Agent leaves: reassignment | **Missing** | FS `FranchiseService.takeOutAgent` sets `REMOVED` only; no reassign in MA | Whether the UAM login is disabled on removal is **unclear**. |
| C1 | Consent record (DPDP): timestamp, method | **Missing** for customers; Partial for biodata | `FranchiseBiodata.consentAt/consentMode/consentEvidenceDocumentId/consentRecordedBy`, `POST /agent/franchise/biodata/{profileId}/consent`; `AgentAddCustomerRequest.consentCollected` is **fee** consent only | No consent on `User`/`Profile`, no notice version, no publish-consent, no withdrawal. Customer-web register has only a "by continuing" sentence (no checkbox, no record). |
| C2 | OTP verification of the customer's mobile | **Missing** for agent-entered numbers | `AccountController` `/account/phone/send-otp`, `/verify` run on the customer's own session; `AgentService` uses `PhoneNumbers.toE164` only | Biodata consent mode "OTP" is a label, no OTP check found. |
| C3 | Duplicate-profile detection | **Partial** | `DuplicateEmailException`; UAM returns the existing user (`created=false`); `profileRepository.findByUserId` | No mobile duplicate check in MA (may be in UAM, unclear), no photo hash, no cross-agent warning. |
| C4 | Approval/moderation before live | **Exists** | `OpsProfileReviewController`, `ProfileReviewService`, `service/workflow/*` (`ProfileReviewFlow`), `OpsPhotoVerificationController` | Agent path can bypass review (`profileReviewRequired` off). Franchise-level (not HQ-only) review is not distinguished. |
| C5 | Credentials delivery + forced change | **Partial** | see row 2 | |
| D1 | Contact masking on the backend | **Missing** | section 4 | |
| D2 | Photo privacy | **Partial** | `PhotoBlurService`, `ProfilePhotoService.java:62-92`, `ProfileVisibilityService`; web fetches photos with a token (`WC features/profile/photo/profile-photo.ts`) | Blur for non-mutual-match viewers exists; **no watermark, no cache headers, no EXIF strip, no right-click/screenshot block** in web or Flutter. |
| D3 | Phone/email filter in free text | **Missing** | `SendMessageRequest.java:18-19` (size only), `UpdateProfileRequest.java:46`, `SubmitSuccessStoryRequest.java:15-19` | No sanitizer found. |
| E1 | Lead record on Contact (X, Y, X's agent, Y's agent, time) + notify both agents | **Partial (off)** | `FranchiseProposal` (`franchiseId`, `franchiseBId`, `profileAId/BId`, `createdBy`), `franchise_proposal_events`, `AgentRequestService.notifyAgents` | Holds franchise ids, **not agent user ids**. Only REQUESTED notifies, to the requesting side's agents; B's agent notification on creation is unclear. Direct-mode `Interest` has no agent field. |
| E2 | Pipeline statuses | **Partial** | `domain/franchise/ProposalStage`: REQUESTED, SHARED, A_LIKED, SHOWN_TO_B, B_LIKED, MEETING_SET, MET, FAMILY_TALKS, FAMILIES_AGREED, MARRIAGE_FIXED, CONFIRMED; terminal A_DECLINED, B_DECLINED, FAMILIES_DECLINED, WITHDRAWN | Mapping: Interest Raised=REQUESTED; Meeting Scheduled=MEETING_SET; Meeting Done=MET; Follow-up=FAMILY_TALKS/AGREED; Engaged=MARRIAGE_FIXED; Married=CONFIRMED. No "Agent Contacted", no "Both Parties Agreed" as named states, no structured lost-reason (free text `declineReason`). |
| E3 | Agent-to-agent handover | **Partial** | two franchises on one proposal; `CustomerLookupResponse`, `FranchiseProposalSide` show the other side's agent | Collaboration, not transfer of ownership; no handover endpoint. |
| E4 | Meeting scheduling, reminders, outcome | **Partial** | `meetingAt`, `meetingVenue`; event `answeredBy`, `channel` | No reminders (only `FranchiseCommissionRetryJob` exists as a proposal job). |
| E5 | Notes per lead, SLA | Notes **Exists**; SLA **Missing** | `franchise_proposal_events.note`; no SLA/timer fields | |
| F1 | Married + proof + consent + public page | **Partial** | `SuccessStoryController` (`/success-stories`), `OpsSuccessStoryController`, WC `features/stories`, Flutter `success_stories_screen.dart` | No proof upload, no partner co-sign/consent (the service Javadoc says so), public list may be authenticated-only (WC route is behind the auth guard; the public GET is **unclear**). Moderation: Exists. |
| F2 | Auto-hide profiles on marriage | **Missing** | no logic found | |
| G1 | Registration/membership plans | **Exists** | `SubscriptionPlan`, `CreditPack`, `OnboardingFeeResponse`, MATRIMONY_SUBSCRIPTION_PLAN_*, MATRIMONY_CREDIT_PACK_* | Plan field `contactViews` conflicts with the target model. |
| G2 | Payment gateway + agent collection | **Exists** | `PlatformPaymentGatewayClient`, `AgentService.collectFee`, `OfflinePaymentService`, `OfflineCashLedgerService`, Wallet float and `CashHandoverController` | Subject to the sales-journal default mismatch. |
| G3 | Commission split HQ/franchise/agent | **Partial** | FS `CommissionCalculator`, `commission_plan(_line)`, `agent_deal`; `FranchiseCommissionService` (success fee, `successFeeAmount=0` default) | No master party; matrimony sales never pay an agent share (owner decision); success fee off until the amount is configured. |
| G4 | Agent wallet/ledger, payouts | **Partial** | Wallet `CUSTOMER_WALLET` per person; FS `payout_request`, `payout_rule`, `PAYOUT_APPROVE_UPDATE`; `franchise.payout.disbursement-enabled=false` | Parallel ledger in Franchise (retirement R-12); no actual disbursement. |
| G5 | GST invoices, TDS | **Missing** | `PaymentInvoiceService` is a receipt view only; GST only as a split party; zero TDS code matches | |
| G6 | Franchise fee/renewal | **Partial** | see A8 | |
| H1 | Agent dashboard | **Partial** | WO `agent/dashboard/agent-dashboard.html` (referrals, referral code, collect-fee action); earnings in `Rider_Web access-management/franchises/my-earnings.ts`, `my-payouts.ts` | No leads-by-status, meetings, success counts. |
| H2 | Franchise dashboard | **Missing** | `OrganizationAnalytics.summary` takes the caller's franchises, but no franchise screen found | |
| H3 | HQ dashboard | **Partial** | `OpsAnalyticsController` (summary, timeseries, funnel, revenue, demographics) | Org-wide; funnel is not the lead funnel; no top franchises/agents. |
| I1 | Complaints/escalation | **Partial** | `ReportService`, `OpsReportController` (reports about profiles) | No complaint about an agent, no escalation to franchise/HQ. |
| I2 | Ratings on agents | **Missing** | none | |
| I3 | Audit of who viewed/edited a profile | **Partial** | `ProfileView` (product feature, one upserted row per pair), `AuditLogService` (`audit_logs`), gateway audit (method, path, privilege, user) | No before/after for agent edits of a customer profile; no per-profile "staff viewed" record. Gateway-level coverage of profile reads is likely but **unclear**. |
| I4 | Notifications per lead stage | **Partial** | NMS channels all exist (EMAIL, SMS, WHATSAPP, FCM_PUSH, IN_APP, VOICE) | MA sends only REQUESTED (and activation email). No per-stage notifications. |
| I5 | Multi-language (te, hi, en) | **Partial** | UI: 7 languages (en, hi, ta, te, kn, ml, ar) in WC, WO, Rider_Web, AdminWeb; Flutter 7 (with Odia, no Arabic); MA `LocalizationService` | **NMS templates are English only** (`DefaultNotificationTemplates.java` ~328, ~579), so SMS/WhatsApp/email to customers and agents are not translated. |
| I6 | Rate limiting/anti-scraping | **Partial** | `RateLimiterService` (Bucket4j, in-memory) used only by `PhoneVerificationService`; daily interest limit | Search, profile detail, photo endpoints not limited; in-memory is per instance. |

---

## 4. Privacy leak audit (backend)

Requirement: another customer must never receive a profile owner's mobile, email or address.

| # | Sev | Location | What leaks / risk | Condition | Fix |
|---|---|---|---|---|---|
| P-1 | **Critical** | `ProfileService.java:243-246` builds, `ProfileController.java:131-147` returns, `dto/OtherProfileResponse.java:63-64` | Owner's login `phoneNumber` and `email` in `GET /profiles/{profileId}` | Not agent-led (flag off by default, `application.properties:205`; `EngagementPolicy.java:45` `contactDisclosureAllowed = !agentLed()`), AND owner's `contactInfoVisibility` allows (default MATCHES_ONLY, owner can set ALL), AND viewer has a subscription or credit or an existing reveal row | Delete both fields from `OtherProfileResponse`, delete the reveal block in the controller, make the rule unconditional (do not depend on a flag or UAM). |
| P-2 | **Critical (policy)** | `service/payment/ContactRevealService.java:37-78`, `config/WalletProperties.java:68`, `domain/ContactReveal.java` | Contact reveal is for sale (subscription `contactViews`, wallet `CONTACT_REVEAL`) | Viewer paid | Retire the credit action and plan field; neutralise existing `contact_reveals` rows; replace with "contact the agent". |
| P-3 | High | `service/engagement/MatrimonyEngagementPolicyResolver.java:48-78` | Protection depends on UAM `modelOf`: DIRECT, unknown, HYBRID-without-`franchiseId`, or missing `tenantId` get no protection (a UAM outage fails closed, good) | Tenant not FRANCHISE | Covered by fixing P-1 unconditionally. |
| P-4 | High | `InterestService.java:~71,186,228,239`, `MessagingService.java:73-86` | Interest gate uses `forUser(sender)` not `forPair`, so a self-service sender can send direct interest to an agent-led customer in a HYBRID org; direct chat after mutual match bypasses agents | Sender self-service | Use `forPair`; in a franchise org disable direct interest and chat entirely. |
| P-5 | High | `dto/SendMessageRequest.java:18-19`, `MessagingService.java:~100-110`, `MessagingWebSocketController` (**not read**) | Phone/email/handle can be typed in chat; stored and returned verbatim | Chat available (self-service mode) | Server-side detector (digit runs, spelled-out digits, email, URL, handles) on REST and WebSocket. |
| P-6 | High | `UpdateProfileRequest.java:46`, `CreateProfileRequest.java:45`, `OtherProfileResponse.aboutMe` (`ProfileService.java:233`) | `aboutMe` free text, no length cap/filter | Full profile visible to viewer | Detector on write, length cap. Agents entering the profile need the same filter. |
| P-7 | High | `SubmitSuccessStoryRequest.java:15-19`, `SuccessStoryService.java:86-87` | Story text is public and unfiltered | Approved stories | Detector; ops review is only a second line. |
| P-8 | Medium | `SuccessStoryService.java:96-111` | `reviewerUserId`, `reviewNotes` returned in the public list | Every approved story | Public DTO without internal fields. |
| P-9 | Medium | `PhotoController.java:36-43`, `ProfilePhotoService.java:62-92` | Original photo returned after mutual match; no watermark, `Cache-Control: private, no-store`, EXIF strip (not verified: `PhotoBlurService` body and upload path unread); text inside images is not caught | Mutual match | Watermark (viewer/agent name), no-store headers, strip EXIF at upload. |
| P-10 | Medium | `ProfileSearchService.java`, `ProfileController`, photo endpoints | No rate limit on search, detail, photos; sequential-ID crawling possible | Any authenticated customer | Per-user limits and daily caps (Redis/shared store, not in-memory). |
| P-11 | Low | `dto/ProfileResponse.java:~37`, `InternalProfileController.java:31-32` | `referralCode`, `dateOfBirth`; returned to owner and internal only | n/a | Confirm no other caller. |
| P-12 | Gap | `OtherProfileResponse`, `AgentRequestResponse` | **No managing-agent contact anywhere in customer DTOs** | n/a | Add `managingAgent {name, phone, email}` resolved via `CustomerAgentDirectory.agentOf(userId)`. |

**Verified safe (mapper/DTO read):** search results (`ProfileSearchService.java:96-108`, `ProfileSearchFields.java`; no phone/email/address indexed on the matrimony side), `MatchResponse`, `InterestResponse`, `ConversationResponse`, `FavoriteProfileResponse`, `BlockedProfileResponse`, `MutualMatchResponse`, `ProfileViewerResponse`, `MessageResponse`, `AgentRequestResponse`, `FranchiseBiodataResponse`. The `Profile`/`User` domain has no street address, WhatsApp or alternate phone field (grep), so street-level address is not stored.

**Not reviewed (needs a follow-up pass):** the WebSocket message path, `DataExportService`, any PDF/biodata generator (none found), horoscope upload/download via DMS and EXIF, `Rider_SearchAPI`/`Rider_SearchSync` side indexes, ops export endpoints, notification producers other than activation, and `privilege.json` mapping of `/agent/**` and `/ops/**` to confirm no customer role reaches them.

---

## 5. Gap list by priority

### P0 (needed to launch)
**Privacy and contact flow:** P-1, P-2, P-3, P-4, P-5, P-6, P-7, P-12; turn on agent-led engagement for franchise organizations; make "Contact" always create a lead.
**Ownership and scoping:** managing-agent field; agent-level data scoping; agent deactivation + reassignment.
**Onboarding compliance:** DPDP consent record; OTP verification of the agent-entered mobile; mobile duplicate detection; credentials by SMS/WhatsApp; agent UI for photos, horoscope upload and preferences; decide and enforce "agent-only onboarding" (close self-registration for franchise orgs).
**Money:** sales-journal default mismatch (`FRANCHISE_AUDIT.md` s0) and reconciliation.
**Franchise basics:** require `location_id` on franchise creation (`FRANCHISE_AUDIT.md` s2); stop routing sales to franchises still ONBOARDING; decide/test territory exclusivity.

### P1 (soon after launch)
Lead pipeline completion (Agent Contacted state, handover, reminders, SLA, lead-lost reasons); per-stage notifications to both agents and customers; franchise parent link, master tier and pincode territory; agent-level KYC; agent and franchise dashboards, HQ conversion funnel; success-story link from CONFIRMED with proof, consent and auto-hide; photo watermark/no-store/EXIF; rate limiting on browse; NMS template localisation (te, hi first).

### P2 (later)
TDS and GST invoices; franchise-fee charging, renewal alerts, payout disbursement; agent ratings; complaint/escalation workflow; maker-checker approval; Aadhaar masking and external PAN/GST verification; retire the parallel Franchise ledger (R-12); edit audit with before/after.

---

## 6. Phased implementation plan

Estimates are person-days for one backend plus one frontend engineer; rough (+/- 40%). Every new endpoint needs `privilege.json` entries in both copies (gateway and UAM), `MATRIMONY_*` privileges granted to nobody but SUPER_ADMIN until an admin grants them, i18n keys in all 7 languages, audit screen keys, tenant-isolation tests and 70%+ coverage (project rules in `CLAUDE.md`). Privilege entries must be confirmed with the product owner before adding.

### Phase 1: Hierarchy, roles, agent-led onboarding, contact masking (MVP)  ~ 35-45 pd

**1.1 Unconditional contact masking (S, 3 pd).**
Data: none (drop fields; retire `contact_reveals` use). API: `GET /profiles/{id}` loses `phoneNumber`/`email`; add `managingAgent {agentUserId, name, phone, email, franchiseName}`. Remove `ContactRevealService`, `CONTACT_REVEAL` pricing, `contactViews`; keep owner's own view of their data. UI: WC `member-detail` and Flutter `profile_detail_screen` get an agent contact card (call/WhatsApp buttons) and drop the contact card gated by `contactDisclosureAllowed`. Tests: a contract test that no customer-reachable DTO contains phone/email fields. Risk: customers who bought reveal credits/plans (refund or convert). Dependency: P-12 needs 1.2.

**1.2 Managing agent and lead ownership (M, 6 pd).**
Data: `customer_agent_assignment(id, tenant_id, customer_user_id, agent_user_id, franchise_id, status ACTIVE|ENDED, assigned_at, ended_at, ended_reason, assigned_by)`, unique ACTIVE per customer; backfill from `referrals` and `user_franchise`. `FranchiseProposal` gets `agent_a_user_id`, `agent_b_user_id`. API: `GET /agent/customers` filtered by agent; `GET /profiles/{id}` resolves `managingAgent` from this table. Agent name/phone/email come from UAM (internal endpoint; MA never stores them). Risk: agent without phone/email in UAM, so define a fallback (franchise office contact).

**1.3 Agent deactivation and reassignment (M, 5 pd).**
API: `POST /agent/franchise/agents/{agentId}/reassign` (bulk, to agent or franchise pool), `POST /ops/customers/{userId}/reassign`; `FranchiseService.takeOutAgent` calls MA (or UAM event) to block removal while ACTIVE assignments exist, or to move them to a "franchise pool". Also disable the agent's UAM login. UI: Franchise admin "Agents" screen with reassign dialog (Rider_Web). Open leads of the leaving agent move with the customers.

**1.4 Agent-level scoping (M, 4 pd).**
`FranchiseCustomerAccess` filters on `customer_agent_assignment` for the AGENT role; franchise owner keeps franchise-wide visibility; HQ unchanged. Needs a privilege or role marker to tell agent from owner (existing roles `FRANCHISE_AGENT_*` vs `FRANCHISE_OWNER_*`). Tests for cross-agent and cross-tenant isolation.

**1.5 Consent and mobile OTP (M, 6 pd).**
Data: `customer_consents(id, tenant_id, customer_user_id, purpose PROFILE_CREATE|PROFILE_PUBLISH|CONTACT_VIA_AGENT|SUCCESS_STORY, notice_version, method OTP|SIGNED_FORM|IN_APP, evidence_document_id, granted_at, granted_by_agent_id, otp_verified_at, withdrawn_at)`. API: `POST /agent/customers/{userId}/consent/otp/send` and `/verify` (OTP to the customer's mobile through NMS, rate-limited, hashed, attempt-limited), `GET/DELETE` for withdrawal. Agent cannot activate/publish the profile without PROFILE_PUBLISH consent. Reuse `PhoneVerificationService`/`RateLimiterService` patterns. Also make `FranchiseBiodata` consent "OTP" mode actually verify. UI: agent add-customer wizard step "Customer consent"; customer first-login screen shows the notice and records acceptance. Legal review of notice text required.

**1.6 Onboarding completeness and duplicates (M, 6 pd).**
Agent wizard gains photo upload (DMS), horoscope upload, partner preferences (reuse customer endpoints under the agent's authority with franchise check). Duplicate check on E.164 mobile (query MA and ask UAM) and email; photo perceptual hash (`profile_photo_hash` with pHash, Hamming-distance search) as a warning to the franchise admin, not an automatic block. API: `POST /agent/customers/duplicate-check`. Decision: what to do on a hit (see open questions).

**1.7 Credential delivery (S, 3 pd).** After activation send credentials by SMS (and WhatsApp where a template exists) through NMS with an origin, in addition to email; if all fail, show the agent a one-time hand-over screen. Ensure UAM sets `mustChangePassword` for provisioned accounts (confirm in UAM; unclear today). Prefer OTP login to avoid sending passwords at all.

**1.8 Free-text contact filter (S, 3 pd).** A shared `ContactInfoDetector` helper in `shared` (digit runs, spelled-out/obfuscated digits, emails, URLs, `@handles`, "whatsapp"), applied to `aboutMe`, agent-entered profile text, chat (REST + WebSocket), story text, partner notes; reject with a translated error for customers, mask for agent-entered text with a warning. Unit-tested with a corpus of bypass attempts (false positives, e.g. ages, heights, years, must be tuned).

**1.9 Enable and harden agent-led engagement (S, 3 pd).** Set `MATRIMONY_AGENT_LED_ENGAGEMENT_ENABLED=true` for franchise orgs, use `forPair` everywhere, make `Contact` create a lead even if the target's agent is the same agent, and disable direct interest/chat for franchise orgs. Verify UAM operating-model values (DIRECT, FRANCHISE, HYBRID) for each organization.

**1.10 Franchise hierarchy (decision-dependent; M-L, 8-12 pd).** Data: `franchise.parent_franchise_id`, `franchise.level` (STATE|DISTRICT|CITY), `location` type `PINCODE` (child of CITY/DISTRICT) plus pincode import; territory exclusivity rule enforced in `holderOfPlaceForUpdate` including ancestors/descendants (configurable). API: franchise create/update with parent; `GET /{id}/descendants`. Scoping: `franchiseIds` claim for a state franchise expands to descendants (claim size and refresh latency are risks; consider resolving descendants server-side instead). Commission: add a MASTER party and a roll-up line (see 3.1). Build only if the business confirms a master tier at launch; otherwise model state franchisees as ordinary franchises and defer.

**1.11 Franchise basics and money guard (S-M, 4 pd).** Require `location_id` on franchise creation; do not route sales to `onboarding_status != ONBOARDED`; test and document exclusivity; flip `franchise.sales-journal.enabled` (or make matrimony's default match) and run the reconciliation (`GET /api/v1/franchise/internal/ledger/sale-checks`) over past offline collections.

### Phase 2: Lead pipeline, meetings, agent dashboards, notifications  ~ 25-30 pd

- **2.1 Pipeline refinement (M, 5 pd).** Add `AGENT_CONTACTED` and `BOTH_PARTIES_AGREED` stages (or map display names over existing ones), structured `lost_reason` enum + note, `closed_at`; migrate event history. Keep `ProposalStage` terminal semantics.
- **2.2 Handover (M, 4 pd).** `POST /agent/franchise/proposals/{id}/handover` (to another agent or franchise; reason; keeps history; notifies both). Make B's agent a first-class participant (notify on creation).
- **2.3 Meetings and reminders (M, 5 pd).** Table `proposal_meetings(id, proposal_id, scheduled_at, venue, mode, status, outcome, notes)`; scheduler (ShedLock, idempotent) for T-24h/T-2h reminders to agents and customers; outcome capture. UI: meeting dialog and "meetings this week" list for agents.
- **2.4 SLA and escalation (M, 4 pd).** `first_response_due_at`, `breached_at`, configurable SLA via the config service; job flags breaches and notifies the franchise admin, then HQ.
- **2.5 Per-stage notifications (M, 4 pd).** NMS events with origin (source service, template code, proposal id, correlation id) for every stage; channel matrix (agent: push + WhatsApp; customer: SMS/WhatsApp). Templates in te/hi/en: **requires NMS template language support first** (`DefaultNotificationTemplates` has no language dimension): add a locale column/fallback chain (M, 4 pd, extra).
- **2.6 Agent dashboard (M, 5 pd).** `GET /agent/dashboard`: my customers, leads by stage, meetings this week, successes, SLA breaches; earnings from the Franchise ledger. UI on the agent portal (WO) plus Flutter/web later.

### Phase 3: Commissions, payments, wallet, invoicing  ~ 30-40 pd
- **3.1 Master tier split (M, 5 pd):** MASTER party in `CommissionCalculator`; plans per franchise level; roll-up to the parent franchise; tests for sum-to-gross.
- **3.2 Agent share on matrimony sales (S-M, 3 pd):** reverse or refine the "no agent share" owner decision if the model pays registration commission to agents (needs agent id on the posting; agent from `customer_agent_assignment`); otherwise document the AGENT line = none.
- **3.3 Success fee (S, 2 pd):** set `FRANCHISE_SUCCESS_FEE_AMOUNT`, split between both franchises when A and B differ (policy decision).
- **3.4 Franchise fee charging and renewal (M, 6 pd):** purchase/payment step via Payment Service, instalments, renewal reminders from `agreement.ends_on`, auto-suspend on lapse.
- **3.5 Payout disbursement and TDS (L, 10 pd):** enable disbursement adapter; TDS section/rate configuration (194H/194C per CA), deduction at payout, certificates (Form 16A data); depends on CA input and a bank/payout provider.
- **3.6 GST invoices (L, 8 pd):** invoice numbering per entity/FY, GSTIN capture, HSN/SAC, e-invoice threshold check, PDF via DMS; separate invoices for HQ-to-franchise fees and franchise-to-customer fees depending on who collects (see open questions).
- **3.7 Retire the parallel Franchise ledger (R-12) (L)**, tracked in `FRANCHISE_PLAN.md`, not repeated here.

### Phase 4: Success stories, reports, ratings, complaints, multi-language  ~ 25-30 pd
- **4.1 Success story from lead (M, 6 pd):** when a proposal reaches CONFIRMED, create a draft `success_story` linked to the proposal; proof upload (wedding photo/invitation via DMS), consent from both parties (`customer_consents` purpose SUCCESS_STORY), agent submits, HQ approves; on approval, mark both profiles `MARRIED` (hidden from search/matches, kept for audit, reversible by HQ); public unauthenticated story page (WC + marketing site) with a public DTO and the contact filter.
- **4.2 Reports (M, 8 pd):** franchise dashboard (agent performance, territory performance), HQ all-India funnel (leads created -> contacted -> met -> engaged -> married), revenue, top franchises/agents; scoped by `franchiseIds` with descendants. `Rider_ReportService` currently has nothing franchise-related, so build in MA/FS analytics endpoints and screens in AdminWeb.
- **4.3 Ratings (M, 4 pd):** `agent_ratings(id, tenant_id, agent_user_id, customer_user_id, lead_id, score, comment, created_at)`, one per closed lead, shown to franchise admin and HQ; contact filter on comments.
- **4.4 Complaints/escalation (M, 5 pd):** `complaints(id, tenant_id, raised_by, against_agent_id, franchise_id, category, status OPEN|FRANCHISE|HQ|RESOLVED, sla_due_at, ...)` with auto-escalation (agent -> franchise -> HQ); customer screen in WC/Flutter.
- **4.5 Language (S-M, 4 pd):** after 2.5, localise the remaining agent-facing and customer-facing messages; native-speaker review of AI-written translations is required before production (project rule).
- **4.6 Audit (S-M, 3 pd):** domain audit events for agent edits with before/after and for staff views of a profile, sent to `Rider_AuditService` with screen keys registered.

**Total:** about 115-145 person-days, 4 phases. Phase 1 is the only one that blocks the franchise launch.

---

## 7. Proposed data model (new/changed tables)

| Table | Service | Key fields | Phase |
|---|---|---|---|
| `customer_agent_assignment` (new) | matrimonial-api | id, tenant_id, customer_user_id, agent_user_id, franchise_id, status, assigned_at, ended_at, ended_reason, assigned_by | 1 |
| `customer_consents` (new) | matrimonial-api | id, tenant_id, customer_user_id, purpose, notice_version, method, evidence_document_id, granted_at, otp_verified_at, granted_by_agent_id, withdrawn_at | 1 |
| `profile_photo_hash` (new) | matrimonial-api | photo_id, profile_id, phash, created_at (index for near-duplicate search) | 1 |
| `franchise_proposals` (change) | matrimonial-api | + agent_a_user_id, agent_b_user_id, first_response_due_at, breached_at, lost_reason, closed_at | 1-2 |
| `proposal_meetings` (new) | matrimonial-api | id, proposal_id, scheduled_at, venue, mode, status, outcome, notes, reminder_sent_at | 2 |
| `success_stories` (change) | matrimonial-api | + proposal_id, proof_document_id, consent_a_at, consent_b_at, published_at; profile status MARRIED | 4 |
| `agent_ratings` (new) | matrimonial-api | id, tenant_id, agent_user_id, customer_user_id, proposal_id, score, comment | 4 |
| `complaints` (new) | matrimonial-api | id, tenant_id, raised_by, against_agent_id, franchise_id, category, status, sla_due_at, resolution | 4 |
| `franchise` (change) | Rider_FranchiseService | + parent_franchise_id, level | 1 (if master tier) |
| `location` (change) | Rider_FranchiseService | + type PINCODE | 1 (if pincode) |
| `franchise_member` (change/new KYC) | Rider_FranchiseService | agent KYC document references (or reuse `franchise_kyc_document` with member_id) | 3 |
| `commission_plan_line` (change) | Rider_FranchiseService | + party MASTER | 3 |
| `contact_reveals`, `contactViews`, `CONTACT_REVEAL` | matrimonial-api | retire | 1 |

All new tables carry `tenant_id` and ship with a test proving organization A cannot see organization B, Flyway migrations for MySQL and PostgreSQL (Mongo parity where the service is dual-persistence), and a row in `docs/SERVICE_BOUNDARIES.md` if ownership changes. Agent name/phone/email stay owned by UAM; MA stores only ids.

---

## 8. Migration approach

Existing customers fall into three groups:

1. **Self-registered customers (no agent):** assign to an HQ "house agent" per organization (a real UAM user with the AGENT role and a monitored mailbox/phone; one per language or region if volume needs it). Backfill `customer_agent_assignment` with `assigned_by = MIGRATION`. Their profiles then show the house agent's contact, never their own. A later job can redistribute them to franchises by city/pincode.
2. **Agent-onboarded customers:** backfill the assignment from `referrals.agent_user_id` and `users.franchise_id` (V48). Where the agent is gone, assign to the franchise pool.
3. **Customers with paid contact-reveal credits or plans:** decide refund, conversion to another benefit, or expiry (open question). Neutralise existing `contact_reveals` rows when P-2 ships.

Consent: existing customers have no DPDP record. Run a one-time in-app/OTP consent campaign (notice + accept) and hide profiles that do not accept within an agreed window, with counsel's input.

Parallel running: **yes, per organization.** The operating model is already per-organization in UAM (DIRECT, FRANCHISE, HYBRID), and `MatrimonyEngagementPolicyResolver` reads it. Recommended sequence: (1) ship masking and filters to everyone (they have no business reason to stay off); (2) pilot one FRANCHISE organization with agent-led engagement on while the DEFAULT organization stays company-run; (3) move organizations over as franchises are activated. Direct interest/chat stays available only in DIRECT organizations, **but even there the customer's phone/email must not be exposed** if the rule applies to the whole platform (open question 1).

Deployment order follows `CLAUDE.md`: registry, UAM, Rider_FranchiseService, gateway, NMS and matrimony API, then web apps. UAM must have the assignment/operating-model data first; new privileges are granted only to SUPER_ADMIN until an admin assigns them.

---

## 9. Open questions for the business

1. **Scope of masking:** does "never expose contact" apply to the company-run (DIRECT) organizations too, or only to franchise organizations? (Recommended: everywhere.)
2. **Contact reveal product:** refund, convert or expire existing credits/subscriptions that include contact views?
3. **Who is "the agent" for company-run customers?** One house agent, per-language/region house agents, or a call-center queue?
4. **Hierarchy:** is a Master/State tier needed at launch? Does a master earn a share of district sales and see their data? Can a master override or take over a district?
5. **Territory:** pincode-level assignment needed? May one territory have several franchises? Are exclusive territories contractual (then enforce) or advisory?
6. **Agent data scope:** must an agent see only their own customers, or is franchise-wide visibility acceptable for small teams? Can a franchise owner reassign freely?
7. **Cross-franchise leads:** when X and Y have different agents, who owns the lead, who is credited for the success, and how is the success fee split?
8. **Who collects registration and membership money** (customer to HQ, to franchise, or to agent in cash)? Who issues the GST invoice at each leg, and whose GSTIN is on it? TDS section and rate for franchise/agent payouts (CA to confirm; the spec already has "CA to confirm").
9. **Agent commission on matrimony registration:** the current owner decision is "no agent share, activation event only". Keep it for the franchise model?
10. **Consent:** what exactly does the customer consent to (create, publish, share with other agents, share photos, success story)? Notice text and retention (needs legal sign-off). Is OTP the required method, or may a signed form suffice?
11. **Duplicates:** on a mobile/photo match, block, warn, or route to franchise/HQ review? Which franchise owns a customer registered by two agents?
12. **Moderation:** do franchise-agent-created profiles skip HQ review (as the current `profileReviewRequired` allows) or need franchise or HQ approval first?
13. **Success stories:** is a partner/family consent mandatory before publication? Should both profiles be hidden forever on marriage, or reactivatable? Does the story ever need identifying details, or only anonymised?
14. **SLA numbers:** agent first-response time, meeting follow-up time, and who is escalated to.
15. **Languages:** the UI already supports 7; which languages must SMS/WhatsApp templates support at launch (te, hi, en minimum)? Native-speaker review of the AI-written translations is needed before production.
16. **Franchise fee and renewal:** is the fee charged by the platform, at what schedule, and what happens on lapse (suspend, release territory, reassign customers)?
17. **Exports and PDFs:** is a biodata PDF/download a required feature? None was found, so if yes it needs masking designed in from the start.
18. **Anti-scraping:** acceptable daily profile-view limits per customer and per plan?
19. **Photo policy:** watermark with platform name or agent name? Blur until when (interest accepted does not exist in agent-led mode, so define the unblur trigger)?
20. **Self-registration:** close it in franchise organizations, or keep it and route those customers to a house agent?

---

### Caveats on this analysis
- Four agent reads, no code was executed and no tests were run; line numbers marked `~` should be re-checked.
- Not covered: the WebSocket chat path, DMS horoscope/EXIF handling, `Rider_SearchAPI` side indexes, the `privilege.json` mapping of `/agent/**` for the customer role, and whether UAM enforces force-password-change and mobile uniqueness for provisioned accounts.
- `FRANCHISE_AUDIT.md` section 0 (sales-journal mismatch) was taken from that document and not re-verified line by line.
- Effort estimates are order-of-magnitude, before any detailed design.
