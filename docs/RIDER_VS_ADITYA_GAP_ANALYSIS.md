# Rider Platform vs Aditya Railcab: gaps to replace it completely

**Question answered:** what does the Rider enterprise platform lack today for it to replace the Aditya Railcab monolith (`aditya-railcab/Backend-Java`, `Admin`, `Flutter User`, `Flutter Driver`, `Website`)?
**Assumptions you gave:** `Rider_BookingsAPI` is being deleted and is excluded. Rider replaces Aditya in full.
**Date:** 2026-10-05.

## How to read this

- This is a **read-only code comparison** made by listing controllers and reading files. Nothing was compiled, run or load-tested.
- **Present** means a matching module exists, not that it behaves the same as Aditya. **Missing** means no hit in the services examined, not proof of absence from the whole repo.
- Items marked *(inferred)* come from names or structure. Line numbers appear only where the file was read directly.
- Paths are relative to `bestride-rider-app` unless they start with `aditya-railcab`. Short forms: **PS** = `Rider_PaymentService`, **AW** = `Rider_AdminWeb/src/app`, **RW** = `Rider_Web/src/app`, **CA** = `Rider_CustomerApp/lib`, **DA** = `Rider_DriverApp/lib`.
- Secret values are never printed. Where a default secret exists, only its location is given.
- The companion document `aditya-railcab/RAILCAB_GAP_ANALYSIS.md` lists Aditya's own defects. They matter here because a port must not copy them (see section 6).

---

## 1. Executive summary

**Rider is not ready to replace Aditya.** It is ahead of Aditya on identity, RBAC, workflow and the admin shell, and it has most of the cab building blocks. But the whole IRCTC train business has no home once BookingsAPI goes, the money back-office is incomplete, and several cab flows are broken or half-built.

| Area | Rating | One-line reason |
|---|---|---|
| Train (IRCTC) vertical, all layers | **Missing** | No service, no admin screens, no customer-app screens once BookingsAPI is deleted |
| Cab booking and ride lifecycle | Partial | Core flow works. Scheduled rides never dispatch, there is no reschedule or reminder, and dispatch runs one batch with no retry |
| Cab dispatch and realtime | Partial | No retry or sequential mode, no competing-driver notice, no stale-driver sweep, no reconnect redelivery |
| Cab safety (SOS, calls, tracking link) | Partial | SOS does not alert trusted contacts immediately, no public share link, no masked calls |
| Payments (collect) | Partial | Razorpay orders, webhook and top-up work. No driver UPI QR, no amount checks, defects in refunds and wallet balance |
| Payments (back-office) | **Missing** | No payout approval flow, no cash-owed ledger, no settlement reconciliation, no franchise share, no coupons at payment |
| Tax and invoicing | **Missing** | No persisted GST invoices, credit notes, sequential numbering, TCS/TDS or PDF |
| Identity and access | Adequate | Permission-based RBAC, TOTP MFA, lockout, session handling. OTP brute-force and MFA bypass via OTP login are open |
| KYC and onboarding | Partial | Form engine, workflow approval and DMS exist. No bank verification, no CloudFront-style signing |
| Notifications | Partial | FCM, in-app, SMS, email, WhatsApp and templates exist. No Fast2Sms, user preferences are never enforced |
| Compliance (DPDP, consent, encryption) | **Missing** | No consent records, erasure, export or field encryption anywhere |
| Content and config (banners, FAQs, app-version, CMS) | **Missing** | Settings screen is an unpersisted in-memory map |
| Admin web | Partial | Cab, finance, support and fares exist. No train operations, coupons, FAQs, banners, SOS, complaints or live map |
| Customer and driver apps | Partial | Cab features are broad. Train vertical absent. No localisation, no deep links. Driver app lacks QR collection |
| Public website and CMS | **Missing** | Aditya's marketing site and CMS have no Rider counterpart |
| Observability | Partial | Metrics and tracing are in 5 services but not Onboarding, Workflow or AdminAPI. No structured logs |
| Engineering and delivery | **Missing** | No CI/CD for any backend service, thin tests, Kubernetes manifests for 4 of 8 platform services |

**Where Rider is already ahead of Aditya** (keep and build on these): working permission-based RBAC with gateway-enforced privileges, TOTP MFA and lockout, a generic workflow engine for approvals, a DMS with scanning and retention, an audit capture filter in AdminAPI, 7-language web i18n, an idempotent webhook handler with ShedLock-protected payment polling, a durable outbox in Payment, Ride and Dispatch, and WebSocket topic authorisation by ride participation.

---

## 2. What Rider has, mapped to Aditya

| Aditya capability | Rider home | Status |
|---|---|---|
| Fare estimate, ride creation | `Rider_RideService`, `Rider_PricingService`, `Rider_LocationService` | Partial |
| Driver matching, offers | `Rider_DispatchService`, `Rider_LocationService` (Redis H3 index) | Partial |
| Chat, call signalling | `Rider_RideService` | Partial |
| SOS | `Rider_RideService` (`SosService`, escalation scheduler) | Partial |
| Wallet, top-up | `Rider_PaymentService` | Partial |
| Razorpay orders, webhook, refunds | `Rider_PaymentService` | Partial |
| Cash collection | `PS` `PaymentService.captureCash` | Partial |
| Driver earnings, payout requests | `Rider_DriverEarningsService`, `PS/driver` (two overlapping copies) | Partial |
| Coupons, offers | `Rider_PricingService` and `Rider_CustomerService` (two copies) | Partial |
| Ratings | `Rider_CustomerService` | Partial |
| Corporate accounts | `Rider_CustomerService` | Partial |
| Split fare | `PS/splitfare` | Partial |
| Support tickets | `Rider_CustomerService`, `Rider_AdminAPI/support` | Partial |
| Login (phone OTP, email OTP, Google) | `Rider_UAM` | Partial |
| Staff RBAC, MFA, audit | `Rider_UAM`, `Rider_ApiGateway`, `Rider_AdminAPI` | Present |
| KYC and onboarding | `Rider_OnboardingService`, `Rider_WorkflowService`, `Rider_DMS` | Partial |
| Notifications | `Rider_NMS` | Partial |
| Admin portal | `Rider_AdminWeb`, `Rider_AdminAPI` | Partial |
| **Train (IRCTC)** | none | **Missing** |
| **Banners, FAQs, app-version, public config** | none | **Missing** |
| **Franchise owners and payouts** | none | **Missing** |
| **CMS (wadmin) and public site** | none | **Missing** |

---

## 3. Gap register

Severity: **C** Critical, **H** High, **M** Medium, **L** Low. Effort: **S** days, **M** weeks, **L** months. "Aditya ref" points at the behaviour to match.

### 3.1 Train (IRCTC): the whole vertical

Once BookingsAPI is deleted, nothing train-related remains in Rider. (BookingsAPI had a 163-line IRCTC controller covering PNR, search, availability and `booking/initiate`. Aditya's implementation is far fuller, so port Aditya's rather than salvage it.)

| ID | Gap | Aditya ref | Sev | Fix | Effort |
|---|---|---|---|---|---|
| TRN-01 | No train service | `aditya-railcab/Backend-Java/.../train/irctc/**` (`TrainSearchService`, `TrainBookingService` 961 lines, `TrainBookingCancellationService` 1,178 lines) | **C** | New `Rider_TrainService` (Spring Boot, own DB). Search, availability, calendar, schedule, boarding stations, PNR, stations | L |
| TRN-02 | Booking through the IRCTC webview and callback | `TrainWebviewService`, `PublicApiController` `booking-return` | **C** | Rebuild with **authenticated callbacks and a server-side confirmation** (see section 6). Do not copy the open `booking-return` | M |
| TRN-03 | Cancellation, TDR, Vikalp, refund details | `TrainBookingCancellationService` | **H** | Port with typed errors (timeout vs IRCTC rejection) and transactions | L |
| TRN-04 | IRCTC id linking, Aadhaar OTP, travel users | `UserIrctcAccountsService`, `AadhaarOtpService` | **H** | Port. Fix staging URLs, add ownership proof, capture real Aadhaar consent | M |
| TRN-05 | Reconciliation of train bookings and payments | `TrainReconciliationService` | **H** | Port with a lock (Rider's Workflow `SchedulerLock` pattern or ShedLock), a timeout-to-fail state and auto-refund | M |
| TRN-06 | Class commissions and train fee config | `admin/trainclasscommissions` | **M** | Port to the train service plus an admin screen | S |
| TRN-07 | Ticket PDF | `train/irctc/ticket/*` | **M** | Port | S |
| TRN-08 | Train payments in the payment service | Aditya paid via Razorpay inside `TrainBookingService` | **H** | Add a train payment type to `Rider_PaymentService`, bound to a server-stored order and amount | M |
| TRN-09 | Admin train screens | Aditya `Admin/src/features` | **H** | See ADM-01 to ADM-06 | L |
| TRN-10 | Customer app train screens | Aditya `Flutter User/lib/screens/train/**` | **H** | See APP-01 | L |

### 3.2 Cab: ride, dispatch, realtime

| ID | Gap | Evidence | Sev | Fix | Effort |
|---|---|---|---|---|---|
| CAB-01 | **Scheduled rides never reach dispatch.** The activator moves SCHEDULED to CREATED but never starts the search. `startSearch` is private and only called from `createRide`. | `Rider_RideService/.../ScheduledRideService.java` L96-113; `RideService` L146 | **C** | Publish the same ride-created event on activation. Add a lock and a `scheduled_at` index | S |
| CAB-02 | No reschedule or reminder for scheduled rides | Not found in `ScheduledRideController` or services | **M** | Add reschedule endpoint and a reminder job through NMS | M |
| CAB-03 | Dispatch tries one batch (3 drivers) and stops. No sequential mode, no retry rounds, previously offered or declined drivers are not excluded | `DispatchService` L51-104; `OfferTimeoutService` javadoc says it does not trigger the next batch | **H** | Retry loop with exclusion list, configurable batch size, sequential and broadcast modes | M |
| CAB-04 | Drivers who lose an offer are not told it is gone | `DispatchService` | **M** | Notify competing drivers when one accepts. Check offer is still open in `acceptOffer` | S |
| CAB-05 | No heartbeat or stale-driver auto-offline | `Rider_LocationService`, driver status flow | **H** | Sweeper that marks silent drivers OFFLINE | S |
| CAB-06 | Fare not locked at booking. Estimate failures are swallowed and a ride can be created with no fare. `verifyQuote` exists but `createRide` never calls it. Final fare is taken from the driver app | `RideService` L96-148, L552 | **H** | Quote token on `CreateRideRequest`, server-side fare recomputation at completion | M |
| CAB-07 | Demand-based surge is wired to nothing (callers pass `null`, so surge is always 1.0). Time-based surge is a hard-coded 22:00-06:00 window | `FareCalculationService` L40-43 | **M** | Admin-managed surge rules (time and demand) as in Aditya `surge_rules` | M |
| CAB-08 | Cancellation fee is one flat amount from DRIVER_ARRIVING only. No grace window, no per-vehicle fee, no driver late-cancel penalty. The transition is always recorded as rider-cancelled | `RideService.cancel` L413-445 | **M** | Fee rules, driver penalty, record who cancelled | M |
| CAB-09 | Start-ride OTP check is skipped when the OTP is blank, and there is no attempt limit | `RideService` L310 | **H** | Require the OTP, limit attempts | S |
| CAB-10 | No route log. The location relay is in-memory only | `DriverLocationRelayService` | **M** | Persist breadcrumbs (Aditya `route_logs`) | M |
| CAB-11 | No public tracking share link or token | Not found | **M** | Token entity, unauthenticated read path with expiry (Aditya `/share/{token}`) | M |
| CAB-12 | Masked calls: signalling only, no telephony relay or number masking | `CallSignalingService` javadoc | **L/M** | Telephony provider integration if required | M |
| CAB-13 | Realtime: no redelivery on reconnect, no single active socket per driver, no sequence numbers or acks. `/ws` allows any origin and uses the simple in-memory broker | `WebSocketRelayPublisher` javadoc; `WebSocketConfig` | **M** | Replay from the last event id on reconnect, restrict origins, ack protocol | M |
| CAB-14 | No ShedLock on offer timeouts, scheduled-ride activation or the outbox pollers (Dispatch has no ShedLock dependency) | `OfferTimeoutService`, `ScheduledRideService`, `DurableEventOutbox` | **H** | Add locks. Duplicate runs double-write EXPIRED events and penalise driver scores twice | S |
| CAB-15 | No unique rule for one active ride per customer or one assignment per driver | `Rider_RideService` V1 migration | **M** | Partial unique indexes | S |

### 3.3 Cab: safety, ratings, promos, support

| ID | Gap | Evidence | Sev | Fix | Effort |
|---|---|---|---|---|---|
| SAF-01 | SOS persists and logs only. Trusted contacts are not alerted at SOS time, only ops after escalation. Only one emergency contact is stored | `SosService.createAlert`; `trusted_contact_alerts` table is only written on account deletion | **H** | Alert trusted contacts and ops immediately through NMS | M |
| SAF-02 | SOS logs exact user lat/lng at WARN | `SosService` | **M** | Remove or mask | S |
| RAT-01 | Drivers cannot rate customers. No tags, no skip. No unique `(ride, rater)`, and the rating does not check the ride belongs to the rater | `RatingService` L36-40 | **M** | Two-way ratings, tags, skip, uniqueness | M |
| PRM-01 | **Promo usage is never recorded.** `recordUsage` has no callers, so `used_count` and usage limits are never enforced. Promo tables are duplicated across Pricing and Customer | `PromoCodeService` | **H** | Single owner for promos, record usage in the payment/ride completion path, make redemption atomic | M |
| PRM-02 | No admin API to create or edit promos, and no coupon notify | Not found in Pricing or Customer | **M** | Admin CRUD plus broadcast through NMS | M |
| SUP-01 | Support is tickets only. No complaint reasons, driver complaints, contact-us, driver support or messages, and no ticket replies | `Rider_CustomerService` support package; AW has no complaints screen | **M** | Add driver-side support and complaint types | M |
| PDF-01 | Ride invoice is JSON only. No PDF, tax fields hard-coded 0.0, invoice number derived from the ride id | `InvoiceService` | **M** | See TAX-01 | M |
| CORP-01 | Corporate accounts are CRUD only. Nothing charges credit or checks enrolment | `CorporateController` | **M** | Credit use at payment, billing cycle | L |

### 3.4 Payments and finance

| ID | Gap | Evidence | Sev | Fix | Effort |
|---|---|---|---|---|---|
| PAY-01 | **No authorisation on payment, wallet and refund endpoints.** `OwnershipGuard` exists in `PS/security` but no controller calls it. Any logged-in user could likely refund a payment or read another customer's wallet (gateway privilege check not verified) | `Rider_PaymentService/.../security/OwnershipGuard` (no call sites) | **C** | Enforce ownership and roles on every controller. Verify the gateway filter covers `refund` | S |
| PAY-02 | Wallet balance sums only the latest 50 transactions, so it is wrong after 50 entries. Debits are not locked, so concurrent debits can overspend | `WalletService.getBalance` (`findTop50...`) | **C** | Compute from a maintained balance row or a full sum, lock or use an atomic update, add a unique key on ledger rows | S |
| PAY-03 | Online refund can pay twice: Razorpay refund plus wallet credit. No refund idempotency, no refund table, no cumulative amount tracking. A partially refunded payment cannot be refunded again | `PaymentRefundService`, `AdminPaymentService` | **C** | Refund ledger with unique reference, one refund destination per request, idempotent gateway calls | M |
| PAY-04 | Client-supplied amount is trusted at payment creation, and the webhook and poller never compare the Razorpay-reported amount with the stored amount. No client verify endpoint | `PaymentService.createPayment`, `PaymentWebhookHandler` | **H** | Compare order amount to the server fare, compare captured amount, status and currency | S |
| PAY-05 | A late `payment.failed` can overwrite CAPTURED. Payment id is overwritten on each event. Webhook transaction makes external calls | `PaymentWebhookHandler` | **H** | State-machine guard, move side effects to the outbox | S |
| PAY-06 | Webhook handles only captured, order.paid and failed. `refund.*`, `qr_code.credited`, `payment.authorized` and settlement events are ignored | `PaymentWebhookHandler` | **M** | Handle the missing events | M |
| PAY-07 | **No UPI QR for online payment collected by the driver** | Not found (Aditya `QrCodeGatewayClient`, `PaymentQrReadyPayload`) | **H** | Razorpay QR creation, `qr_code.credited` webhook, driver-app QR sheet | M |
| PAY-08 | Cash trips: no "driver owes platform" ledger. The platform fee on a cash ride is not recorded as a debt. Flat fee percent | `PaymentService.captureCash`, `DriverEarningsService` | **H** | Driver wallet with negative balance or owed-fee ledger (Aditya `RideEarningDeductions`) | M |
| PAY-09 | Payouts are request-only. No approve, reject or mark-paid flow, no UTR, no bank file or payout API, no maker-checker. Admin `initiatePayout` creates an empty batch. Two overlapping implementations, one with no cap and no one-pending rule | `DES/payout/.../DriverPayoutService`, `PS/driver/.../DriverPayoutService`, `ADM/finance/service/FinanceService` | **H** | One payout service with a state machine, approval step, bank-file or RazorpayX integration, and a partial unique index for one pending payout | L |
| PAY-10 | No driver wallet or balance ledger. Earnings are recomputed from ride history in one service and stored per ride in another, with no unique index on `ride_id` | `DES/earnings/service/EarningsCalculator`, `PS/driver/service/DriverEarningsService` | **H** | Single earnings ledger, unique per ride | M |
| PAY-11 | **Settlement reconciliation is fictional.** A scheduler marks CAPTURED payments SETTLED after N hours with no call to Razorpay | `SettlementScheduler`, `PaymentSettlementService` | **H** | Pull Razorpay settlements, match to payments, report mismatches | L |
| PAY-12 | Franchise or owner share and franchise payouts: none | Not found (Aditya `franchise/*`, `FranchisePayoutEntity`) | **M** (if franchises are live) | New module or inside Payment | L |
| PAY-13 | Corporate billing, split-fare gateway payment per share, incentives folded into payouts: not wired | `PS/splitfare`, incentive tables | **M** | Wire to `payments`, settle into payouts | M |
| PAY-14 | Incentive logic duplicated in two services, and `driver_incentives` in DriverEarnings has no unique key, so duplicate awards are possible | `DES` V1 | **M** | One owner, unique (driver, rule, week) | S |
| PAY-15 | Gateway calls run inside `@Transactional`, which can leave an orphan Razorpay order. Refund client calls `.block()` with no timeout. No retries, and no breaker config seen in Payment itself | `createPayment`, `createTopupSession`, `RazorpayRefundClient` | **M** | Persist first, call after commit, add timeouts and Resilience4j | M |
| PAY-16 | AdminAPI has a second Razorpay webhook that **accepts any body when no secret is set** on a `permitAll` path, and does nothing | `ADM/webhook/WebhookService`, `SecurityConfig.java:43` | **M** | Delete it or make it fail closed | S |
| PAY-17 | `app.razorpay.key-id` defaults to a hard-coded test key id (not a secret). Bank account and IFSC stored plaintext in `driver_payouts`. Payer PII stored in `payments`. Provider error bodies logged | `application.properties:31`, `driver_payouts` | **M** | Remove default, encrypt (see PLT-08), stop logging bodies | S |
| PAY-18 | Admin finance overview and GST report use heuristic ride-fare maths (15% commission, 18% GST assumed). No CSV or Excel export | `FinanceService.completedRideEarnings` | **M** | Compute from the ledger, add exports | M |
| MON-01 | **All money is `double`.** No `BigDecimal` or paise column in Payment, Earnings, Ride, Pricing or Customer | Entities and migrations of those services | **H** | Move to minor units (bigint) or `numeric(14,2)` before real money flows. Cheaper now than after launch | L |
| TAX-01 | **No GST invoices.** Customer invoice is computed on the fly, not stored, not sequential (`RC-yyyyMM-last6(rideId)`), tax fields 0.0, no GSTIN. Admin `invoices/generate` returns `draft-<millis>`, `invoices/{id}/pdf` returns text. Receipt numbers are random | `InvoiceService`, `ADM/finance/controller/FinanceController` | **H** | Persisted, sequential, tax-compliant invoices and credit notes, PDF output. Needs your tax advisor | L |
| TAX-02 | No TCS or TDS on driver payouts | Not found | **M** | Decide applicability, then implement | M |

### 3.5 Platform: identity, KYC, notifications, config, compliance

| ID | Gap | Evidence | Sev | Fix | Effort |
|---|---|---|---|---|---|
| PLT-01 | **OTP brute force is possible.** No attempt counter, no resend cooldown, OTP stored in plaintext in Mongo and compared with non-constant-time `equals`. The only throttle is the gateway's per-IP limit | `Rider_UAM/.../otp/UamOtpAuthService.java` L130; `MongoOtpStore` | **H** | Attempt limit with lockout, per-target cooldown, hash the OTP, constant-time compare | S |
| PLT-02 | **Phone OTP login cannot sign up a new user** ("No registered account found"). Aditya creates the user on first OTP login | `UamOtpAuthService` L55-71 | **H** | Add OTP sign-up or a registration step for customers and drivers | M |
| PLT-03 | OTP login issues `mfaVerified=false` and skips the TOTP check, so MFA is bypassed by switching to OTP login. MFA is not required for ADMIN by default | `AuthService` L80-96, OTP login paths | **H** | Require MFA for staff roles on every login path | S |
| PLT-04 | `railcab.uam.otp.expose-otp` returns the OTP in the API response when true. Default is false | `application.properties:110` | **M** | Fail startup if true outside `local` | S |
| PLT-05 | No refresh-token reuse detection | `LoginSessionService` | **M** | Token families, revoke-all on reuse | M |
| PLT-06 | Authorisation in AdminAPI relies on the gateway alone (one `@PreAuthorize` in `src/main`). `/api/internal/**` is `permitAll` there with only an internal JWT filter | `Rider_AdminAPI` | **H** | Method-level security in AdminAPI | M |
| PLT-07 | No generic maker-checker. Only workflow-based approvals (definitions, onboarding, support review). Fares, payouts, config and refunds are single-step | `WorkflowService`, `AdminSupportReviewController` | **H** | Route money and config actions through Workflow approvals (the engine already supports a second approver) | M |
| PLT-08 | **No PII encryption at rest** (bank details, phone, email, KYC). No field-level encryption in any service examined | No `Cipher`/`AttributeConverter`/Jasypt hits | **H** | KMS-backed field encryption for identity and bank fields | M |
| PLT-09 | **No consent, DPDP erasure, export or retention** apart from DMS document retention | No hits | **H** | Consent ledger, anonymisation and purge jobs, export endpoint, notice | L |
| PLT-10 | Public onboarding endpoints (`active-schema`, `submissions/**`) are unauthenticated and trust a `userId` in the body, so a caller can submit or upload as another user | `Rider_ApiGateway/.../application.properties:187-188` | **H** | Authenticate, take the user id from the token | S |
| PLT-11 | Hard-coded fallback secrets in Onboarding and AdminAPI (JWT secrets, internal service token, datasource password), including a literal internal JWT secret with no env override. Gateway has a fallback for `INTERNAL_SECRET_KEYS` | `Rider_OnboardingService`, `Rider_AdminAPI/.../application.properties:110` | **H** | Remove defaults, fail fast like UAM and DMS do | S |
| PLT-12 | Onboarding and Workflow default to the `dev` profile. NMS hard-sets `spring.profiles.active=mongo`, so the env var cannot select `prod` | `application.properties` of those services | **M** | Explicit profile required | S |
| PLT-13 | Vault is wired for Gateway, UAM, NMS, DMS and ServiceRegistry only. Onboarding, Workflow and AdminAPI have none | `build.gradle` files | **M** | Add the Vault profile | M |
| PLT-14 | **No banners, FAQs, app-version or public config endpoints.** `SettingsController` in AdminAPI is an in-memory map: not persisted, shared across threads, accepts any key, lost on restart | `ADM/settings/SettingsController` | **H** | Real config store (persisted, validated, versioned) plus banner/FAQ/app-version APIs | M |
| PLT-15 | Audit capture swallows exceptions silently | `AuditCaptureFilter.java` L95 | **M** | Log and alert on audit failure | S |
| PLT-16 | No CMS (wadmin) and no franchise module | Not found | **M** | Decide scope (see section 7) | L |
| PLT-17 | Reports: no async report jobs, no CSV/XLSX export | `AdminAPI/analytics`, `dashboard` only | **M** | Report-job entity and exporter | M |
| NTF-01 | NMS has no Fast2Sms. Providers are Twilio and Digimile. Default SMS provider is Twilio, which does not suit India DLT. Digimile supports DLT ids | `Rider_NMS` | **M** | Choose and configure a DLT-registered provider, or add Fast2Sms | S |
| NTF-02 | **User notification preferences are stored in UAM but never enforced by NMS** | No reference in `Rider_NMS/src/main` | **M** | Preference check before send (Aditya `UserPushPreferenceGate`) | S |
| NTF-03 | NMS broadcast scheduler has no lock or claim, so 2+ instances send the same broadcast twice | `BroadcastDispatchScheduler.dispatchDue()` | **H** | Claim rows or add a lease | S |
| NTF-04 | Firebase push defaults to disabled in NMS (`nms.firebase.enabled=false`); WebSocket relay off by default | `application.properties` | **L** | Enable per environment, document | S |
| KYC-01 | Driver bank details are a form field only: no verification, no encryption. DMS has HMAC download tokens and S3 but no CloudFront signer | `DefaultOnboardingDefinitions.java:75`, `DMS DocumentDownloadTokenService` | **M** | Bank verification, decide on signed CDN URLs | M |
| SEC-01 | Gateway CORS default includes `localhost:*`, a raw IP, and allows `null` origin for the payment callback. Only Spring Security default headers, no HSTS or CSP set explicitly | `Rider_ApiGateway/.../application.properties:133` | **M** | Per-environment origin lists, security headers | S |
| SEC-02 | Rate limits are per user/IP, not per phone or OTP target. Only Search has its own rate-limit filter | Gateway `RedisRateLimiter`; `RateLimitFilter` in Search | **M** | Per-target limits for OTP and promo checks | S |

### 3.6 Admin web (Aditya Admin → Rider AdminWeb)

| ID | Aditya screen | Rider equivalent | Status | Sev |
|---|---|---|---|---|
| ADM-01 | Train bookings: drawer, cancel, cancellation fee, refund, export | `AW/train-bookings` (173 lines): list with status tabs and paging only | Partial | **H** |
| ADM-02 | Refunds and stuck payments | `AW/finance` has refund handling. No stuck-payments screen | Partial | **H** |
| ADM-03 | TDR tracking | None | Missing | **H** |
| ADM-04 | PNR lookup | Only a field inside other screens | Missing | **M** |
| ADM-05 | Reconciliation | No screen (references in finance transaction detail) | Missing | **H** |
| ADM-06 | Vikalp, train class commissions, train alerts | None | Missing | **M** |
| ADM-07 | Coupons | None | Missing | **H** |
| ADM-08 | FAQs, banners (cab and train) | None | Missing | **M** |
| ADM-09 | SOS alerts monitoring | None | Missing | **H** |
| ADM-10 | Driver complaints | None (support tickets only) | Missing | **M** |
| ADM-11 | Live map | No map component found in AW | Missing | **M** |
| ADM-12 | Ratings and feedback moderation | Rating stats only | Partial | **L** |
| ADM-13 | Rides: cancel action, export | List and detail dialog, no cancel action or export seen | Partial | **M** |
| ADM-14 | Customers list with status toggle and export | `AW/admin-users` manages staff only. Customers are in `RW/onboarded-users` | Partial | **M** |
| ADM-15 | Async report jobs | `AW/analytics` only | Partial | **M** |
| ADM-16 | KYC re-upload request | Approve, reject, suspend exist. Re-upload not verified | Partial | **L** |
| ADM-17 | Platform config, app-version | `AW/settings` backed by the in-memory stub (PLT-14) | Partial | **H** |

**Already better in Rider:** admin RBAC with permission guards (`AW/auth/permission-guard.ts`), audit viewer (`AW/audit`), vendors and vendor portal, fleet, station queue, fare engine, finance with invoice PDF and transaction detail, workflow and IAM consoles, 7-language i18n.

### 3.7 Mobile apps

| ID | Gap | Evidence | Sev | Effort |
|---|---|---|---|---|
| APP-01 | Customer app has **no train vertical**: search, availability, PNR, webview booking, cancel/TDR, ticket PDF, IRCTC account linking, passengers. Only an unused `irctcDioProvider` exists | `CA/app_config.dart`, `dio_client.dart`; Aditya `Flutter User/lib/screens/train/**` | **H** | L |
| APP-02 | Driver app: no UPI QR payment sheet, no complaints, no dedicated tickets, no delete-account, no emergency-contact screen | `DA` (cash only via `confirmCash()`) | **H** | M |
| APP-03 | **No localisation in either app** (`intl` present, no `l10n`, ARB files or `flutter_localizations`). Web has 7 languages | `CA`, `DA` pubspec | **M** | M |
| APP-04 | No deep links or dynamic links in either app. No device-integrity guard or certificate pinning found | Aditya has `deep_link_service`, `device_integrity_guard`, `pinned_http_client` | **M** | M |
| APP-05 | No version-check service in the driver app (depends on PLT-14) | Aditya `version_check_service` | **M** | S |
| APP-06 | Customer app: dedicated SOS screen and ticket list are partial. SOS endpoint exists | `CA/.../safety_center_screen.dart` | **M** | S |
| APP-07 | Only an Android target for both apps plus web. No mobile CI. Tests are one default widget test each | `android/`, `test/` | **M** | M |
| APP-08 | Driver app has no dedicated reviews screen or rider rating | `DA` | **L** | S |

### 3.8 Website

| ID | Gap | Sev | Effort |
|---|---|---|---|
| WEB-01 | Aditya's public marketing site (`Website/`: Home, Company, Services, Gallery, FAQs, Contact, Legal, Privacy, Terms, floating chat, JSON content) has **no Rider counterpart**. No CMS-driven pages, no public ride-tracking share page | **M** | L |

### 3.9 Observability, delivery, quality (cross-cutting)

| ID | Gap | Evidence | Sev | Effort |
|---|---|---|---|---|
| ENG-01 | **No CI/CD for any backend service.** Jenkinsfiles exist only for `Rider_Web`, `Rider_AdminWeb` and `Rider-angular-common` | Repo search | **H** | M |
| ENG-02 | Kubernetes manifests for UAM, NMS, DMS and Gateway only. None for Onboarding, Workflow, AdminAPI, ServiceRegistry or the cab services *(cab services not checked)*. No Terraform. `infra/` holds one SQL init script | `*/ops/k8s`, `infra/` | **M** | L |
| ENG-03 | Metrics registry missing in Onboarding, Workflow and AdminAPI. AdminAPI exposes `prometheus` with no registry, so the endpoint returns nothing | `build.gradle` files | **M** | S |
| ENG-04 | Tracing absent in Onboarding, Workflow and AdminAPI. Correlation filter absent in Onboarding and AdminAPI | Same | **M** | S |
| ENG-05 | No structured logs. Alerts exist only for DMS (`Rider_DMS/ops/prometheus/alerts.yaml`) | Repo search | **M** | M |
| ENG-06 | Thin tests: about 83 `@Test` in the six cab services, about 42 in Payment, 14 in Earnings, AdminAPI 3, Onboarding 7, ServiceRegistry 0. Testcontainers used in one NMS test only. Untested: scheduled rides, SOS, cancel fee, offer timeout, matching, promo, WebSocket authorisation, webhook signature failures, concurrent wallet debits, double refund, authorisation | Test directories | **H** | L |
| ENG-07 | No rate limiting beyond the gateway except Search | Cab services | **M** | S |
| ENG-08 | Time handling uses `LocalDateTime` throughout (no zone) in cab services | Ride/Pricing/Customer | **M** | M |
| ENG-09 | No cross-service foreign keys (by design for microservices) but also no uniqueness on key business pairs in several tables (see CAB-15, RAT-01, PAY-10, PAY-14) | Migrations | **M** | S |
| ENG-10 | Web tests: one default spec per web app. Mobile: default widget tests | Spec files | **M** | M |
| ENG-11 | Docs missing: `docs/design/...` referenced by config does not exist; `CLAUDE.md` coverage for Rider services is limited | `application.properties` references | **L** | S |

---

## 4. New services and components to build

| # | Build | Closes |
|---|---|---|
| 1 | **`Rider_TrainService`** (IRCTC): search, booking with authenticated callback, cancel/TDR/Vikalp, linking, reconciliation, ticket PDF | TRN-01 to TRN-08 |
| 2 | **Ledger, settlement and tax capability**: a refund ledger, driver payout state machine, cash-owed ledger, Razorpay settlement reconciliation, GST invoices and credit notes. Put it in `Rider_PaymentService` or a new `Rider_LedgerService`; split only if the team boundaries need it | PAY-03, 08, 09, 10, 11, TAX-01, 02 |
| 3 | **Config and content capability** (persisted platform config, banners, FAQs, app-version): can live in AdminAPI backed by a real table, or a small `Rider_ConfigService` | PLT-14, ADM-08, APP-05 |
| 4 | **Consent and privacy capability** (consent ledger, erasure, export, retention): inside UAM | PLT-09 |
| 5 | **Shared libraries** (not services): idempotency keys, outbox with DLQ, ShedLock/lease lock, field-level encryption, rate limiter | CAB-14, PLT-08, ENG-07 |
| 6 | **Optional:** franchise module, public website plus CMS, masked-calls provider | PAY-12, WEB-01, CAB-12 |
| 7 | **UI work:** AdminWeb train module, coupons, FAQs, banners, SOS, complaints, live map; customer-app train module; driver-app QR sheet; localisation | ADM-*, APP-* |

---

## 5. What to verify before deleting `Rider_BookingsAPI`

| BookingsAPI feature | Where it lives now | Check before deleting |
|---|---|---|
| Realtime sockets | `Rider_RideService` | Confirm both apps connect to RideService, not BookingsAPI |
| Maps and Places | `Rider_LocationService` | Place search exists but there is no place-details or session token (Aditya parity) |
| Stations, IRCTC | **none** | Build TRN-01 first or accept train is offline |
| Cash payment | `PS` `PaymentService.captureCash` | Confirm the apps call it. It trusts a driver or rider assertion |
| BookingsAPI `AuthController` | `Rider_UAM` | UAM's phone OTP **cannot sign up new users** (PLT-02). If BookingsAPI handled registration, deleting it removes sign-up |
| Wallet, split fare, incentives, corporate, offers, support | `Rider_PaymentService`, `Rider_CustomerService` | Duplicates exist. Pick one owner each, especially promos (PRM-01) and incentives (PAY-14) |
| Device tokens | `Rider_NMS` | Confirm apps register tokens there |
| Trusted-contact alerts | `Rider_CustomerService` | Alerts are not sent (SAF-01) |
| `RideLifecycle`, `DriverBooking` controllers | `Rider_RideService`, `Rider_DispatchService` | Not compared line by line. Run a flow test |

---

## 6. Do not copy these Aditya defects into the Rider port

These are in the companion Aditya analysis and would be easy to port by accident:

1. The IRCTC `booking-return` callback is unauthenticated and its payload is trusted. Authenticate it and confirm server-side with IRCTC.
2. Train payment verification takes the order id from the request and never compares the amount. Always use the stored order and verify amount, status and currency with Razorpay.
3. The default profile is `dev`, which enables a fixed OTP. (Rider's UAM does not have a fixed OTP, but Onboarding and Workflow default to `dev`.)
4. No unique constraints or idempotency keys on train booking client transaction ids or payment ids.
5. Refunds with no lock, no idempotency, no auto-refund on failure.
6. User IRCTC ids linked without proving ownership; hard-coded staging IRCTC URLs; consent hard-coded to true for Aadhaar OTP.
7. Request-body logging at DEBUG (OTPs, tokens, KYC).
8. 4-digit OTP with no attempt limit.

---

## 7. Top blockers for full replacement (in order)

1. **Fix the money correctness defects first:** PAY-01 (authorisation), PAY-02 (wallet balance), PAY-03 (double refund), PAY-04 and PAY-05 (amount checks and webhook order). These are small changes with large loss potential.
2. **CAB-01:** scheduled rides never dispatch. CAB-03, CAB-05, CAB-14: dispatch retry, stale drivers, locks.
3. **PLT-01, PLT-02, PLT-03, PLT-10, PLT-11:** OTP brute force, no sign-up, MFA bypass, spoofable onboarding, default secrets.
4. **Build the train service (TRN-01 to TRN-08)** with the Aditya defects removed (section 6), then its admin and app screens.
5. **MON-01:** move money to exact types before more data accrues.
6. **PAY-07 to PAY-11:** QR, cash-owed ledger, payout state machine, settlement reconciliation.
7. **PLT-14 config store, PLT-08 and PLT-09 encryption and consent.**
8. **TAX-01 GST invoices** (needs a tax decision).
9. **ENG-01 CI/CD, ENG-06 tests** for the money and dispatch paths, before launch.
10. **Admin and app parity (ADM-*, APP-*), then website.**

---

## 8. Phased roadmap

**Now (before any migration of live traffic)**
- PAY-01 to PAY-05, PAY-16; CAB-01, CAB-09, CAB-14; PLT-01 to PLT-04, PLT-10 to PLT-12; NTF-03.
- ENG-01 (CI) and tests for the items above.
- Decide MON-01 and start the migration while data volume is small.

**Next**
- Train service and its payment path (TRN-01 to TRN-08), admin train screens, customer-app train module.
- Refund ledger, payout state machine, cash-owed ledger, QR (PAY-07 to PAY-10).
- Dispatch retry, heartbeat, competing-driver notice, SOS alerting, promo usage (CAB-03 to CAB-06, SAF-01, PRM-01).
- Config and content capability; notification preferences; PII encryption; consent and erasure.
- Maker-checker through Workflow for money and config actions.

**Later**
- Settlement reconciliation and GST invoicing (needs tax and regulatory input).
- Franchise, CMS and public website, corporate billing, masked calls.
- Localisation, deep links, device integrity for the apps.
- Observability uniformity, Kubernetes manifests and Terraform for all services.

---

## 9. Open questions

1. Which cab and train features does Aditya's live user base actually use? Anything unused can be dropped from the port.
2. Are franchises, the website CMS and the public tracking page in use today?
3. Is the driver wallet a stored-value balance? If so, regulatory review is needed before building PAY-08 and PAY-10.
4. Who is the supplier of record for GST on agent fees, commission and payment-fee pass-through?
5. Does the IRCTC agreement set rules for refundability of fees, per-user limits and TDR deadlines? Several train gaps cannot be finalised without it.
6. Does BookingsAPI's `AuthController` handle sign-up that UAM does not? (Section 5.)
7. Are the cab services deployed with Kubernetes manifests somewhere not in this repo? I did not find them.
8. Do both mobile apps already point at RideService, PaymentService and NMS rather than BookingsAPI?

**Not examined:** `Rider_AdminAPI` internals beyond controllers, `Rider_SearchAPI` beyond its rate limiter, the contents of `PS/splitfare`, the Flutter apps' screens in depth, `Rider_ServiceRegistry`, and whether the gateway's privilege filter blocks the unguarded payment endpoints. Treat each as an open verification item.
