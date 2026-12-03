# Matrimony self-registration: design

Status: designed, backend built (section 17). Decisions already taken by the product owner:

1. After self-registration the customer verifies their email by one-time code (OTP) and **sets their own password straight away**. No password is ever sent. They can then sign in by OTP or by password.
2. Until Ops or an agent activates the account and assigns a plan, the customer may complete their profile, browse and **see plans view-only** (the existing `PENDING_ACTIVATION` guard).
3. Scope: a "Create account" path on the matrimony customer web login page, an Ops queue of self-registered customers to assign a plan, and the Flutter customer app as phase 2.
4. No plan choice at registration. The customer portal plans screen is view-only until a payment gateway exists. Everything is configuration-driven, in the style of `AgentOnboardingProperties`.

## 1. What exists today (read before building)

The important finding: **self-registration already exists in the backend and in the Flutter app; only the web customer app and the credentials step are missing.** The design therefore extends it rather than adding a second mechanism.

| Piece | What it does | Reference |
|---|---|---|
| Onboarding type `MATRIMONY_MEMBER` | Public, schema-driven applicant form. Create, patch, upload documents, submit. Optional organization choice. Review is on by default (`requiresReview = true`). | `Rider_OnboardingService` `OnboardingRuntimeController` (`/api/v1/onboarding/{type}/submissions`), `DefaultOnboardingSeeder` (seeds `MATRIMONY_MEMBER`, `requiresReview = true`) |
| Gateway public paths | `/api/v1/onboarding/*/active-schema` and `/api/v1/onboarding/*/submissions/**` are public. | `Rider_ApiGateway/.../application.properties` (`pathmatchers.rider-onboarding-*-public`) |
| Organization choice for public sign-up | Public list `GET /api/v1/uam/identity/auth/signup-organizations`, opt-in flag `openForSelfSignup`. | `docs/PUBLIC_SELF_SIGNUP_ORGANIZATIONS.md` |
| Provisioning on approval | UAM account found or created, access to the application granted, membership of the organization, then the matrimony profile is created by an internal call. | `AccountProvisioningService.provision`, `ApplicationAccessProvisioningClient`, `MatrimonyProfileClient.createProfile`, UAM `ApplicationUserProvisioningService` |
| Credentials today | For a **new** account UAM sets a random **temporary password** (`setPassword(..., temporary=true)`), `IssuedCredentials` holds it in memory and `ApplicantNotifier` puts it **in the approval message** ("Sign in with your email ... and this temporary password ..."). The customer web app forces a change at first sign-in (`ALLOW_TEMPORARY_PASSWORD` route). | `ApplicantNotifier` (lines ~105-120), `ApplicationUserProvisioningService` (lines ~87-120), `matrimonial-web-customer/src/app/app-routing-module.ts` |
| Account state in the matrimony API | The first token seen creates the matrimony `User` as `PENDING_ACTIVATION` for a customer (staff and agents start `ACTIVE`). | `UamUserMirror.create/initialStatus` |
| What `PENDING_ACTIVATION` blocks | Spending actions (send interest, reveal contact) via `AccountActivationGuard.requireActivated` -> 403 `ACCOUNT_NOT_ACTIVATED`. Sign-in, profile editing and browsing are not blocked. | `AccountActivationGuard`, `AccountNotActivatedException` |
| Ops activation | Queue `GET /api/v1/matrimony/ops/customers/pending-activation` (privilege `MATRIMONY_CUSTOMER_PENDING_ACTIVATION_LIST`), `POST .../{userId}/activate` (`MATRIMONY_CUSTOMER_ACTIVATE`) with payment reference, optional `planId`; activation starts the plan's subscription. The queue lists every `PENDING_ACTIVATION` customer with no source column. | `OpsCustomerActivationController`, `CustomerActivationService.listPending/activate`, `ActivateCustomerRequest`, `docs/MATRIMONY_PRIVILEGE_PROPOSAL.md` |
| Agent flow | `POST /api/v1/matrimony/agent/customers`: account via `UamProvisioningClient.provisionCustomer`, profile, referral, optional fee and plan, activation by consent. Config in `AgentOnboardingProperties` (`app.agent-onboarding.*`). | `AgentService.addCustomer`, `AgentAddCustomerRequest`, `AgentOnboardingProperties` |
| Customer web app | Login page only: email OTP, password, forgot-password (OTP + new password). **No sign-up screen.** Plans screen (`features/store/plans`) has a **Buy / Extend** button calling `POST /subscriptions/purchase/{planId}`; payments screen exists. | `auth/login/login.ts`, `store/plans/plans.html` (line ~64), `SubscriptionController` |
| UAM OTP | Email/phone OTP send + verify only for an **existing** account (`"No registered account found..."` otherwise). 5-minute expiry, 5 verify attempts, 30 s resend cooldown, 5 sends/hour per destination. `POST /identity/auth/reset-password` verifies the emailed OTP **and** sets a new password in one call. | `UamOtpAuthService`, `IdentityAuthController`, `application.properties` (`railcab.uam.otp.*`) |
| Gateway limits | `/api/v1/uam/identity/auth/**` is public and goes through the stricter `authRateLimiter` per client address; password login has its own extra limiters. | `RouteConfig` (`uam-auth-api`), `RateLimitConstants`, `application.properties` (`pathmatchers.uam-identity-auth`) |
| No CAPTCHA | No captcha or bot-check hook exists in the gateway, UAM or the customer web app. | grep for captcha/turnstile found only unrelated lockout code |

### Two security findings to act on regardless of this feature

1. **Public `POST /api/v1/uam/identity/auth/register` takes `userType` from the request body with no restriction** (`IdentityRegisterRequest.userType`, `UserRegistrationService.createUser` sets `roles = [userType]`). The route is under the public `identity/auth/**` path, and the comment in `IdentityAuthController` says it is meant for types "beyond CUSTOMER/DRIVER". Read from code only, not exploited: an anonymous caller could create an account with role `ADMIN` or `SUPER_ADMIN` for an email they control, then sign in with the email OTP, which only needs the registered email. **Verify on a test environment first, and if confirmed fix before anything else**: allow only an allow-list of self-registrable types (configuration, default `CUSTOMER`), refuse the rest with 403, and add a test per `UserType`.
2. **The OTP endpoints say "No registered account found"** for an unknown email or phone, so anyone can test which emails are members. For the sign-up flow below this must be avoided (section 4.3); the existing login endpoints can be changed to the same generic answer in a separate small change.

## 2. Recommended approach

Reuse the Onboarding `MATRIMONY_MEMBER` flow as the single self-registration path (it already carries the form schema, organization choice, review switch, document upload, audit trail and retry-provisioning), and change four things:

1. **Credentials**: replace the emailed temporary password with a **set-your-password step**. No new token endpoint is needed: the existing email OTP + `reset-password` call is the set-password mechanism.
2. **Source**: record `registrationSource` (`SELF`, `AGENT`, `OPS`) on the matrimony user.
3. **Plans**: new settings so a self-registered customer sees plans read-only, and the purchase call is refused unless self-service purchase is switched on (gateway later).
4. **UI**: a "Create account" path on the customer web login page (phase 1) and an Ops queue filter and column.

Why not a new public endpoint in the matrimony API: the gateway authenticates every matrimony path with a JWT unless it is listed as public, so a new public path would need a new `pathmatchers` entry, its own rate limiting and its own abuse protection, and would duplicate what Onboarding already does.

## 3. End-to-end flow

```
Customer web                    Gateway          Onboarding            UAM                 Matrimony API        NMS
1  Create account (form) ---------> POST /onboarding/MATRIMONY_MEMBER/submissions (public, rate limited)
                                    GET  /onboarding/MATRIMONY_MEMBER/active-schema   (form fields from the schema)
2  Verify email ---------------------------------------------> send OTP to the applicant's email (new, section 4.2)
   enter code + choose password ---------------------------------> submit with {otp, password}? (see 4.4)
3  Submit                  Onboarding: validates, review off -> APPROVED immediately
                           provision: UAM account (NO temporary password), membership, application grant
                           create profile (internal call; registrationSource=SELF)
4  Account ready ----------------------------------------------------------------------> user row PENDING_ACTIVATION
5  Sign in (password or OTP) --- UAM login
6  Complete profile, browse, plans (view-only): spending actions 403 ACCOUNT_NOT_ACTIVATED
7  Ops / agent: pending queue (filter Self-registered) -> record payment, choose plan -> POST .../activate
8  Customer notified (existing activation email) -> interests and contact reveal now work
```

The password must be chosen **before** provisioning, because the account is created at submit time. Two ways were weighed:

- **A (recommended): password is set in the same session, after the account exists.** The submit step creates the account without a credential. The browser then calls `reset-password` with the OTP the customer just received at the end of the form. UAM already supports this exact call, and the customer is signed in with the new password afterwards. The account has no usable credential until the customer completes this step, and a code is required to complete it, so an unattended half-finished sign-up cannot be taken over by anyone but the email owner.
- B: send the password inside the submission answers. Rejected: passwords would be stored in the submission record and the audit trail, which are explicitly the redaction problem the audit rules guard against.

Step 2 and the OTP at the end therefore use the real email verification that proves ownership of the address; the same code is used once.

## 4. API contract

### 4.1 Form and submission (existing, unchanged)

- `GET /api/v1/onboarding/MATRIMONY_MEMBER/active-schema` returns the published schema (public).
- `POST /api/v1/onboarding/MATRIMONY_MEMBER/submissions` body `{ "organizationCode": "<optional>" }`, then `PATCH /submissions/{id}` with answers, `POST /submissions/{id}/submit`.
- Required answers today: `fullName`, `mobile`, `email` (`AccountProvisioningService`); the rest comes from the schema. The self-registration setting `requiredFields` (section 7) is applied by editing the published schema, not by new code.

### 4.2 New: email verification for a not-yet-existing account (UAM, public)

Under `/api/v1/uam/identity/auth/**` so it is already public, already behind `authRateLimiter`, and **not in `privilege.json`** (the same reasoning as `signup-organizations`).

| Call | Request `requestObject` | Success | Notes |
|---|---|---|---|
| `POST /api/v1/uam/identity/auth/self-register/send-otp` | `{ "email": "...", "applicationCode": "..." }` | 200, `{ "sent": true, "resendAfterSeconds": 30 }` | Always the same answer, whether or not the email already has an account (section 4.3). |
| `POST /api/v1/uam/identity/auth/self-register/verify-otp` | `{ "email": "...", "otp": "123456" }` | 200, `{ "verificationToken": "<opaque>", "expiresInSeconds": 900 }` | Single-use, bound to the email and to the application code. Stored hashed. |

`verificationToken` goes into the submission answers as `emailVerificationToken`. Onboarding calls an internal UAM check (service token) when the submission is submitted and refuses it with 400 `EMAIL_NOT_VERIFIED` if the token is missing, used, expired, or for another email. This replaces trusting the browser's claim that the email is verified.

### 4.3 Enumeration-safe behaviour

- `send-otp`: unknown email, existing member and rate-limited-but-valid all return the same 200 body and similar timing. An existing member receives an email saying an account already exists and how to sign in or reset the password; nothing is revealed on screen.
- `submit`: if the email or phone already belongs to an account, the submission completes with the same on-screen result ("Check your email"), and the existing-account email is sent instead of a second account being created. Today `UserRegistrationService` answers 409 "An account with this email already exists", which must not be used here.
- Errors that are about the caller's own input (bad code, expired code, too many attempts) stay specific: 400 `OTP_INVALID`, `OTP_EXPIRED`, 429 `OTP_RATE_LIMITED`.

### 4.4 Setting the password (existing call, new use)

After the submission shows `APPROVED`, the browser calls the existing `POST /api/v1/uam/identity/auth/reset-password` `{ email, otp, newPassword, userType: "CUSTOMER" }`, then signs in with the password. The code for this call is a **second** email code sent at submit time by Onboarding (`ApplicantNotifier`, a new template, section 9), so the "set password" step has its own proof and its own 5-minute window. If the customer closes the page, the email carries a link to the login page's existing forgot-password step, which does the same thing; the account is therefore never stuck.

### 4.5 Error codes (new)

`EMAIL_NOT_VERIFIED` (400), `SELF_REGISTRATION_DISABLED` (403), `ORGANIZATION_NOT_AVAILABLE` (400, existing message), `OTP_INVALID` (400), `OTP_EXPIRED` (400), `OTP_RATE_LIMITED` (429), `SELF_PURCHASE_DISABLED` (403, section 4.7).

### 4.6 Matrimony API changes (authenticated)

- `GET /api/v1/matrimony/ops/customers/pending-activation` gains optional `source=SELF|AGENT|OPS` and returns `registrationSource` and `registeredVia` per row. Same privilege as today.
- Customer profile response is unchanged.

### 4.7 Plans view-only

- `GET /api/v1/matrimony/subscription-plans` (list, already read-only) stays.
- `POST /api/v1/matrimony/subscriptions/purchase/{planId}` and `/confirm/{transactionId}` return 403 `SELF_PURCHASE_DISABLED` while `app.self-registration.self-purchase-enabled=false` (default). The customer web plans screen reads `GET /api/v1/matrimony/config/features` (or the platform-config call it already uses; see open questions) and hides Buy/Extend, showing "To subscribe, contact your relationship manager or agent" instead. UI hiding is a hint, the 403 is the control.

## 5. Where the new public endpoints live, and abuse protection

| Concern | Control |
|---|---|
| Path | Only `/api/v1/uam/identity/auth/self-register/**` (UAM) and the existing Onboarding public paths. Nothing new is added to the gateway `pathmatchers` list; `identity/auth/**` is already public and not in the catalogue. |
| Rate limit | Gateway `authRateLimiter` per client address (existing). Add UAM limits per destination: the existing 30 s cooldown and 5 sends per hour, keyed by **email**; add the same per **client address** (`ClientIpResolver`, trusted proxy hops) so one address cannot drive many emails: default 20 sends per hour, `railcab.uam.self-register.max-sends-per-ip-per-hour`. |
| Onboarding submissions | Add a per-address cap on **creating** submissions (default 10 per hour per address) and a cap on open drafts per email; today a bot can create unlimited draft submissions. |
| Enumeration | Section 4.3. |
| Bots | No captcha exists. Add a pluggable hook: a `SelfRegistrationBotCheck` port in UAM (default implementation: no-op) with the property `railcab.uam.self-register.bot-check` (`none` or `turnstile`/`recaptcha` later). The form posts the token as `botToken`. Document that production should enable a provider before a public launch. |
| Disposable or role emails | Optional deny list `railcab.uam.self-register.blocked-email-domains` (default empty). |
| Privilege escalation | The self-registration allow-list of user types (finding 1): only `CUSTOMER`, taken from the application the submission belongs to, never from the body. |
| Organization | Taken from the public organization code resolved by UAM (existing rules), never a raw tenant id. Session organization comes from the token as everywhere else. |
| Secrets | OTP and `verificationToken` hashed at rest, constant-time compare, never logged. The audit redaction already skips body storage for `identity/auth/**`. Do not put the email in a URL path or query string (use the body), so redaction can see it. |
| Phone | Validate with `@ValidPhone`/`PhoneNumbers.toE164` as the rest of the platform does. |

## 6. Data changes

Matrimony API (Flyway, next free migration number; never edit an applied one):

```sql
ALTER TABLE users
  ADD COLUMN registration_source VARCHAR(16) NOT NULL DEFAULT 'SELF',
  ADD COLUMN registered_via VARCHAR(32) NULL;           -- 'WEB' | 'FLUTTER' | 'AGENT' | 'OPS' (informational)
CREATE INDEX idx_users_status_source ON users (account_status, registration_source, created_at);
-- existing agent-added customers: set from the referral table
UPDATE users u JOIN referrals r ON r.referred_user_id = u.id SET u.registration_source = 'AGENT';
```

(MySQL syntax, as in `V34__account_pending_activation.sql`.) Enum `DomainEnums.RegistrationSource { SELF, AGENT, OPS }`. `UamUserMirror.create` writes `SELF`; `ensureCustomer` (agent path) writes `AGENT`; an Ops-created customer writes `OPS`. Existing staff and agents keep `SELF` but are never customers in the queue.

Onboarding: no schema change; store `registeredVia` and the verified-email evidence (token id, not the token) in the submission record for audit.

UAM: one table `self_register_email_verification` (id, email_hash, application_code, token_hash, expires_at, used_at, created_at, client_ip_hash) with a Flyway migration in both Postgres and Mongo parity, and a purge of expired rows by a ShedLock job. Tenant: the organization code is resolved at verify time and stored with the row.

The matrimony API record carries `tenant_id` already (`UamUserMirror`); the Ops queue continues to filter on it (`organizationVisibility.callerCanSeeUser`), and the new `source` filter does not change that.

## 7. Configuration (extend, do not hard-code)

New `SelfRegistrationProperties` in matrimonial-api (`@ConfigurationProperties("app.self-registration")`, validated, in `config`), read through a small `SelfRegistrationSettings` service so Ops can later override from `PlatformConfig` like `operationalSettingsService` does today:

| Property | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Create account is offered (web and app read it from the public config). Off: submissions refused with `SELF_REGISTRATION_DISABLED`. |
| `required-fields` | `fullName,mobile,email,gender,dateOfBirth` | The fields the form requires; applied to the published schema by the seeder. |
| `password-at-signup` | `true` | Customer sets a password at sign-up. Off: OTP-only account, no password step. |
| `require-mobile-verification` | `false` | Also verify the mobile by OTP (uses the existing phone OTP, an SMS cost). |
| `profile-review-required` | `true` | Self-registered profiles wait in Profile Review before others can see them (matches today; agent profiles keep `app.agent-onboarding.profile-review-required`). |
| `show-plans` | `true` | The plans screen is available to a pending customer. |
| `self-purchase-enabled` | `false` | The customer may buy a plan themselves. Turn on only when a gateway exists. |
| `activation-required` | `true` | Customer stays `PENDING_ACTIVATION` until staff activate. Off: active at sign-up (spending then needs a plan, as today). |
| `allowed-user-types` (UAM) | `CUSTOMER` | The only types the public register may create (finding 1). |
| `default-organization-code` | empty | Used when no organization is chosen and several are eligible. |

Onboarding side: the `MATRIMONY_MEMBER` type setting `requiresReview` stays an admin setting; the recommended default for this feature is `false` (approve immediately, the Ops step is plan assignment, not identity review) and the seeder is changed to read `app.self-registration` rather than hard-coding `true`. Make this an explicit product choice (open question 2).

## 8. Privileges (names and operations, per CLAUDE.md)

Both `privilege.json` copies, `cmp` afterwards, next free ids, granted to nobody but SUPER_ADMIN; list them in the hand-over for the Ops role.

| Name | Operation | Path | Role-builder level | Why |
|---|---|---|---|---|
| none for the public UAM calls | | `/api/v1/uam/identity/auth/self-register/**` | | public path, deliberately not in the catalogue (like `signup-organizations`) |
| `MATRIMONY_SELF_REGISTRATION_SETTINGS_READ` | READ | `/api/v1/matrimony/ops/settings/self-registration` | View | Ops sees the current settings |
| `MATRIMONY_SELF_REGISTRATION_SETTINGS_UPDATE` | UPDATE | same, PUT | Manage | Ops changes them, only if an override screen is built (phase 3, optional) |

The pending queue and activation keep `MATRIMONY_CUSTOMER_PENDING_ACTIVATION_LIST` and `MATRIMONY_CUSTOMER_ACTIVATE`; the added `source` filter needs no new privilege. Descriptions are sentences ("Allows viewing the self-registration settings") for the role builder. New path segment `matrimony` already has an area; nothing to add to `ROLE_ACCESS_AREA_BY_SEGMENT`.

## 9. Notifications (NMS)

Every message carries the origin (source service, template code, submission id, correlation id) per the audit rules.

| Template | Recipient | Content |
|---|---|---|
| `SELF_REGISTER_OTP` (or reuse `OTP_REQUEST` with a purpose variable) | applicant | the 6-digit code, validity |
| `MATRIMONY_SELF_REGISTERED_SET_PASSWORD` (replaces the temporary-password text in `ApplicantNotifier`) | applicant | "Your account is ready. Use this code to choose your password" + the login page link; no password |
| `MATRIMONY_SELF_REGISTER_EXISTING_ACCOUNT` | existing member | "You already have an account", sign-in and reset links |
| `CUSTOMER_ACTIVATED` (exists) | customer | plan assigned and account active |
| Ops notification (optional) | Ops | new self-registered customer waiting (reuse `OpsNotificationType`) |

Translations of these templates: the existing template language set; flag AI-written text for native review.

## 10. Ops queue changes (matrimonial-web-ops, `activations/`)

- New column **Source** (Self-registered / Agent / Ops) and a filter chip bar above the table (All, Self-registered, Agent-added). Default filter: All.
- Row shows registered-at, mobile, profile name, whether the profile is complete, whether payment details were recorded by an agent. Self-registered rows have no collected payment.
- Activation dialog is unchanged: payment reference, plan selection, amount from the plan (never from the browser), optional note. It must offer **Assign plan** for an already-activated self-registered customer who has no subscription (small addition to `CustomerActivationService`: activate without payment is refused as today; plan assignment for a customer without a plan stays an Ops "grant" through the existing offline-payment record).
- Screen key stays the existing activations key; the new filter does not change the audit key. QA: no new sidebar screen, so no new `screens-matrimonyops.csv` line, but the existing screen's feature gains a scenario.
- Agents: the agent's own list (`/agent/referrals`) shows `registrationSource` so an agent can follow up a customer who registered with their referral code (open question 4).

## 11. Customer web app (matrimonial-web-customer)

New screens (route, screen key, QA line). Follow the Angular rules in CLAUDE.md (constants in `*.constants.ts`, no `any`, services hold the logic, unsubscribe).

| Screen | Route | Screen key | QA id (next free in `screens-matrimonycustomer.csv`) |
|---|---|---|---|
| Create account (form from the active schema) | `/register` | `auth.register` | `ROU_MC_022` |
| Verify email and choose password | `/register/verify` | `auth.register-verify` | `ROU_MC_023` |
| Account created (what happens next: "complete your profile; your relationship manager will activate your plan") | `/register/done` | `auth.register-done` | `ROU_MC_024` |

- Login page: a "Create account" link under the sign-in button, shown only when public config says `enabled`. `guestGuard` on all three. Routes are added to `SCREEN_KEYS_BY_ROUTE`, and `node realboom-qa/scripts/gen-screen-features.mjs` is re-run (the `node --test realboom-qa/scripts/*.test.mjs` check fails otherwise).
- Plans screen: with `self-purchase-enabled=false`, hide Buy/Extend, show the view-only note; the payments screen stays (history).
- Pending banner on Home: "Your account is waiting for activation. You can complete your profile and browse." with the plan view-only link.
- Password rules: the same rules and strength meter as `change-password` (min length is 13 in Rider_Web, follow the customer app's own `change-password.constants.ts`).
- i18n: namespace `customerApp.register.*` (form, verify, done, errors, the pending banner under `customerApp.home.pendingBanner.*`, plans note under `customerApp.store.viewOnly*`), all 7 languages with identical keys and `{{param}}` parity; `i18n-texts.spec.ts` already guards parity. AI translations need native review.
- Audit: the screen-view event is already automatic through the router observer; new keys are added to the map.
- Privileges: the customer app has no privilege directives for members; the register screens are public. No `*rouHasPrivilege` needed, but any Ops-facing addition uses it.

## 12. Flutter (phase 2, `matrimonial-flutter`)

- The Flutter app already submits `MATRIMONY_MEMBER` through `features/onboarding` (`onboarding_repository.dart`). Phase 2 swaps its credential step: instead of waiting for an emailed temporary password, add the verify-email and set-password screens (calling the same three endpoints), keep the organization picker.
- Add the pending banner and a view-only plans screen (`features/monetization`), driven by the same public config.
- Route names go in the router constants file; the router observer reports the screen view once (CLAUDE.md audit rule). Customer users appear in the audit screen under their own role.

## 13. Tests

Backend (each with a tenant-isolation test where data is per organization):
- UAM: allow-list of user types (every `UserType` except `CUSTOMER` refused on public register); self-register OTP send/verify limits per email and per address, cooldown, expiry, attempt cap, single use; same response for known and unknown emails (body and status); hashed storage; verification token bound to email and application; purge job; organization A's verification invisible to B.
- Onboarding: submit refused without a valid `emailVerificationToken`; no temporary password issued or put in any message (assert the notifier variables); existing-account path sends the existing-account template and creates nothing; per-address draft cap; provisioning failure then retry creates no second account.
- Matrimony API: `registration_source` set for self, agent, Ops paths and backfilled for old agent customers; pending list `source` filter; `SELF_PURCHASE_DISABLED` on purchase/confirm; `AccountActivationGuard` still blocks interests and contact reveal for a self-registered pending customer; plans list still readable; organization A's pending customers invisible to B (`OrganizationVisibility`).
- Gateway: `self-register` paths are public and behind `authRateLimiter` (`RouteConfigTest` style); privilege catalogue convention test and `cmp` pass.
- Web: Create account form validation, enabled/disabled config, verify step errors, password rules, view-only plans (no Buy button, note shown), pending banner, translations parity; Ops queue source filter and column. Coverage rule: new and changed code at least 90 percent, never below the existing figure.
- QA: three new lines in `screens-matrimonycustomer.csv` and a registration scenario that uses a throwaway email domain on a test environment only.

## 14. Security risks and mitigations

| Risk | Mitigation |
|---|---|
| Role escalation through public register (finding 1) | Allow-list of types, test per type, fix first |
| Account takeover of a half-finished sign-up | No credential exists until the owner enters an emailed code; code is single use, 5 minutes |
| Password in transit or at rest | Never in the submission answers, logs or messages; only in the `reset-password` request body (redacted by the audit rules) |
| Mass sign-ups, SMS/email cost | Per-address and per-email limits, draft cap, bot-check hook, blocked domains, `enabled` kill switch |
| Email enumeration | Same answers, existing-account email, finding 2 fixed for login endpoints |
| Unverified email | Verification token checked server side at submit |
| Cross-organization leakage | Organization from the public code resolved by UAM, never from a raw id; token carries the session tenant afterwards; queue filtered by caller's visibility |
| Free access without plan | `PENDING_ACTIVATION` guard unchanged, purchase refused while self-purchase is off |
| Stale pending accounts | Optional scheduled report of customers pending longer than N days for Ops follow-up (phase 3) |

## 15. Phased build plan

Phase 0 (immediate, small): verify and fix finding 1 (`UserRegistrationService`/`IdentityAuthController` allow-list, tests).

Phase 1 backend:
- UAM: `selfregister/` package (domain port, application use case, adapter in/out, controller under `identity/auth/self-register`, Flyway for Postgres and Mongo parity, purge job, `SelfRegisterProperties`, constants, tests); internal verification-check endpoint for Onboarding (service token); `UserRegistrationService` allow-list.
- Onboarding: require and check `emailVerificationToken` (`OnboardingSubmissionService`), stop issuing/sending temporary passwords for `MATRIMONY_MEMBER` (`AccountProvisioningService`, `ApplicantNotifier`, `IssuedCredentials` branch), existing-account path, submission caps, `registeredVia` in the record, seeder reads settings.
- Matrimony API: migration, `RegistrationSource`, `UamUserMirror` and `AgentService` set it, `SelfRegistrationProperties` + settings service, purchase refusal, pending list filter and columns, public config endpoint for the web and app (`/api/v1/matrimony/config/features`), tests.
- Gateway: tests only (public path and limiter), plus `privilege.json` entries if the settings screen is built.
- NMS: the templates in section 9.

Phase 1 web: `matrimonial-web-customer` register screens, login link, view-only plans, pending banner, i18n x7, screen keys, QA lines and regenerated features; `matrimonial-web-ops` source column and filter, i18n x7.

Phase 2: Flutter changes (section 12).

Phase 3 (optional): Ops settings screen (needs the two privileges), stale-pending report, captcha provider, phone verification on.

Deploy order: UAM (migration, endpoints), Onboarding, matrimony API (migration), gateway only if config changed, NMS templates, then web apps, then the Flutter release. Until Onboarding and UAM are both deployed, keep `enabled=false` so no submission is made against a half-deployed pair. New privileges are granted to SUPER_ADMIN only; tell the owner which Ops roles need them.

## 16. Open questions

1. Is a **Matrimony agent referral code** meant to apply to self-registration (a customer who enters an agent's code at sign-up gets the referral and appears in that agent's list)? The web form can carry an optional `referralCode`; `Referral` records exist for agents today.
2. **Review on or off** for `MATRIMONY_MEMBER` submissions: with review on, an Ops step is needed before the account even exists; with it off the only Ops step is plan assignment. The design assumes off.
3. **Phone verification** at sign-up: required, optional or off (it costs an SMS per applicant and depends on the SMS provider being configured on the target environment)?
4. Should an agent be notified when a customer registers with their code, and may agents assign plans to self-registered customers (today only the agent who added the customer can collect the fee)?
5. **Public config source** for the web app: reuse the existing platform-config feature call or add a new public one? A public call must not need a token because the Create account link shows before sign-in.
6. Existing self-registered customers already waiting in the queue have no source; the backfill marks them `SELF` by default, which would be wrong for any created by a path not tracked (Ops-created). Acceptable?
7. **Organization**: with several organizations open for self-sign-up, does the web form show the organization picker, or is the organization fixed per deployment (one brand per domain, as `BrandingService` implies)?
8. A **Flutter release schedule** constraint: is the credentials change (no emailed temporary password) allowed to ship ahead of the Flutter update? An older Flutter build would wait for an email that no longer contains a password, so the temporary-password path may need a configuration switch (`password-at-signup=false` keeps the old behaviour) until the app is updated.

## 17. As built (backend)

Status: backend built and tested; nothing committed. The web (customer app, Ops) and Flutter parts are not part of this section. Where the build differs from sections 1 to 16, this section is the contract.

### 17.1 The sign-up flow as it works now

```
1  GET  /api/v1/matrimony/config/self-registration                  (public)        -> is "Create account" offered, how plans behave
2  GET  /api/v1/onboarding/MATRIMONY_MEMBER/active-schema           (public)        -> the form
3  POST /api/v1/uam/identity/auth/self-register/send-otp            (public)        -> emails a 6-digit code
4  POST /api/v1/uam/identity/auth/self-register/verify-otp          (public)        -> returns a single-use verificationToken
5  POST /api/v1/onboarding/MATRIMONY_MEMBER/submissions             (public)        -> draft submission
6  PATCH /api/v1/onboarding/MATRIMONY_MEMBER/submissions/{id}       (public)        -> answers, incl. emailVerificationToken
7  POST /api/v1/onboarding/MATRIMONY_MEMBER/submissions/{id}/submit (public)        -> APPROVED at once (review off), account + profile created, NO password sent
8  (server side, at approval) Onboarding asks UAM to email the member a second code: the same code as "Forgot password"
   (the web only calls POST /api/v1/uam/identity/auth/email/send-otp {email, userType:"CUSTOMER"} to RESEND it; 429 within 30 s)
9  POST /api/v1/uam/identity/auth/reset-password                    (public, existing) -> {email, otp, newPassword, userType:"CUSTOMER"}: the customer chooses their password
10 sign in by password or by code; the account is PENDING_ACTIVATION until Ops or an agent activates it and assigns a plan
```

Step 9 is the existing "forgot password" call; nothing new was needed for setting the password. Step 8 happens by itself: when a sign-up is approved, Onboarding calls UAM `POST /api/v1/uam/internal/self-register/send-password-code` (service token) and UAM emails the member the one-time code (template `OTP_REQUEST`, 5 minutes, the same code `reset-password` checks). The approval email also tells the customer the fallback: select "Forgot password" on the sign-in page and enter the code. The account is created with a random temporary password nobody is told, so it has no usable credential until step 9.

All calls to `/api/v1/uam/**` use the envelope `{ "requestObject": { ... } }` and answer `{ success, message, responseObject, errorCode, timestamp }`. Onboarding answers `{ status, data, message, errorCode, timestamp }`. The matrimony API answers plain JSON for success and `{ errorCode, message, ... }` for errors.

### 17.2 Public config (matrimony API)

`GET /api/v1/matrimony/config/self-registration`, no token (gateway `pathmatchers.matrimony-self-registration-config`, `permitAll` in matrimonial-api).

```json
{ "enabled": true, "passwordAtSignup": true, "requireMobileVerification": false, "showPlans": true,
  "selfPurchaseEnabled": false, "activationRequired": true, "defaultOrganizationCode": "" }
```

The same body is served to staff at `GET /api/v1/matrimony/ops/settings/self-registration` (privilege `MATRIMONY_SELF_REGISTRATION_SETTINGS_READ`).

Clients: show "Create account" only when `enabled`. On the plans screen hide Buy and Extend when `selfPurchaseEnabled` is false and show "To subscribe, contact your relationship manager or agent". `showPlans` false hides the plans entry for a customer waiting for a plan (a UI hint: the plans list call itself stays readable). `passwordAtSignup` false means the form should skip steps 8 and 9 and send the customer to sign in with a code.

### 17.3 Email verification (UAM, public, not in privilege.json)

`POST /api/v1/uam/identity/auth/self-register/send-otp`

```json
{ "requestObject": { "email": "jane@example.com", "applicationCode": "PASUPU_KUMKUMA_MATRIMONY_APP", "botToken": "<optional>" } }
```

200: `{ "success": true, "message": "If this address can be used, a code is on its way.", "responseObject": { "sent": true, "resendAfterSeconds": 30 } }`. The answer is identical whether or not the address already has an account; an existing member gets an email saying so (event `MATRIMONY_SELF_REGISTER_EXISTING_ACCOUNT`) instead of a code, and uses a send slot like a new address.

`POST /api/v1/uam/identity/auth/self-register/verify-otp`

```json
{ "requestObject": { "email": "jane@example.com", "otp": "123456", "applicationCode": "PASUPU_KUMKUMA_MATRIMONY_APP" } }
```

200: `{ "responseObject": { "verificationToken": "<opaque, 43 chars>", "expiresInSeconds": 900 } }`. The code is spent; the token is single use, bound to the email and application code, valid 15 minutes (`railcab.uam.self-register.verification-ttl-minutes`).

Error codes (the envelope's `errorCode`):

| HTTP | errorCode | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | bad email, blank fields |
| 400 | `EMAIL_NOT_ALLOWED` | domain on the blocked list, or no domain |
| 400 | `BOT_CHECK_FAILED` | a bot-check provider is enabled and refused |
| 400 | `APPLICATION_CODE_INVALID` | application code not an upper-case word |
| 400 | `OTP_INVALID` | wrong, expired, used or locked-out code (message "Invalid or expired OTP.") |
| 403 | `SELF_REGISTRATION_DISABLED` | kill switch off |
| 429 | `OTP_RATE_LIMITED` | per email (30 s between codes, 5 an hour), per client address (default 20 an hour), or token issue limit |

Difference from section 4.3: a per-email limit answers 429 for every address, registered or not, because the same counter is applied to both, so a 429 reveals nothing.

Internal (service token, used by Onboarding): `POST /api/v1/uam/internal/self-register/send-password-code` with `{ "requestObject": { "email" } }` always answers 200 (a code is sent only when the account exists and no code was sent in the last 30 seconds); and `POST /api/v1/uam/internal/self-register/verify-token` with `{ "requestObject": { "email", "token", "applicationCode" } }` answers `{ "responseObject": { "verified": true|false } }`; `true` exactly once.

Configuration (UAM): `railcab.uam.self-register.enabled` (true), `max-sends-per-ip-per-hour` (20), `verification-ttl-minutes` (15), `blocked-email-domains` (empty), `bot-check` (`none`; any other value needs a `SelfRegistrationBotCheck` bean or the service does not start). Env: `UAM_SELF_REGISTER_*`.

Storage: no new table. The code, the token and the per-address counter reuse the OTP store (`OtpChallengeManager`: salted hash, constant-time compare, attempt cap, single use, expiry) under the key prefixes `SELFREG:EMAIL:`, `SELFREG:TOKEN:` and `SELFREG:ADDR:` (the address is hashed). The `self_register_email_verification` table and purge job of section 6 are therefore not needed.

### 17.4 Onboarding (public, existing paths)

- `POST .../submissions` (create): 403 `SELF_REGISTRATION_DISABLED`; 429 `SIGNUP_RATE_LIMITED` when one client address starts more than `onboarding.self-registration.max-submissions-per-address-per-hour` (10) drafts an hour (per instance, in memory).
- `PATCH .../submissions/{id}`: put the token in the answers as `emailVerificationToken`, next to `fullName`, `mobile`, `email`.
- `POST .../submit`: after the form validates, the token is spent with UAM. 400 `EMAIL_NOT_VERIFIED` when it is missing, wrong, used, expired or for another email. The token is removed from the stored answers. `emailVerifiedFor` is remembered on the submission (new column, migration V9) so a resubmit after a failed account step for the same address needs no new code.
- Review: `onboarding.self-registration.review-required` (default false) now decides for `MATRIMONY_MEMBER`, overriding the type's own switch. False approves a valid sign-up at once.
- After approval Onboarding requests the set-password code from UAM (best effort, never fails the approval; skipped when `legacy-emailed-password` is on or the type is not `MATRIMONY_MEMBER`). The web treats status `APPROVED` as "account ready, enter the emailed code and choose your password"; `SUBMITTED` / `UNDER_REVIEW` (only when `review-required=true`) mean "we are reviewing".
- Passwords: no temporary password is held or put in the approval email (`legacy-emailed-password=false`). The approval message's `signInDetails` explains "Forgot password" and the code. `ONBOARDING_SELF_REGISTRATION_LEGACY_EMAILED_PASSWORD=true` restores the old emailed password (for an old Flutter build) until the app is updated.
- Other settings: `onboarding.self-registration.enabled`, `require-email-verification` (true).
- A person who already has an account is not created twice: UAM finds them by email or mobile and grants the application. Because the email was verified first, only the owner can reach this.

### 17.5 Matrimony API

- New field `registrationSource` on the user (`SELF`, `AGENT`, `OPS`). Migration `V45__user_registration_source.sql` adds `registration_source` (default `SELF`), an index on `(account_status, registration_source, created_at)`, and marks existing referred customers `AGENT`; Mongo documents without it read as `SELF`. `UamUserMirror` writes `SELF` for a first sign-in and `AGENT` for a customer an agent adds.
- `GET /api/v1/matrimony/ops/customers/pending-activation?source=SELF|AGENT|OPS` (optional filter; an unknown value is 400 `INVALID_REQUEST_PARAMETER`). Each row now carries `registrationSource`. Same privilege as before, still filtered by the caller's organization.
- `POST /subscriptions/purchase/{planId}` and `POST /subscriptions/confirm/{transactionId}` answer 403 `SELF_PURCHASE_DISABLED` while `app.self-registration.self-purchase-enabled=false` (default). The plans list and subscription reads are unchanged.
- `app.self-registration.activation-required=false` makes a self-registered customer ACTIVE at first sign-in (agent-added customers still wait). `profile-review-required=false` approves a self-registered profile without review when the profile is created.
- `app.self-registration.*` (env `SELF_REGISTRATION_*`): `enabled`, `password-at-signup`, `require-mobile-verification`, `profile-review-required`, `show-plans`, `self-purchase-enabled`, `activation-required`, `default-organization-code`. The switches are published to the clients; the matrimony API itself does not stop a sign-up (Onboarding and UAM do, with their own kill switches), so keep the three `enabled` flags in step.

### 17.6 Gateway and privileges

- `pathmatchers.matrimony-self-registration-config=/api/v1/matrimony/config/self-registration` (public). The UAM calls need no entry (`identity/auth/**` is already public and rate limited per address).
- One new privilege, in both `privilege.json` copies (`cmp` identical), granted to SUPER_ADMIN only: id **1052** `MATRIMONY_SELF_REGISTRATION_SETTINGS_READ`, READ, `GET /api/v1/matrimony/ops/settings/self-registration`. The pending-queue filter and activation reuse `MATRIMONY_CUSTOMER_PENDING_ACTIVATION_LIST` and `MATRIMONY_CUSTOMER_ACTIVATE`. There is no update privilege: the settings change by deployment configuration (the override screen of section 7 is not built).

### 17.7 Notifications

NMS has a new event `MATRIMONY_SELF_REGISTER_EXISTING_ACCOUNT` (email template, variable `{{email}}`). The code uses the existing `OTP_REQUEST` template with the purpose "Create your account". The approval message is the existing `MATRIMONY_ONBOARDING_APPROVED` with the new `signInDetails` text. The new texts are English only and need a native-speaker review.

### 17.8 Not built, and differences

- The per-address submission cap in Onboarding is in memory per instance; the gateway limiter and the UAM address limiter are the shared protection.
- Not built: assigning a plan to an already activated self-registered customer, `registrationSource` in the agent's referral list, the Ops settings override screen, phone verification at sign-up, and a CAPTCHA provider (only the hook).
- Deploy order and the old-Flutter switch: section 15, plus `ONBOARDING_SELF_REGISTRATION_LEGACY_EMAILED_PASSWORD=true` while an older app is in use.

### 17.9 Answers to the web fork's checklist

| Web expectation | Built |
|---|---|
| Public `GET /config/self-registration` with `enabled`, `showPlans`, `selfPurchaseEnabled`, `defaultOrganizationCode`, password flag | Yes. Keys: `enabled`, `passwordAtSignup`, `requireMobileVerification`, `showPlans`, `selfPurchaseEnabled`, `activationRequired`, `defaultOrganizationCode` (the password flag is `passwordAtSignup`) |
| Proof of email as answers key `emailVerificationToken`; `verify-otp` takes `applicationCode`; `BOT_CHECK_FAILED`, `EMAIL_NOT_ALLOWED` | Yes (also `APPLICATION_CODE_INVALID`, `OTP_INVALID`, `OTP_RATE_LIMITED`, `SELF_REGISTRATION_DISABLED`, `EMAIL_NOT_VERIFIED`, `SIGNUP_RATE_LIMITED`) |
| `APPROVED` means account ready, then code + new password via `reset-password`; second code email sent by Onboarding at approval | Yes, built after the first build (17.1 step 8). `SUBMITTED`/`UNDER_REVIEW` only occur with `review-required=true` |
| Same answer whether or not the email has an account | `send-otp`: yes, identical answer and limits. `submit`: an existing member is approved the same way (no 409), because the email was verified first. The one visible difference is the "you already have an account" email instead of a code at `send-otp`, so a member who already has an account cannot complete step 4 and is not told why on screen |
| Ops pending queue `source=SELF|AGENT|OPS`, rows with `registrationSource` | Yes |
| `GET /account/me` returns `accountStatus` `PENDING_ACTIVATION` | Existing field `accountStatus` on `AccountSelfResponse`; a self-registered customer is `PENDING_ACTIVATION` unless `activation-required=false` |

Mismatch with the design text: section 4.4 said Onboarding sends the code through a new template; it reuses the `OTP_REQUEST` template (purpose "Sign-in verification"), so the email reads like a sign-in code, not "choose your password". A dedicated template is a small NMS follow-up.
