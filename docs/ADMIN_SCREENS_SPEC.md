# BUILD SPEC: Rider_AdminWeb missing admin screens (reference: Aditya Admin)

Conventions used throughout:
- Paths are relative to `D:\Personal\Important\Rich Dhaka\Rider App\UAT\bestride-rider-app` (`RIDER`) unless stated.
- AW = `RIDER/Rider_AdminWeb/src/app`. RW = `RIDER/Rider_Web/src/app`. ADI = `D:\Personal\Important\Aditya\aditya-railcab\Admin\src`.
- This is a read-only analysis. Nothing was compiled or run.
- **UNVERIFIED** marks anything I inferred rather than read.
- Effort: S is at most 2 days, M is 3 to 6 days, L is more than a week. Each estimate covers the Angular work plus the 7-language i18n.
- The sections in order are 0 platform facts, 1 summary table, 2 specs, 3 backend gaps, 4 build order and risks.

---

## 0. Platform facts that shape every screen (verified by reading code)

### 0.1 AdminWeb structure
- AW is an Angular 21 NgModule app, not standalone components. Each feature is a lazy module: `<f>-module.ts`, `<f>-routing-module.ts`, `<f>.ts`, `<f>.html`, `<f>.scss`, `<f>.constants.ts`.
- Reference modules: `AW/finance/*`, `AW/support/*`.
- `SharedModule` (`AW/shared/shared-module.ts`) exports Material, TranslateModule, ReactiveForms, `PageHeader`, `AppDialog` and `ToastHost`.
- UI stack is Angular Material, Bootstrap 5 and bootstrap-icons (`bi-*`).
- **There is no chart library and no map library in `package.json`.**
  - Existing charts are CSS bars (`AW/dashboard/dashboard.html` `.bar-chart`).
  - The live map needs a new dependency (UNVERIFIED which one).

### 0.2 Routes must be registered in two places
A new top-level route has to be added to both:
1. `AW/app-routing-module.ts` (standalone dev server).
2. `AW/remote-entry/admin-remote-entry-module.ts` (the federated remote loaded by Rider_Web under `/admin/**`).

### 0.3 The sidebar does not live in AdminWeb
- `AW/layout/sidebar/*` is entirely commented out.
- The real menu is `RW/layout/sidebar/sidebar.ts`.
  - Admin items sit in a flat section `nav.sections.admin` and use paths like `/admin/finance`.
  - Labels are keys `nav.items.*` in **Rider_Web's** `src/assets/i18n/*.json` (7 files).
- Every new menu entry therefore needs three things:
  - A `NavItem` in `RW/layout/sidebar/sidebar.ts`.
  - A `nav.items.*` key in Rider_Web's 7 JSON files.
  - Optionally a new `NavSection` such as `nav.sections.adminTrain` and `nav.sections.adminSystem`.
- Rider_Web already has `environment.workflowApiUrl`, an onboarding-reviews screen, an onboarded-users (customers) screen and a workflow task inbox.
- Rider_Web has no change-request UI.

### 0.4 Permissions are client-side role maps
- `AW/shared/services/auth-service.ts` holds `PERMISSION_MAP` (permission to roles).
- `AW/auth/permission-guard.ts` reads `route.data.permission`.
- The same permission keys are repeated in:
  - `AW/admin-users/admin-users.constants.ts`
  - `AW/profile/profile.constants.ts`
  - Rider_Web's own AuthService
  - The i18n keys `adminUsers.permissions.*` and `adminProfile.permissions.*`
- The real enforcement is the gateway privilege (`RIDER/Rider_ApiGateway/src/main/resources/privilege.json`). Names are listed per endpoint below.
- **New permission keys proposed** (add to all places above):

| Key | Roles |
|---|---|
| `view_train_ops` | SUPER_ADMIN, MANAGER, ACCOUNTANT, SUPPORT, AUDITOR |
| `manage_train_refunds` | SUPER_ADMIN, MANAGER, ACCOUNTANT |
| `manage_train_config` | SUPER_ADMIN, MANAGER |
| `review_changes` | SUPER_ADMIN, MANAGER, ACCOUNTANT, AUDITOR |
| `manage_content` | SUPER_ADMIN, MANAGER |

- Settings reuses the existing `system_config`.
- The Workflow service decides "pending for me" by the review task's candidate role `CONFIG_CHECKER`. How a UAM role maps to the AdminWeb role is UNVERIFIED.

### 0.5 Three different API envelopes; AW's `ApiService` handles none of them
`AW/shared/services/api-service.ts` unwraps `{status, data, message}` against `environment.apiUrl` (AdminAPI).

| Service | Envelope | Page style |
|---|---|---|
| Rider_TrainService, Rider_ConfigService | `{success, message, responseObject, errorCode, timestamp}` | Train lists are one-based `page`/`pageSize`. Config uses one-based params and returns Spring `PageResult` with zero-based `number`. |
| Rider_WorkflowService | `{status, object, errorMsg}` | `ChangeRequestPage {items,page,size,total}`; total also in the `X-Total-Count` header |
| AdminAPI, Pricing | `{status, data}` / `{status, object}` | — |

- Write requests to Train and Config wrap the DTO as `{ "requestObject": {...} }` (`CommonRequestObject`).
- Workflow takes plain JSON bodies.
- A new envelope-aware client is needed, modelled on `AW/shared/services/geo-zone.service.ts` (own unwrap, reshapes errors to `{error:{message,detail}}`).

### 0.6 Gateway URLs (verified in `RouteConfig.java` and `RequestVersioning` prefixes)
Pattern is `{gatewayUrl}/v1/rider/<svc>` + `/<svc>/...`. Example: the pricing base in `AW/environments/environment.ts` already works this way.

Add to both `environment.ts` and `environment.development.ts`:
```ts
trainApiUrl:    'https://rider.thebridaldesire.com/api/v1/rider/train',    // + '/train/admin/...'
workflowApiUrl: 'https://rider.thebridaldesire.com/api/v1/rider/workflow', // + '/workflow/change-requests'
configApiUrl:   'https://rider.thebridaldesire.com/api/v1/rider/config',   // + '/config/...'  (UNVERIFIED: route does not exist yet, see gap G20)
```

### 0.7 Auth risk
- Train, Workflow and Config all require a UAM-signed JWT (their secrets must equal Rider_UAM's).
- The AdminWeb standalone login hits AdminAPI `/auth/login`, which signs with AdminAPI's own `JWT_SECRET`. Whether this works for the new services is UNVERIFIED.
- Under federation inside Rider_Web the token is the UAM token, so it is fine there.
- `AW/shared/interceptors/auth-interceptor.ts` only clears the session on a 401 from `environment.apiUrl`. A 401 from the new bases will not log out.

### 0.8 Mandatory project rules (CLAUDE.md)
- All 7 languages (en, hi, ta, te, kn, ml, ar) with identical key sets and params. Use `admin*` namespaces. Enum codes stay untranslated and go through key maps.
- Constants live in sibling `*.constants.ts` files.
- No `any`.
- Unsubscribe with `takeUntil`/`Subscription[]` in `ngOnDestroy`, or the async pipe.
- Logic belongs in services.
- Existing AW code uses `any` and `ApiService`. Do not copy that.

---

## 1. Summary table

Backend readiness: **ready** means the endpoint exists and its DTO was read. **partial** means it exists but with limits. **gap** means no usable endpoint.

### 1a. Train

| # | Aditya screen | Rider_AdminWeb today | Status | Backend | Effort |
|---|---|---|---|---|---|
| T1 | Dashboard | none (`/dashboard` is cab only) | missing | ready (`/train/admin/dashboard/*`) | M |
| T2 | Bookings (drawer, export) | `train-bookings` (list + status tabs only, reads old BookingsAPI `/irctc/booking/admin/bookings`) | partial | ready for list/detail/CSV; **gap** for cancel and fee | L |
| T2b | Booking cancel / fee | none | missing | **gap** (owner-scoped) | M after backend |
| T3 | Refunds | none (finance has payment refunds only) | missing | ready | M |
| T4 | Stuck payments | none | missing | ready | S |
| T5 | TDR tracking | none | missing | partial (list only, no TDR fields) | S |
| T6 | PNR lookup | none (Aditya's is a stub) | missing | partial (endpoint + gateway privilege gap) | S |
| T7 | Reconciliation | none | missing | ready (superset of Aditya) | M |
| T8 | Vikalp | none (Aditya's is a stub) | missing | **gap** | S after backend |
| T9 | Alerts | none | missing | **gap** | S after backend |
| T10 | Notifications inbox | `notifications/in-app` + Rider_Web bell | exists | ready (NMS) | — |
| T11 | Users (list, detail, status, export) | `admin-users` is staff only; customers are in Rider_Web `onboarded-users` | partial | **gap** for customers; ready for saved passengers / IRCTC accounts | M |
| T12 | Reports + async jobs | `analytics` | partial | sync TDR/performance/class-distribution ready; async jobs **gap** | M |
| T13 | Class commissions | none | missing | ready | S |
| T14 | Configs | `settings` (AdminAPI `/admin/config` stub) | partial | ConfigService (see N2) | see N2 |
| T15 | Banners | none | missing | ConfigService (UNVERIFIED stability) | S |
| T16 | Support | `support` (tickets, SLA, assign, escalate, resolve, messages, refunds) | exists | ready | — |

### 1b. Cab

| # | Aditya screen | Rider_Admin Web today | Status | Backend | Effort |
|---|---|---|---|---|---|
| C1 | Overview | `dashboard` (`/admin/dashboard/summary`) | exists / partial (field parity UNVERIFIED) | ready | S |
| C2 | Rides (detail, cancel, export) | `rides` (list, detail dialog, cancel, force-complete, reassign) | partial | list/detail/cancel ready; CSV export and cancellation-fee override **gap** | M |
| C3 | Live map | none | missing | **gap** | L |
| C4 | Drivers and detail | `drivers` (approve, reject, suspend, reactivate, BGV, docs dialog) | partial | list/detail ready; stats/reviews/online tabs UNVERIFIED | S |
| C5 | KYC approve/reject/re-upload | in `drivers`; Rider_Web `onboarding-reviews` | partial | Rider_OnboardingService review endpoints ready (UNVERIFIED reach) | S |
| C6 | Payouts | `finance` payouts tab | partial | **gap** for pending-per-driver, generate, mark-paid | M |
| C7 | Fares | `fare-engine` | exists | ready | — |
| C8 | Ratings | none (stats in analytics) | missing | **gap** | M |
| C9 | Driver complaints | none | missing | **gap** | M |
| C10 | SOS alerts | none | missing | partial | M |
| C11 | Coupons | none | missing | **gap** | M |
| C12 | FAQs | none | missing | ConfigService | S |
| C13 | Cab reports | `analytics` | exists / partial | ready | — |
| C14 | Cab configs | `settings` | partial | ConfigService | see N2 |
| C15 | Cab banners | none | missing | ConfigService | S |

### 1c. New screens (no Aditya equivalent)

| # | Screen | Status | Backend | Effort |
|---|---|---|---|---|
| N1 | Change Requests (maker-checker) | missing | ready (`Rider_WorkflowService`) | M |
| N2 | Settings: list, detail, edit, history, rollback | missing | ConfigService built, not yet gateway-routed | L |
| N2b | City management | missing | ConfigService built | S |
| N2c | Banners, FAQs, App versions | missing | ConfigService built | M |

---

## 2. Detailed specs

## 2.0 Shared foundation (do first; used by every spec below)

### Files to create
```
shared/models/api-envelopes.models.ts          // TrainEnvelope<T>, WorkflowEnvelope<T>, WrappedRequest<T>
shared/services/envelope-http.service.ts       // generic unwrap + error reshape; getBlob(url, params) with auth header
shared/components/status-badge/                // tone map: success|warning|danger|neutral|info
shared/components/data-pager/                  // one-based pager (page, pageSize, total)
shared/components/side-drawer/                 // right drawer used by booking/content forms (Material sidenav or CDK overlay)
shared/utils/download.util.ts                  // saveBlob(blob, filename)
```
- `environment.ts` / `environment.development.ts`: add `trainApiUrl`, `workflowApiUrl`, `configApiUrl` (§0.6).

```ts
export interface TrainEnvelope<T> { success: boolean; message?: string; responseObject?: T; errorCode?: string; timestamp?: string; }
export interface WorkflowEnvelope<T> { status: boolean; object?: T; errorMsg?: string; }
export interface WrappedRequest<T> { requestObject: T; }
export interface UnwrappedError { message: string; errorCode?: string; fieldErrors?: { field: string; message: string }[]; }
```
- On `success === false`, throw `UnwrappedError`. A `VALIDATION_ERROR` carries `responseObject` as a field-error list. The exact record is `FieldValidationError` in the Train and Config services (UNVERIFIED shape).
- Reuse `NotificationService` / `ToastService` for toasts and `AppDialogService.confirm/prompt` for confirmations.

### New adminShared keys (add to all 7 files; the existing `adminShared` has only `buttons.cancel/ok`, `dialog.working`, `validation.*`, `pageHeader.*`, `toast.dismiss`)
```json
"adminShared": {
  "buttons": { "save":"Save","close":"Close","confirm":"Confirm","retry":"Retry","refresh":"Refresh","export":"Export","reset":"Reset","apply":"Apply","delete":"Delete","edit":"Edit","back":"Back","create":"Create","view":"View","submit":"Submit","copy":"Copy" },
  "states": { "loading":"Loading…","empty":"Nothing to show","error":"Something went wrong","errorBody":"Check your connection and retry." },
  "table": { "showing":"Showing {{start}}–{{end}} of {{total}}","page":"Page {{page}} of {{pages}}","perPage":"Per page","actions":"Actions" },
  "fields": { "reason":"Reason","comment":"Comment","search":"Search","from":"From","to":"To","status":"Status","all":"All","yes":"Yes","no":"No","none":"—" },
  "validation": { "maxLength":"{{field}} must be {{max}} characters or fewer","minLength":"{{field}} must be at least {{min}} characters","pattern":"{{field}} has an invalid format","dateOrder":"“To” must be on or after “From”" },
  "toast": { "copied":"{{label}} copied","copyFailed":"Could not copy {{label}}","saved":"Saved" }
}
```

---

## 2.1 T1 Train Dashboard

**Purpose:** a real-time view of today's train bookings, revenue and operational health.

**Route and menu**
- Route: `/train-admin/dashboard` (lazy `TrainAdminModule`, see §2.0). Sidebar: section Train operations, label "Train dashboard".
- Permission: `view_train_ops`. Gateway privileges: `TRAIN_ADMIN_DASHBOARD_SUMMARY_READ`, `TRAIN_ADMIN_DASHBOARD_CHART_READ`.

**Aditya reference:** `ADI/features/dashboard/pages/Dashboard.tsx`, `hooks/useDashboard.ts`.

**Layout**
- 8 metric cards:

| Card | Value | Hint |
|---|---|---|
| Bookings today | count | delta vs yesterday |
| Revenue today | INR | delta vs yesterday |
| Active users | count | "last 24h" |
| Success rate | % | delta vs yesterday |
| Pending bookings | count | "needs attention" |
| Failed bookings | count | "payment captured" |
| Refunds today | count | — |
| Pending TDRs | count | "awaiting review" |

- Tones: success, info, success, warning, destructive, info, warning.
- Delta shows an up/down arrow, green when positive, red when negative.
- Area chart "Bookings trend" with a period toggle `7d | 30d | 90d`.
- Donut "Status distribution" with legend.
- Bar chart "Daily revenue (last 7 days)".
- Table "Recent activity" with columns PNR, user, train, route, amount, payment status, booking status. Row click opens the booking drawer (T2).
- Charts have no library, so use CSS or SVG bars and a conic-gradient donut.
- States: skeleton cards, empty chart text, an error card with a Retry button.

**Backend (ready)**
- `GET {trainApiUrl}/train/admin/dashboard/summary` returns `TrainDashboardSummaryResponse`.
- `GET .../dashboard/chart?period=7d|30d|90d` returns `TrainDashboardChartResponse` (default 7d).

```ts
export interface TrainDashboardSummary {
  metrics: { bookingsToday: number; bookingsTodayDelta: number; revenueToday: number; revenueTodayDelta: number;
    activeUsers: number; activeUsersDelta: number; successRate: number; successRateDelta: number;
    pendingBookings: number; failedBookings: number; refundsToday: number; pendingTdrs: number };
  statusDistribution: { name: string; value: number }[];
  recentActivity: TrainDashboardRecent[];   // same fields as TrainBookingItem minus refund/razorpay fields; passenger idNumber blanked
}
export interface TrainDashboardChart { bookingTrend: { day: string; bookings: number; revenue: number }[]; }
export type DashboardPeriod = '7d' | '30d' | '90d';
```
- `statusDistribution.name` values are the display statuses (Confirmed, Pending, Failed, Cancelled). Whether any other names appear is UNVERIFIED.
- Chart `day` is a weekday name for 7d and a day/month label otherwise.

**Notes:** the "Revenue last 7 days" bar chart reuses `bookingTrend` from the 7d call.

**Service:** `TrainDashboardService.summary(): Observable<TrainDashboardSummary>`, `.chart(period): Observable<TrainDashboardChart>`.

**Component list:** `TrainDashboard` (page), `MetricCard`, `TrendChart`, `StatusDonut`, `RevenueBars`, `RecentActivityTable`.

**Constants file:** `train-dashboard.constants.ts` holds `DASHBOARD_PERIODS`, `STATUS_COLORS`, and the metric definitions as `{key, labelKey, hintKey, format, tone}`.

**Caveat:** user names and phones come from `UserDirectory`. Only `NoopUserDirectory` exists in Rider_TrainService (`admin/AdminConfiguration.java`), so they are blank until a UAM-backed bean ships (gap G4).

---

## 2.2 T2 Train Bookings (replaces the old `train-bookings` module)

**Purpose:** search every train booking, inspect all details and take refund or reconcile actions.

**Route and menu**
- Route: `/train-admin/bookings`. The existing `/train-bookings` reads the old BookingsAPI, which is being deleted. Redirect it to the new route after cutover.
- Permissions: `view_train_ops` to view, `manage_train_refunds` for actions.
- Gateway privileges: `TRAIN_ADMIN_BOOKING_LIST_READ`, `TRAIN_ADMIN_BOOKING_EXPORT_READ`, `TRAIN_ADMIN_BOOKING_DETAIL_READ`.

**Aditya reference:** `ADI/features/bookings/pages/Bookings.tsx`, `components/BookingsFilters.tsx`, `BookingsTable.tsx`, `BookingDrawer.tsx`, `slice.ts`, `service.ts`.

**Layout**
- Header with an Export dropdown. Aditya offers CSV and XLSX. Rider is CSV only (§2.2 gap).
- Filter bar:
  - Status tabs with counts: All, Confirmed, Pending, Failed, Cancelled (`statusCounts` from the response).
  - Search input, placeholder "PNR, booking ID, user, train number". Debounce 300 ms. Resets page to 1.
  - Date-range popover (From/To). Validation: To is not before From. The dates filter the **journey date**.
  - Aditya also has class and payment-status selects. Rider does not support those params (gap G5).
- Table (page size 10 default, max 100). The Status column shows only on the All tab.

| Column | Content |
|---|---|
| Booking | PNR (bold) + id (mono, small) |
| User | name + phone |
| Train | number + name truncated to 140px |
| Route | `from → to` + `distance km` |
| Journey | `dd MMM yyyy` |
| Class | pill |
| Amount | right-aligned INR, tabular numerals |
| Payment | status badge |
| Status | status badge (All tab only) |

- Empty state: "No bookings match your filters." Loading: skeleton rows. Row click opens the drawer.
- Pager: "Showing x–y of total" with prev/next.

**Drawer (max width about 48rem; a skeleton while loading); sections in order**
1. Header: title "Booking details", id (mono), close.
2. Hero: PNR (3xl, click to copy), booking status and payment status badges, stats (Amount paid, Booked on, Quota).
3. Customer: initials avatar, name, phone, user id, IRCTC user.
4. Journey: train number + name, from/to codes and station names with a dashed connector and distance, journey date, class, boarding point.
5. Passengers (n): name, `age yrs · Male/Female · berth · idType`, seat, status badge (CNF shown as Confirmed).
6. Payment: method, transaction id, IRCTC txn id, Razorpay order/payment/refund ids (copyable). Below that the fare breakdown: rows from `priceBreakdown` except labels matching `/net payable|amount paid|total/i`, with indented rows when `subItem` is true. Footer "Total paid".
7. Refund: refund eligible (Yes/No), refund amount, refunded on. Also show Rider-only fields: `refundStatus`, `refundedAmount`, `refundFlaggedAt`. A failure reason box (red) when `failureReason` is set.
8. Footer actions (permission `manage_train_refunds`).

| Action | Condition | Calls | Result |
|---|---|---|---|
| Refund cancelled ticket | bookingStatus Cancelled and refundStatus not REFUNDED | `POST /refunds/{id}/cancellation-refund` | confirm dialog (amount, PNR, user, "cannot be undone"); toast from `message`; reload |
| Refund payment (no ticket) | bookingStatus Failed or Pending with paymentStatus Paid and refundStatus not REFUNDED | `POST /refunds/{id}` | same |
| Sync refund | refundStatus PENDING or PROCESSING | `POST /refunds/{id}/sync` | refresh |
| Reconcile now | bookingStatus Pending | `POST /reconciliation/{id}/retry` | toast outcome (`result` + `notes`) |
| Cancel booking | — | **gap G1** (hide or disable with tooltip) | — |

Aditya's drawer sends a hard-coded reason "Admin cancellation" with no dialog. Do not copy that.

**Backend (ready for list/detail/export)**
- `GET {trainApiUrl}/train/admin/bookings?page&pageSize&status&query&fromDate&toDate` returns the DTO below.
- `GET .../bookings/{id}` returns `TrainBookingItem`.
- `GET .../bookings/export?status&query&fromDate&toDate` returns a CSV blob.
  - It is capped at 50,000 rows, filename `bookings-YYYY-MM-DD.csv`.
  - It is returned in memory, with formula cells neutralised.
  - Download with `HttpClient` `responseType:'blob'` and the auth header via the interceptor (not `ApiService.getBlob`, which uses the AdminAPI base).
- Validated server-side: `status` is one of All, Confirmed, Pending, Failed, Cancelled. Anything else is treated as All. "Pending" means "not a known status". Dates are `yyyy-MM-dd`, otherwise a 400 TrainException.

```ts
export type BookingTab = 'All' | 'Confirmed' | 'Pending' | 'Failed' | 'Cancelled';
export interface TrainBookingListParams { page?: number; pageSize?: number; status?: BookingTab; query?: string; fromDate?: string; toDate?: string; }
export interface TrainFare { ticketFare: number; irctcConvenienceFee: number; irctcTotal: number; paymentFee: number; paymentFeeGst: number; paymentFeePct: number; platformCommission: number; platformGst: number; }
export interface TrainPassenger { name: string; age: number; gender: string; berth: string; seat: string; status: string; idType: string; idNumber: string; }
export interface PriceLine { label: string; price: number | null; subItem: boolean | null; }
export interface TrainBooking {
  id: string; pnr: string; userName: string; userPhone: string; userId: string;
  trainNumber: string; trainName: string; journeyDate: string; from: string; fromName: string; to: string; toName: string; travelClass: string;
  passengers: TrainPassenger[]; amount: number; fare: TrainFare; priceBreakdown: PriceLine[];
  paymentStatus: string; paymentMethod: string; transactionId: string;
  razorpayOrderId: string | null; razorpayPaymentId: string | null; razorpayRefundId: string | null;
  refundEligible: boolean; refundAmount: number | null; refundedAt: string | null; failureReason: string | null;
  bookingStatus: string; bookingDate: string; irctcUser: string; irctcTxnId: string; boardingPoint: string; distance: number; quota: string;
  refundStatus: string | null; refundedAmount: number | null; refundFlaggedAt: string | null;
}
export interface TrainBookingList { items: TrainBooking[]; total: number; page: number; pageSize: number;
  statusCounts: { All: number; Confirmed: number; Pending: number; Failed: number; Cancelled: number }; }
```
- `paymentStatus` values: Paid, Failed, Refunded or Pending. `refundStatus` values: NONE, PENDING, PROCESSING, REFUNDED, FAILED.
- Note that `refundFlaggedAt` is mapped from reconciliation notes (UNVERIFIED semantics).

**Service:** `TrainBookingsAdminService`: `list(params)`, `byId(id)`, `exportCsv(params): Observable<Blob>`.

**Component list:** `TrainBookings` (page), `BookingsFilters`, `BookingsTable`, `BookingDrawer`, `FareBreakdown`, `ConfirmRefundDialog`.

**Constants:** `train-bookings.constants.ts` holds `BOOKING_TABS`, `BOOKING_PAGE_SIZES [10,20,50,100]`, `STATUS_LABEL_KEYS` (lower-cased code to key), `PAYMENT_STATUS_LABEL_KEYS`, `REFUND_STATUS_LABEL_KEYS`, `STATUS_TONES`.

**Validators:** search max length 100. Date range as above. Refund and cancel use confirm dialogs only.

---

## 2.3 T3 Refunds and T4 Stuck Payments

**Purpose:** track IRCTC-processed refunds, and recover captured payments that never got a ticket.

**Routes and menu**
- `/train-admin/refunds` and `/train-admin/refunds/stuck`.
- Permission: `view_train_ops`. Actions need `manage_train_refunds`.
- Gateway privileges:
  - `TRAIN_ADMIN_REFUND_LIST_READ`, `TRAIN_ADMIN_REFUND_STUCK_READ`
  - `TRAIN_ADMIN_REFUND_SYNC_ALL_CREATE`, `TRAIN_ADMIN_REFUND_BOOKING_SYNC_CREATE`
  - `TRAIN_ADMIN_REFUND_CREATE`, `TRAIN_ADMIN_REFUND_CANCELLATION_CREATE`

**Aditya reference:** `ADI/features/refunds/pages/Refunds.tsx`, `StuckPayments.tsx`, `hooks/useRefunds.ts`.

**Layout: Refunds**
- Header action: "Sync from IRCTC" (spinner while pending).
- Blue info banner: "IRCTC processes refunds directly... use Sync to re-check".
- Client-side search (PNR, booking ID, user, phone) over the fetched list.
- Rider adds a refund-status filter (all, NONE, PENDING, PROCESSING, REFUNDED, FAILED) and a "flagged only" toggle. These map to the endpoint's `refundStatus` and `flagged` params.
- Table columns: PNR/Booking, User, Booked on, Amount, Payment, Booking status, Refund eligible, Refund amount, Refunded on, plus Rider additions Refund status and Refunded amount.
- Row actions:
  - "Sync" (per-row spinner) calls `POST /refunds/{id}/sync`.
  - "Refund" opens a confirm dialog "Refund cancelled ticket" and calls `POST /refunds/{id}/cancellation-refund`.
  - "Refund" is disabled and reads "Refunded" when `refundStatus === 'REFUNDED'`.
- Empty states: "No refunds found." / "No refunds match your search."

**Layout: Stuck Payments**
- Same layout. Title "Stuck payments", subtitle "Captured payments awaiting IRCTC reconciliation".
- Columns: PNR/Booking, User, Booked on, Amount, Payment, Booking, Transaction, Actions.
- Actions: Sync, and "Refund payment" which opens the dialog "Refund Razorpay payment" and calls `POST /refunds/{id}`.

**Backend (ready)**
- `GET .../train/admin/refunds?refundStatus=&flagged=false` returns `TrainBooking[]`.
  - It is capped at 200 rows (`LIST_LIMIT`).
  - Without filters it returns refunded, cancelled and partially cancelled bookings.
- `GET .../refunds/stuck` returns `TrainBooking[]`.
- `POST .../refunds/sync` returns `{updated: number}`. Aditya used GET.
- `POST .../refunds/{id}/sync` returns `{booking: TrainBooking, message: string}`.
- `POST .../refunds/{id}` returns `RefundActionResult`.
- `POST .../refunds/{id}/cancellation-refund` returns `CancellationRefundActionResult`.

```ts
export interface RefundActionResult { bookingId: number; razorpayRefundId: string | null; refundAmount: number; status: 'REFUNDED' | 'PROCESSING' | 'ALREADY_REFUNDED'; message: string; }
export interface CancellationRefundResult extends RefundActionResult { totalRefunded: number; }
export interface BookingSyncResult { booking: TrainBooking; message: string; }
export interface RefundsSyncResult { updated: number; }
```
- Business rules: refunds are idempotent server-side, since `ALREADY_REFUNDED` is a normal answer. Show it as an info toast. After any action, reload the list. The 200-row cap means the UI should say "showing the latest 200".

**Services:** `TrainRefundsService`: `list(refundStatus?, flagged?)`, `stuck()`, `syncAll()`, `syncOne(id)`, `refundPayment(id)`, `refundCancellation(id)`.

**Components:** `TrainRefunds`, `TrainStuckPayments`, `RefundConfirmDialog` (shared; input `mode: 'payment' | 'cancellation'`).

**Constants:** `train-refunds.constants.ts` holds `REFUND_STATUS_FILTERS`, `REFUND_RESULT_LABEL_KEYS`.

---

## 2.4 T5 TDR Tracking

**Purpose:** show bookings with a TDR claim awaiting IRCTC.

**Route:** `/train-admin/tdr`. Permission `view_train_ops`. Privilege `TRAIN_ADMIN_TDR_READ`.

**Aditya reference:** `ADI/features/tdr/pages/Tdr.tsx`. **It fakes the TDR id, reason and status** (hard-coded arrays by row index). Do not port that.

**Layout:** warning banner "IRCTC decides TDR outcomes... we cannot approve or reject from this panel." Table columns PNR, User, Booked on, Amount, Booking status, Refund status. No TDR id, reason or IRCTC status. These need backend gap G3.

**Backend (partial):** `GET .../train/admin/tdr` returns `TrainBooking[]` (via `findTdrPending`, newest first, capped at 200).

**Service:** `TrainTdrService.pending()`. **Component:** `TrainTdr`.

---

## 2.5 T6 PNR Lookup

**Route:** `/train-admin/pnr`. Permission `view_train_ops`.

**Backend (partial):** `GET {trainApiUrl}/train/search/pnr/{pnr}`.
- The PNR must be 10 digits, otherwise a 400.
- It is rate limited per request/IP (429) and may answer 502, 503 or 504 on IRCTC errors.
- The response is the raw IRCTC JSON, enriched with station `*Name` fields (`JsonNode`), so the TypeScript type is UNVERIFIED.
- **This path is not in `privilege.json`** (gap G6).

**Layout:** single input (10 digits, pattern `^\d{10}$`), a "Check status" button, then a result card (train, route, chart prepared, passenger table with coach/berth/status). Show friendly messages for 400, 429 and 5xx.

**Service:** `TrainPnrService.lookup(pnr): Observable<Record<string, unknown>>`. Narrow it with a typed reader once a sample response is captured.

---

## 2.6 T7 Reconciliation

**Purpose:** monitor and control the job that settles paid train bookings with IRCTC.

**Route:** `/train-admin/reconciliation`.

**Permissions and privileges**
- View: `view_train_ops`.
- Start/stop and retry: `manage_train_config` (start/stop) and `manage_train_refunds` (retry).
- Privileges: `TRAIN_ADMIN_RECONCILIATION_STATUS_READ`, `_START_CREATE`, `_STOP_CREATE`, `_PENDING_READ`, `_QUEUE_READ`, `_UNVERIFIED_PAYMENTS_READ`, `_RETRY_CREATE`.

**Aditya reference:** `ADI/features/reconciliation/pages/Reconciliation.tsx`, which is only a pending list with a Retry button. Rider's backend is much richer, so build four tabs.

**Layout**
1. Status strip: running (badge), enabled, paused, check interval (ms to a "every N s" label), batch size. Buttons Pause and Resume. Warn that the pause flag is per instance and lost on restart.
2. Tab "Awaiting IRCTC" (Aditya parity): columns PNR (or "—"), Booking ID, Captured at, Amount, Action = Retry (spinner "Retrying…"). Empty state "Nothing pending — all bookings reconciled." Error row "Failed to load pending reconciliations".
3. Tab "Queue": select IRCTC status (default PENDING), page (zero-based), size (max 200, default 50). Columns Booking, Client txn, PNR, IRCTC status, Reconciliation status (PENDING, COMPLETED, MANUAL_REVIEW), Attempts, Last checked, Next check, Notes, Refund flagged at, Retry.
4. Tab "Unverified payments": a note "Check these in the Razorpay dashboard" and columns Booking, Client txn, Razorpay order id (copy), Amount, Created at.

**Backend (ready)**
- `GET .../reconciliation/status` returns `{running, enabled, paused, checkIntervalMs, batchSize}`.
- `POST .../reconciliation/start` and `POST .../reconciliation/stop` return `{message, running}`.
- `GET .../reconciliation/pending` returns `{bookingId, pnr, capturedAt, amount}[]`.
- `GET .../reconciliation/queue?status=PENDING&page=0&size=50` returns `ReconciliationQueueItem[]`. Whether it is a plain list or a page is UNVERIFIED.
- `GET .../reconciliation/unverified-payments` returns `{bookingId, clientTxnId, razorpayOrderId, amount, createdAt}[]`.
- `POST .../reconciliation/{bookingId}/retry` returns `ReconciliationOutcome`.

```ts
export interface ReconciliationStatus { running: boolean; enabled: boolean; paused: boolean; checkIntervalMs: number; batchSize: number; }
export interface ReconciliationToggle { message: string; running: boolean; }
export interface ReconciliationOutcome { bookingId: number; result: 'CONFIRMED'|'FAILED'|'STILL_PENDING'|'MANUAL_REVIEW'|'ALREADY_SETTLED'|'NOT_FOUND'|'CONFLICT'; status: string; reconciliationStatus: string; notes: string; }
export interface ReconciliationQueueItem { bookingId: number; clientTxnId: string; pnr: string | null; irctcStatus: string; reconciliationStatus: 'PENDING'|'COMPLETED'|'MANUAL_REVIEW'; attemptsCount: number; lastCheckedAt: string | null; nextCheckAt: string | null; notes: string | null; createdAt: string; refundFlaggedAt: string | null; }
export interface ReconciliationPendingItem { bookingId: number; pnr: string; capturedAt: string; amount: number; }
export interface UnverifiedPayment { bookingId: number; clientTxnId: string; razorpayOrderId: string; amount: number; createdAt: string; }
```

**Service:** `TrainReconciliationService`: `status()`, `start()`, `stop()`, `pending()`, `queue(status, page, size)`, `unverified()`, `retry(bookingId)`.

**Components:** `TrainReconciliation` (tabs), `ReconciliationStatusCard`.

**Constants:** `train-reconciliation.constants.ts` holds `QUEUE_STATUSES = ['PENDING','MANUAL_REVIEW','CONFIRMED','FAILED']` (UNVERIFIED full list), `OUTCOME_LABEL_KEYS`, `OUTCOME_TONES`.

---

## 2.7 T8 Vikalp, T9 Alerts (no usable backend; build later)

- Aditya's Vikalp is a stub page (`ADI/features/vikalp/pages/Vikalp.tsx`: "StubPage"). Rider has only owner-scoped endpoints (`GET /train/bookings/{id}/vikalp-trains`, `POST .../opt-vikalp`) and no admin list (gap G8).
- Aditya Alerts (`ADI/features/alerts/pages/Alerts.tsx`) renders `GET /alerts` as severity cards (critical, warning, info; fields `id, severity, title, description, createdAt`). Rider has no alerts endpoint (gap G9).
- Suggested interim: a client-composed alert feed from reconciliation (MANUAL_REVIEW count, unverified payments count, refund FAILED, flagged refunds, `pendingTdrs`). That is UNVERIFIED value; prefer a real endpoint.

---

## 2.8 T13 Class Commissions

**Purpose:** per travel-class commission charged on train tickets.

**Route:** `/train-admin/class-commissions`.

**Permissions and privileges**
- View: `view_train_ops`. Create, edit and delete: `manage_train_config`.
- Privileges: `TRAIN_ADMIN_COMMISSION_LIST_READ`, `_CREATE`, `_UPDATE`, `_DELETE`.

**Aditya reference:** `ADI/features/class-comissions/pages/classComissions.tsx`, `components/ClassCommissionFormModal.tsx`.

**Layout:** table columns Class, Type (flat or percentage), Value (₹ or %), Description, Actions (Edit, Delete). "Add commission" button. Delete uses a confirm dialog: "The commission for class X will be permanently removed. This action cannot be undone."

**Form fields and validators (Rider server rules win over Aditya's)**

| Field | Validators | Source |
|---|---|---|
| `class_code` | required, trimmed, upper-cased, max **10** (Aditya 20) | `CreateTrainClassCommissionRequest` `@Size(max=10)`; server upper-cases |
| `commission_type` | required, `flat` or `percentage` | `TYPE_PATTERN` |
| `commission_value` | required, number ≥ 0; cap **40** for AC classes (1A, EC, 2A, 3A, 3E, CC), **20** for non-AC (FC, SL, 2S); unknown classes uncapped; Aditya adds percentage ≤ 100 | `AdminCommissionConstants`, `capFor()` |
| `description` | optional, max **200** (Aditya 500) | |

- Edit mode: class code is read-only. Only changed fields are sent (the server patches present fields only).
- Server errors: 409 "Class code already exists" (create), 400 "commission_value cannot exceed N for X class". Show the server message.
- The value label switches between "Commission value (₹)" and "Commission value (%)" with the type.

**Backend (ready)**
- `GET .../train/admin/class-commissions` returns `TrainClassCommissionItem[]`.
- `POST .../class-commissions` takes `{requestObject: CreateTrainClassCommissionRequest}` and returns 201 with the item.
- `PATCH .../class-commissions/{id}` takes `{requestObject: UpdateTrainClassCommissionRequest}` and answers "Updated" with no body.
- `DELETE .../class-commissions/{id}` answers "Deleted".

```ts
export type CommissionType = 'flat' | 'percentage';
export interface ClassCommission { id: number; class_code: string; commission_type: CommissionType; commission_value: number; description: string | null; updated_at: string; }
export interface CreateClassCommission { class_code: string; commission_type: CommissionType; commission_value: number; description?: string; }
export type UpdateClassCommission = Partial<Omit<CreateClassCommission, 'class_code'>>;
```
(Property names are snake_case on the wire; keep them to avoid a mapping layer.)

**Service:** `TrainCommissionService`: `list()`, `create(body)`, `update(id, body)`, `remove(id)`.

**Components:** `TrainClassCommissions`, `ClassCommissionDialog` (Reactive form, Material dialog).

**Constants:** `train-commission.constants.ts` holds `COMMISSION_TYPES`, `AC_CLASSES`, `NON_AC_CLASSES`, `AC_CAP = 40`, `NON_AC_CAP = 20`, `CLASS_CODE_MAX = 10`, `DESCRIPTION_MAX = 200`, and a `capFor(code)` helper kept in a util file. Mirror the cap rule client-side so the user gets the error before the server round trip, but the server remains the authority.

---

## 2.9 T12 Train Reports

**Purpose:** TDR and performance reports, class distribution, with CSV download.

**Route:** `/train-admin/reports`. Permission `view_train_ops`. Privileges: `TRAIN_ADMIN_REPORT_TDR_READ`, `_PERFORMANCE_READ`, `_CLASS_DISTRIBUTION_READ`.

**Aditya reference:** `ADI/features/reports/pages/Reports.tsx` (586 lines), `hooks/useReports.ts`, `types.ts`.

**Layout**
- Filter row: From, To, grouping (daily or monthly, UNVERIFIED value names), "Generate".
- Default range is the last 30 days (server default `DEFAULT_RANGE_DAYS`).
- Blocks:
  - Class distribution bar chart (bookings and revenue per class).
  - Performance: 4 KPI tiles plus a line chart of `auto_confirm_sla` and `refund_sla`.
  - TDR: 4 KPI tiles, a cancelled-vs-refunded series, and a by-class table.
- Buttons "Download CSV" for TDR and performance.
- Aditya also has a "Recent reports" table with an async job pipeline (see gap G10). Defer it.

**Backend (ready for sync)**
- `GET .../train/admin/reports/tdr?from_date&to_date&grouping&format=csv` returns JSON, or a CSV with `format=csv`.
- `GET .../reports/performance?...` is the same.
- `GET .../reports/train-class-distribution?from_date&to_date&grouping` is JSON only.
- Dates are `yyyy-MM-dd`.

```ts
export interface ReportPeriod { from: string; to: string; }
export interface TdrReport { period: ReportPeriod; summary: { total_cancelled: number; refund_processed: number; pending_refund: number; total_refund_value: number };
  timeSeries: { period: string; cancelled: number; refunded: number }[]; byClass: { travel_class: string; cancelled_count: number; refund_value: number }[]; }
export interface PerformanceReport { period: ReportPeriod; summary: { total_bookings: number; auto_confirm_rate: number; cancellation_rate: number; refund_completion_rate: number };
  timeSeries: { period: string; auto_confirm_sla: number; refund_sla: number }[]; }
export interface ClassDistribution { period: ReportPeriod; rows: { class_code: string; name: string; bookings: number; revenue: number }[]; }
```
- Note that Aditya's performance summary includes cab driver fields (`total_drivers` and others). Rider's does not.

**Service:** `TrainReportsService`: `tdr(q)`, `performance(q)`, `classDistribution(q)`, `downloadCsv(kind, q): Observable<Blob>`.

---

## 2.10 T11 Users (train side)

- **Aditya:** `ADI/features/users/*` lists platform users (name, phone, wallet, trains/cabs booked, spend, IRCTC linked, status), with a detail page, block/unblock (reason required on block) and export. That is a customer admin.
- **Rider backend today:**
  - `GET /train/admin/travel-users?page&pageSize&gender&query` returns saved passengers (`TravelUserAdminItem`).
  - `GET /train/admin/irctc-accounts?page&pageSize&status&query` returns linked IRCTC accounts (`IrctcAccountAdminItem`, status counts All/Active/Deleted).
  - These are read-only.
  - Privileges: `TRAIN_ADMIN_TRAVEL_USER_LIST_READ`, `TRAIN_ADMIN_IRCTC_ACCOUNT_LIST_READ`.
  - **The customer list/detail/suspend/export has no browser-reachable endpoint** (gap G11). `Rider_CustomerService` has `/internal/admin/customers`, service-token only.
- **Buildable now (S):** two read-only tables under `/train-admin/travel-users` and `/train-admin/irctc-accounts`.

```ts
export interface TravelUserAdmin { id: number; userId: string; ownerName: string | null; ownerPhone: string | null; fullName: string; age: number | null; gender: string | null; berthPreference: string | null; nationality: string | null; passengerFoodChoice: string | null; passengerBedrollChoice: boolean; childBerthFlag: boolean; createdAt: string; updatedAt: string; }
export interface TravelUserPage { items: TravelUserAdmin[]; total: number; page: number; pageSize: number; }
export interface IrctcAccountAdmin { id: number; userId: string; userName: string | null; userPhone: string | null; irctcUserLogin: string; isPrimary: boolean; status: string; createdAt: string; updatedAt: string; }
export interface IrctcAccountPage { items: IrctcAccountAdmin[]; total: number; page: number; pageSize: number; statusCounts: { All: number; Active: number; Deleted: number }; }
```
- Never show passwords. The DTO has none.
- Owner name/phone are blank until G4 is fixed.

---

## 2.11 Train module wiring, constants and the full English key list

**Module:** `TrainAdminModule` at `AW/train-admin/`.

```ts
// train-admin-routing-module.ts
const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: 'dashboard',          component: TrainDashboard },
  { path: 'bookings',           component: TrainBookings },
  { path: 'refunds',            component: TrainRefunds },
  { path: 'refunds/stuck',      component: TrainStuckPayments },
  { path: 'tdr',                component: TrainTdr },
  { path: 'pnr',                component: TrainPnr },
  { path: 'reconciliation',     component: TrainReconciliation },
  { path: 'class-commissions',  component: TrainClassCommissions, data: { permission: 'manage_train_config' } },
  { path: 'reports',            component: TrainReports },
  { path: 'travel-users',       component: TrainTravelUsers },
  { path: 'irctc-accounts',     component: TrainIrctcAccounts },
];
```
Parent route registration (both modules):
```ts
{ path: 'train-admin', canActivate: [permissionGuard], data: { permission: 'view_train_ops' },
  loadChildren: () => import('./train-admin/train-admin-module').then(m => m.TrainAdminModule) },
```

**Sidebar entries (add to `RW/layout/sidebar/sidebar.ts`; section `nav.sections.adminTrain`):**

| Path | Icon | Label key | Permission |
|---|---|---|---|
| `/admin/train-admin/dashboard` | `bi-speedometer2` | `nav.items.trainDashboard` | `view_train_ops` |
| `/admin/train-admin/bookings` | `bi-ticket-perforated` | `nav.items.trainBookings` | `view_train_ops` |
| `/admin/train-admin/refunds` | `bi-receipt` | `nav.items.trainRefunds` | `view_train_ops` |
| `/admin/train-admin/refunds/stuck` | `bi-hourglass-split` | `nav.items.trainStuckPayments` | `view_train_ops` |
| `/admin/train-admin/tdr` | `bi-file-earmark-text` | `nav.items.trainTdr` | `view_train_ops` |
| `/admin/train-admin/pnr` | `bi-search` | `nav.items.trainPnr` | `view_train_ops` |
| `/admin/train-admin/reconciliation` | `bi-arrow-repeat` | `nav.items.trainReconciliation` | `view_train_ops` |
| `/admin/train-admin/class-commissions` | `bi-percent` | `nav.items.trainCommissions` | `manage_train_config` |
| `/admin/train-admin/reports` | `bi-bar-chart-line` | `nav.items.trainReports` | `view_train_ops` |
| `/admin/train-admin/travel-users` | `bi-people` | `nav.items.trainTravelUsers` | `view_train_ops` |
| `/admin/train-admin/irctc-accounts` | `bi-person-badge` | `nav.items.trainIrctcAccounts` | `view_train_ops` |

(The old commented-out entry `/admin/train-bookings` in `RW/layout/sidebar/sidebar.ts` is removed or redirected.)

**Constants files (all in `AW/train-admin/`):** `train-dashboard.constants.ts`, `train-bookings.constants.ts`, `train-refunds.constants.ts`, `train-reconciliation.constants.ts`, `train-commission.constants.ts`, `train-reports.constants.ts`, `train-admin.constants.ts` (shared tones and `PAGE_SIZE_OPTIONS`).

**Full English key list: `adminTrain` (add all 7 languages; keys below are the English source)**
```json
"adminTrain": {
  "common": { "booking":"Booking","user":"User","amount":"Amount","payment":"Payment","status":"Status","pnr":"PNR","train":"Train","route":"Route","journey":"Journey","class":"Class","bookedOn":"Booked on","transaction":"Transaction","searchBookings":"PNR, booking ID, user, train number…","noBookings":"No bookings match your filters.","loadError":"Could not load data","copyPnr":"Copy PNR","km":"{{count}} km","latest200":"Showing the latest 200 records" },
  "dashboard": { "title":"Train dashboard","subtitle":"Real-time overview of bookings, revenue and operational health",
    "metrics": { "bookingsToday":"Bookings today","revenueToday":"Revenue today","activeUsers":"Active users","successRate":"Success rate","pendingBookings":"Pending bookings","failedBookings":"Failed bookings","refundsToday":"Refunds processed","pendingTdrs":"Pending TDRs" },
    "hints": { "vsYesterday":"vs yesterday","last24h":"last 24h","needsAttention":"needs attention","paymentCaptured":"payment captured","today":"today","awaitingReview":"awaiting review" },
    "charts": { "trend":"Bookings trend","trendHint":"Last {{period}} performance","status":"Status distribution","statusHint":"Distribution across the platform this week","revenue":"Daily revenue","revenueHint":"Daily revenue (last 7 days)","bookingsCount":"{{count}} bookings","noData":"No data for this period" },
    "periods": { "7d":"7 days","30d":"30 days","90d":"90 days" }, "recent":"Recent activity" },
  "bookings": { "title":"Bookings","subtitle":"{{count}} bookings","tabs": { "all":"All","confirmed":"Confirmed","pending":"Pending","failed":"Failed","cancelled":"Cancelled" },
    "exportCsv":"Export CSV","dateRange":"Journey date","dateFrom":"From date","dateTo":"To date","clearRange":"Clear",
    "drawer": { "title":"Booking details","customer":"Customer","journey":"Journey","passengers":"Passengers ({{count}})","payment":"Payment","refund":"Refund","amountPaid":"Amount paid","quota":"Quota","userId":"User ID","irctcUser":"IRCTC user","boarding":"Boarding","journeyDate":"Journey date","method":"Method","transactionId":"Transaction ID","irctcTxnId":"IRCTC txn ID","razorpayOrder":"Razorpay order ID","razorpayPayment":"Razorpay payment ID","razorpayRefund":"Razorpay refund ID","totalPaid":"Total paid","refundEligible":"Refund eligible","refundAmount":"Refund amount","refundedOn":"Refunded on","refundStatus":"Refund status","refundedAmount":"Refunded amount","flaggedAt":"Flagged for refund","failureReason":"Failure reason","years":"{{count}} yrs","male":"Male","female":"Female","berth":"{{value}} berth" },
    "actions": { "refundCancelled":"Refund cancelled ticket","refundPayment":"Refund payment","syncRefund":"Sync refund","reconcile":"Reconcile now","cancel":"Cancel booking","cancelUnavailable":"Cancelling on behalf of a user is not available yet" } },
  "refunds": { "title":"Refunds","subtitle":"Tracking IRCTC-processed refunds","syncAll":"Sync from IRCTC","syncing":"Syncing…","sync":"Sync","refund":"Refund","refunded":"Refunded","refunding":"Refunding…","searchPlaceholder":"Search PNR, booking ID, user…","filterRefundStatus":"Refund status","flaggedOnly":"Flagged only","empty":"No refunds found.","emptySearch":"No refunds match your search.",
    "bannerTitle":"IRCTC processes refunds directly","bannerBody":"This page shows the current refund status fetched from IRCTC. Use “Sync from IRCTC” to re-check all bookings, or the row Sync to refresh one booking.",
    "cols": { "eligible":"Refund eligible","refundAmount":"Refund amount","refundedOn":"Refunded on","refundStatus":"Refund status","refundedAmount":"Refunded amount" },
    "confirm": { "title":"Refund cancelled ticket","body":"Process the cancellation refund of {{amount}} for PNR {{pnr}} ({{user}}). This action cannot be undone.","confirm":"Confirm refund" },
    "toast": { "synced":"{{count}} refunds updated","refunded":"Refund submitted","alreadyRefunded":"Already refunded","processing":"Refund is processing" } },
  "stuck": { "title":"Stuck payments","subtitle":"Captured payments awaiting IRCTC reconciliation","searchPlaceholder":"Search PNR, booking ID, transaction, user…","empty":"No stuck payments found.","emptySearch":"No stuck payments match your search.","refundPayment":"Refund payment","confirmTitle":"Refund Razorpay payment","confirmBody":"Refund the captured payment of {{amount}} for PNR {{pnr}} ({{user}}). This action cannot be undone." },
  "tdr": { "title":"TDR tracking","subtitle":"Ticket Deposit Receipt claims filed with IRCTC","bannerTitle":"IRCTC decides TDR outcomes","bannerBody":"You can track claims here. Approval, rejection or refund is controlled by IRCTC; we cannot approve or reject claims from this panel.","empty":"No TDR claims pending." },
  "pnr": { "title":"PNR status","subtitle":"Quick PNR lookup","placeholder":"10-digit PNR","check":"Check status","invalid":"PNR must be 10 digits","rateLimited":"Too many lookups, try again shortly","irctcDown":"IRCTC is temporarily unavailable","chart":"Chart prepared","passengers":"Passengers","coach":"Coach","berth":"Berth" },
  "reconciliation": { "title":"Reconciliation","subtitle":"Recover bookings stuck in a pending state",
    "status": { "running":"Running","paused":"Paused","enabled":"Enabled","disabled":"Disabled","interval":"Every {{seconds}} s","batch":"Batch size {{count}}","pause":"Pause","resume":"Resume","instanceNote":"The pause flag is per instance and is lost on restart." },
    "tabs": { "pending":"Awaiting IRCTC","queue":"Queue","unverified":"Unverified payments" },
    "pending": { "count":"{{count}} pending","empty":"Nothing pending — all bookings reconciled.","error":"Failed to load pending reconciliations","capturedAt":"Captured at","retry":"Retry","retrying":"Retrying…" },
    "queue": { "irctcStatus":"IRCTC status","reconStatus":"Reconciliation status","attempts":"Attempts","lastChecked":"Last checked","nextCheck":"Next check","notes":"Notes","flaggedAt":"Refund flagged","clientTxn":"Client txn" },
    "unverified": { "note":"These orders were never verified by the client. Check them in the Razorpay dashboard.","orderId":"Razorpay order ID","createdAt":"Created at" },
    "outcome": { "CONFIRMED":"Confirmed","FAILED":"Failed","STILL_PENDING":"Still pending","MANUAL_REVIEW":"Manual review","ALREADY_SETTLED":"Already settled","NOT_FOUND":"Not found","CONFLICT":"Conflict" } },
  "commissions": { "title":"Class commissions","subtitle":"Commission charged per travel class","add":"Add commission","edit":"Edit commission","cols": { "class":"Class","type":"Type","value":"Value","description":"Description" },
    "types": { "flat":"Flat (₹)","percentage":"Percentage (%)" },
    "form": { "createTitle":"Set a commission for a travel class","editTitle":"Update the commission for this travel class","classCode":"Class code","classCodeHint":"1A, 2A, SL…","type":"Type","valueRupees":"Commission value (₹)","valuePercent":"Commission value (%)","description":"Description","descriptionHint":"Optional notes","create":"Create commission","save":"Save changes" },
    "validation": { "cap":"{{class}} class commission cannot exceed {{cap}}","percentMax":"Percentage cannot exceed 100","classMax":"Class code is {{max}} characters or fewer" },
    "delete": { "title":"Delete this commission?","body":"The commission for class “{{class}}” will be permanently removed. This action cannot be undone.","confirm":"Delete commission" },
    "toast": { "created":"Commission created","updated":"Commission updated","deleted":"Commission deleted" } },
  "reports": { "title":"Train reports","subtitle":"SLA tracking, refunds and class mix","from":"From","to":"To","grouping":"Grouping","daily":"Daily","monthly":"Monthly","generate":"Generate","downloadCsv":"Download CSV",
    "classDistribution":"Bookings and revenue by class","bookings":"Bookings","revenue":"Revenue",
    "performance": { "title":"Performance","totalBookings":"Total bookings","autoConfirm":"Auto-confirm rate","cancellation":"Cancellation rate","refundCompletion":"Refund completion rate","autoConfirmSla":"Auto-confirm SLA","refundSla":"Refund SLA" },
    "tdr": { "title":"Cancellations and refunds","totalCancelled":"Total cancelled","refundProcessed":"Refunds processed","pendingRefund":"Pending refunds","totalRefundValue":"Total refund value","cancelled":"Cancelled","refunded":"Refunded","byClass":"By class","cancelledCount":"Cancelled","refundValue":"Refund value" } },
  "travelUsers": { "title":"Saved passengers","subtitle":"Passengers saved by customers","owner":"Owner","name":"Passenger","age":"Age","gender":"Gender","berth":"Berth","nationality":"Nationality","food":"Food","bedroll":"Bedroll","childBerth":"Child berth","filterGender":"Gender","search":"Search name or owner…" },
  "irctcAccounts": { "title":"IRCTC accounts","subtitle":"Customer-linked IRCTC logins","tabs": { "all":"All","active":"Active","deleted":"Deleted" },"login":"IRCTC login","primary":"Primary","owner":"Owner","search":"Search login or owner…" },
  "enums": { "confirmed":"Confirmed","pending":"Pending","failed":"Failed","cancelled":"Cancelled","paid":"Paid","refunded":"Refunded","none":"None","processing":"Processing","flat":"Flat","percentage":"Percentage","cnf":"Confirmed","rac":"RAC","wl":"Waitlisted" }
}
```
- The params above (`{{count}}`, `{{amount}}`, `{{pnr}}`, `{{user}}`, `{{class}}`, `{{cap}}`, `{{max}}`, `{{period}}`, `{{seconds}}`, `{{value}}`) must match across all 7 files.
- Add the `nav.items.train*` keys and `nav.sections.adminTrain` to Rider_Web's 7 files, and the `adminUsers.permissions.*` / `adminProfile.permissions.*` keys for the five new permissions.

---

## 2.12 N1 Change Requests (maker-checker review)

**Purpose:** let makers see their submissions and checkers review a before/after diff and approve or reject. It is generic: Workflow stores the two JSON snapshots and never interprets them (`RIDER/Rider_WorkflowService/docs/CHANGE_REQUESTS.md`).

**Routes and menu**
- List: `/change-requests`. Detail: `/change-requests/:id`.
- Permission: `review_changes`. Sidebar: section System (`nav.sections.adminSystem`), label "Change requests", with a pending badge (call the list with `pendingForMe=true&size=1` and read `total`).
- Gateway privileges (service `rider-workflow`): `WORKFLOW_CHANGE_REQUEST_LIST_READ`, `_DETAIL_READ`, `_TIMELINE_READ`, `_APPROVE_CREATE`, `_REJECT_CREATE`, `_WITHDRAW_CREATE`, `_PROPOSE_CREATE`.
- Base URL: `${environment.workflowApiUrl}/workflow/change-requests` (same pattern as `RW/workflow/workflow-service.ts`).

**List screen**
- Tabs: All / Mine (`mine=true`) / Pending for me (`pendingForMe=true`).
- Filters: Status select (All, PENDING, APPROVED, REJECTED, WITHDRAWN, APPLIED, STALE, APPLY_FAILED), Subject type (text with suggestions: `CONFIG_SETTING`, `PRICING_CONFIG`; free text accepted), Subject id (text). Page size 20 (1 to 100).
- Table columns: Created (date-time), Title, Subject (type chip + id mono, truncated), Maker, Status badge, Checker, Decided at, with a row click to detail.
- Status tones:

| Status | Tone |
|---|---|
| PENDING | warning |
| APPROVED | info |
| APPLIED | success |
| REJECTED | danger |
| STALE | warning |
| APPLY_FAILED | danger |
| WITHDRAWN | neutral |

- Empty states: "No change requests". Per tab, "Nothing is waiting for you."
- The total comes from `object.total` (or the `X-Total-Count` header).

**Detail screen (`/change-requests/:id`)**
1. Header: title, status badge, summary text, subject type and id, "Made by X on date", maker comment.
2. Config subjects: when `subjectType === 'CONFIG_SETTING'`, the `subjectId` is `key|SCOPE|cityOrEmpty` (from `SettingChangeService`). Parse it and show a link "Open setting" to `/config-settings/:key`.
3. Counters: Added n, Removed n, Changed n (from `diff`).
4. **Before / After side by side:** two panels with pretty-printed JSON (monospace, scroll). Highlight lines whose path is in the diff (added green, removed red, changed amber).
5. **Field-level diff table:** columns Path (mono), Change (ADDED, REMOVED, CHANGED badge), Before, After. Values are rendered as JSON text; truncate long values with an expand control. Toggle "Show only changed" (default on, since the table lists only differing entries anyway).
6. Decision card (visible only while `PENDING`):
   - **Approve** button with an optional comment (max 4000 chars). It calls approve. On success the owner is called immediately, so reload and show the new status (APPLIED, STALE, APPLY_FAILED or APPROVED).
   - **Reject** button with a **required** comment (non-empty after trim, max 4000). Disable the confirm button until it is filled.
   - **Four-eyes rule:** if `request.maker === current user id`, hide Approve and Reject and show a note "You made this request, so someone else must review it." Also handle a 403 with that message. Comparing ids across the AdminWeb and UAM identities is UNVERIFIED.
   - **Withdraw** button: shown only to the maker while `PENDING`. Confirm dialog, then the call.
7. Apply state panel (when status is APPROVED, APPLIED, STALE or APPLY_FAILED): decided at, applied at, `applyAttempts`, `nextApplyAt`, `applyError`. For STALE show "The value changed after this request was made. Nothing was applied. Submit a new request." For APPLY_FAILED show "Retrying automatically" when `nextApplyAt` is set, or "Attempts exhausted" when it is null.
8. **Timeline:** vertical list of entries `{at, type, taskName, actor, decision, text, dueDate, slaBreached, durationMillis, attachmentId}`. Known types: `TASK_CREATED` (documented), `CHANGE_APPLIED`, `CHANGE_STALE`, `CHANGE_APPLY_FAILED` (documented). The other types (claim, completion, ended) come from the review process (UNVERIFIED names), so render unknown types generically with a key map and a raw-code fallback. Show actor, decision badge and the comment text.
   - A 404 "This change request has no review instance." may occur; show an empty timeline.
- Loading skeleton. Error card with Retry. 404 shows "Change request not found".

**Backend (ready); verified in `controller/ChangeRequestController.java` and `changerequest/*`**
- `GET /change-requests?status=&subjectType=&subjectId=&mine=&pendingForMe=&page=&size=` (page appears zero-based per `ChangeRequestPage`, UNVERIFIED for the request param).
- `GET /change-requests/{id}` returns `ChangeRequestDetail`.
- `POST /{id}/approve` with an optional `{comment}`; `POST /{id}/reject` with a required `{comment}` (400 without); `POST /{id}/withdraw`.
- `GET /{id}/timeline` returns `InstanceTimeline`.
- `POST /change-requests` (submit) is used by owner services and the Settings flow, not by this UI.
- Status codes: 403 for the maker, or for anyone not offered the review step; 409 when no longer pending.

```ts
export type ChangeRequestStatus = 'PENDING'|'APPROVED'|'REJECTED'|'WITHDRAWN'|'APPLIED'|'STALE'|'APPLY_FAILED';
export interface ChangeRequestView { id: string; subjectType: string; subjectId: string; title: string; summary: string | null; status: ChangeRequestStatus;
  maker: string; makerComment: string | null; checker: string | null; checkerComment: string | null; instanceId: string | null; flowKey: string; previousRequestId: string | null; beforeHash: string;
  createdAt: string; decidedAt: string | null; appliedAt: string | null; applyAttempts: number; nextApplyAt: string | null; applyError: string | null; }
export interface ChangeRequestPage { items: ChangeRequestView[]; page: number; size: number; total: number; }
export type DiffChange = 'ADDED' | 'REMOVED' | 'CHANGED';
export interface DiffEntry { path: string; change: DiffChange; before: unknown; after: unknown; }
export interface ChangeDiff { entries: DiffEntry[]; added: number; removed: number; changed: number; }
export interface ChangeRequestDetail { request: ChangeRequestView; before: Record<string, unknown>; after: Record<string, unknown>; diff: ChangeDiff; }
export interface TimelineEntry { at: string; type: string; taskId: string | null; taskName: string | null; actor: string | null; decision: string | null; text: string | null; dueDate: string | null; slaBreached: boolean | null; durationMillis: number | null; attachmentId: string | null; }
export interface ChangeRequestTimeline { instanceId: string; processKey: string; processName: string; active: boolean; startedAt: string; endedAt: string | null; subjectType: string; subjectId: string; reference: string | null; outcome: string | null; entries: TimelineEntry[]; }
export interface ChangeRequestListParams { status?: ChangeRequestStatus; subjectType?: string; subjectId?: string; mine?: boolean; pendingForMe?: boolean; page?: number; size?: number; }
```
- Diff paths: dots for keys, brackets for indexes (`fees.payment[2].pct`). The root is `$`. Keys that are not plain identifiers are written `["odd.key"]`.
- Display `CHANGED` on a type change as both whole values.

**Services:** `ChangeRequestsService` (workflow envelope): `list(params)`, `get(id)`, `timeline(id)`, `approve(id, comment?)`, `reject(id, comment)`, `withdraw(id)`, `pendingCount()`.

**Components:** `ChangeRequestsList`, `ChangeRequestDetail`, `DiffTable`, `JsonSnapshotPanel`, `DecisionCard`, `ApplyStatePanel`, `RequestTimeline`.

**Files:** `AW/change-requests/` containing `change-requests-module.ts`, `change-requests-routing-module.ts`, `change-requests.constants.ts` (`CR_STATUS_FILTERS`, `CR_STATUS_LABEL_KEYS`, `CR_STATUS_TONES`, `CR_DIFF_LABEL_KEYS`, `CR_TIMELINE_TYPE_LABEL_KEYS`, `CR_COMMENT_MAX = 4000`, `CR_PAGE_SIZE_OPTIONS`), `change-requests.models.ts`.

**Validators:** reject comment `Validators.required` plus a trim check, `maxLength(4000)`; approve comment optional `maxLength(4000)`.

**Full English key list: `adminChangeRequests`**
```json
"adminChangeRequests": {
  "title":"Change requests","subtitle":"Review proposed changes before they take effect",
  "tabs": { "all":"All","mine":"My requests","pendingForMe":"Pending for me" },
  "filters": { "status":"Status","subjectType":"Subject type","subjectId":"Subject id","all":"All" },
  "cols": { "created":"Created","title":"Title","subject":"Subject","maker":"Maker","status":"Status","checker":"Checker","decided":"Decided" },
  "status": { "PENDING":"Pending","APPROVED":"Approved","REJECTED":"Rejected","WITHDRAWN":"Withdrawn","APPLIED":"Applied","STALE":"Stale","APPLY_FAILED":"Apply failed" },
  "empty": { "all":"No change requests","mine":"You have not submitted any change requests","pendingForMe":"Nothing is waiting for your review" },
  "detail": { "back":"Back to change requests","madeBy":"Made by {{maker}} on {{date}}","makerComment":"Maker’s comment","openSubject":"Open setting","notFound":"Change request not found","loadError":"Could not load this change request",
    "summary": { "added":"Added {{count}}","removed":"Removed {{count}}","changed":"Changed {{count}}" },
    "snapshots": { "before":"Before","after":"After" },
    "diff": { "title":"Field changes","path":"Path","change":"Change","before":"Before","after":"After","onlyChanged":"Show only changed","expand":"Show full value","collapse":"Collapse","none":"No differences","ADDED":"Added","REMOVED":"Removed","CHANGED":"Changed" },
    "decision": { "title":"Your decision","approve":"Approve","reject":"Reject","withdraw":"Withdraw","comment":"Comment","commentOptional":"Comment (optional)","commentRequired":"A comment is required to reject","rejectTitle":"Reject this change","approveTitle":"Approve this change","withdrawTitle":"Withdraw this request","withdrawBody":"The request will be closed and nothing will be applied.","makerNote":"You made this request, so someone else must review it.","notOffered":"You are not a reviewer for this request" },
    "apply": { "title":"Apply status","decidedAt":"Decided at","appliedAt":"Applied at","attempts":"Attempts","nextAttempt":"Next attempt","error":"Error","staleBody":"The value changed after this request was made. Nothing was applied. Submit a new request.","retrying":"Retrying automatically","exhausted":"Attempts exhausted. Contact an administrator." },
    "timeline": { "title":"Timeline","empty":"No history yet","actor":"By {{actor}}","slaBreached":"SLA breached","types": { "TASK_CREATED":"Review requested","CHANGE_APPLIED":"Change applied","CHANGE_STALE":"Change stale","CHANGE_APPLY_FAILED":"Apply failed" } } },
  "toast": { "approved":"Request approved","rejected":"Request rejected","withdrawn":"Request withdrawn","noLongerPending":"This request is no longer pending" }
}
```

---

## 2.13 N2 Settings (Rider_ConfigService)

**Status of the backend (read at the time of writing; the service is in progress, so everything here is UNVERIFIED for runtime):** `RIDER/Rider_ConfigService` now has controllers for settings, cities, banners, FAQs, app versions, public content and internal apply, plus a catalog `src/main/resources/config-definitions.json` with 36 definitions.
- Categories: Dispatch 9, Location 1, Train fees 4, Train refunds 1, Train reconciliation 7, Login security 4, Ride security 2, Ride fees 1, Scheduled rides 2, Safety 2, Payments 2, Pricing 1.
- HIGH risk keys: `train.fees.paymentFeePct`, `train.fees.paymentFeeGstPct`, `train.fees.defaultAgentCharge`, `train.fees.cancellationChargesPct`, `train.refund.autoEnabled`, `uam.otp.*`, `ride.startOtp.*`, `ride.cancellation.driverArrivingFee`, `payment.fareVerification.*`.
- **Not yet in place:** a gateway route for `rider/config` (`RouteConfig.java` and the `RequestVersioning` prefix table have no entry) and no `rider-config` entries in `privilege.json` (gap G20).

**Routes and menu**
- `/config-settings` (list), `/config-settings/:key` (detail), `/config-settings/cities`, `/config-settings/banners`, `/config-settings/faqs`, `/config-settings/app-versions`.
- Permissions: `system_config` for settings and cities. `manage_content` for banners, FAQs and app versions.
- Keep the existing `/settings` (profile security/TOTP) and move the platform-config tab to a redirect once this ships. The existing `AW/settings/settings.constants.ts` fields (`platform_commission_pct` and others) come from the AdminAPI in-memory stub and are replaced by definitions here.
- Base: `${environment.configApiUrl}/config/...`.

**Backend (read from the controllers)**

| Method and path | Purpose | Notes |
|---|---|---|
| `GET /config/settings?category&q&risk&page&pageSize` | list | `PageResult<SettingSummary>`; one-based `page`; `AdminPaging.size` max (value UNVERIFIED, request 100) |
| `GET /config/settings/{key}` | detail | `SettingDetail` |
| `PUT /config/settings/{key}` | set a value | wrapped `{requestObject: SetSettingRequest}`; forwards the caller's `Authorization` header |
| `DELETE /config/settings/{key}/cities/{cityCode}?reason=` | remove a city override | reason required; same risk rule |
| `GET /config/settings/{key}/history?scope&cityCode&page&pageSize` | history | `PageResult<HistoryView>` |
| `POST /config/settings/{key}/rollback` | roll back | wrapped `RollbackRequest` |
| `GET/POST/PATCH /config/cities`, `PATCH /config/cities/{code}/deactivate` | cities | |
| `GET/POST/PUT/DELETE /config/banners`, `/faqs`, `/app-versions` | content | PUT replaces every field |

- **HTTP outcome:** 200 for APPLIED or SCHEDULED. **202** (message "Submitted for approval") for PENDING_APPROVAL with `changeRequestId`. A HIGH risk change is never applied directly. Only the Workflow callback applies it.
- Whether a rollback of a HIGH key also goes to approval is stated as "Same risk rule" in the controller docs.

```ts
export type ValueType = 'STRING'|'INT'|'DECIMAL'|'BOOLEAN'|'DURATION_SECONDS'|'ENUM'|'JSON';
export type Risk = 'LOW' | 'HIGH';
export type ScopeType = 'GLOBAL' | 'CITY';
export interface SettingDefinition { key: string; valueType: ValueType; defaultValue: string | null; min: string | null; max: string | null; enumValues: string[]; unit: string | null; category: string; description: string | null; risk: Risk; cityOverridable: boolean; ownerService: string | null; active: boolean; }
export interface PendingChange { action: string; value: string | null; effectiveFrom: string | null; reason: string | null; maker: string | null; changeRequestId: string | null; }
export interface SettingValue { scopeType: ScopeType; cityCode: string | null; value: string | null; version: number; status: 'ACTIVE' | 'SCHEDULED'; effectiveFrom: string | null; setBy: string | null; reason: string | null; pending: PendingChange | null; }
export interface SettingSummary { definition: SettingDefinition; globalValue: SettingValue | null; effectiveGlobal: string | null; cityOverrideCount: number; }
export interface HistoryEntry { id: number; key: string; scopeType: ScopeType; cityCode: string | null; version: number; oldValue: string | null; newValue: string | null; action: 'SET'|'REMOVE'|'ROLLBACK'|'SCHEDULED_ACTIVATED'; reason: string | null; maker: string | null; checker: string | null; changeRequestId: string | null; effectiveFrom: string | null; createdAt: string; }
export interface SettingDetail { definition: SettingDefinition; globalValue: SettingValue | null; effectiveGlobal: string | null; cityOverrides: SettingValue[]; recentChanges: HistoryEntry[]; }
export interface SetSettingRequest { scope: ScopeType; cityCode?: string; value: string | number | boolean | Record<string, unknown> | unknown[]; reason: string; effectiveFrom?: string; }
export interface RollbackRequest { toVersion?: number; historyId?: number; scope: ScopeType; cityCode?: string; reason: string; }   // exactly one of toVersion / historyId
export interface ChangeOutcome { status: 'APPLIED'|'SCHEDULED'|'PENDING_APPROVAL'; version: number | null; changeRequestId: string | null; effectiveFrom: string | null; }
export interface PageResult<T> { content: T[]; totalElements: number; totalPages: number; size: number; number: number; numberOfElements: number; first: boolean; last: boolean; empty: boolean; }
```
(`DefinitionView.min/max` are strings. For STRING they bound length.)

**List screen layout**
- Controls: search `q`, Category select (derive the distinct values from the list), Risk select (All, LOW, HIGH), count line "N settings".
- **Grouped by category:** collapsible sections, one per `definition.category`, sorted alphabetically. Fetch with `pageSize=100` (the whole catalog is 36 now); loop pages if `totalPages > 1`.
- Row columns: Key (mono) with description under it, Value (formatted, see below) with unit, Source badge (Default, Global override, "N cities"), Risk badge (LOW neutral, **HIGH red with a shield icon**), a "city overridable" icon, and a "Pending" chip when `globalValue.pending` is set (shows scheduled time or "awaiting approval" with a link to `/change-requests/:id`).
- Value formatting by type: BOOLEAN shows Enabled/Disabled; DURATION_SECONDS shows seconds (optionally "1h 30m"); DECIMAL and INT show the number and unit; ENUM shows the raw value; JSON shows a truncated one-line preview.
- Row click goes to the detail. Empty state "No settings match your filters". Error card with Retry.

**Detail screen layout**
- Header: key, risk badge, type, unit, owner service, active flag, description. A constraints line: "Allowed 1 to 20 drivers" or "One of: A, B" or "Length 3 to 20".
- Global card: effective value, source, version, set by, reason, effective from. A pending box ("Change pending since…", link to the change request when `changeRequestId`). Default value shown. Button "Change value".
- City overrides table (only if `definition.cityOverridable`): City code, Value, Version, Set by, Reason, Effective from, Actions (Edit, Remove). Button "Add city override" (city select from `GET /config/cities?activeOnly=true`, excluding cities that already have an override).
- Tabs: "Recent changes" (the 10 in `recentChanges`) and "History" (paged, filter scope GLOBAL/CITY plus city). Each history row: Version, Action badge, Scope, Old to New value, Reason, Maker, Checker, Date, and a "Roll back to this" button that calls rollback with `historyId`.
- Rollback dialog: shows the target value, requires a reason (max 500), and the scope is taken from the row.

**Edit dialog**
- Fields:

| Field | Rule |
|---|---|
| Scope | GLOBAL or CITY. CITY is disabled when `!cityOverridable`. |
| City | required when CITY (select); omitted for GLOBAL (the server rejects a city with GLOBAL). |
| Value | control by type (below) |
| Reason | required, max 500 |
| Effective from | optional datetime; must be in the future; sent as an ISO-8601 instant |

- Value control by `valueType`:
  - BOOLEAN: toggle.
  - ENUM: select of `enumValues`.
  - INT: integer input, pattern `^-?\d+$`, min and max from the definition.
  - DURATION_SECONDS: integer ≥ 0, plus min and max.
  - DECIMAL: numeric input (step any), min and max.
  - STRING: text with `minLength` and `maxLength` from min and max (they are **lengths** for STRING).
  - JSON: monospace textarea with a validator (`JSON.parse` must succeed), sent as the parsed object or array.
  - Every value is at most 20,000 characters.
- Prefill with the current effective value.
- A dynamic validator is built from the definition in a small `setting-validators.ts` helper: required, numeric range with message "Allowed {{min}} to {{max}} {{unit}}", enum membership, string length, JSON parse.
- Server messages (400 from `ConfigValueValidator`) are shown verbatim. They never echo the value.
- **HIGH risk:** show a warning banner at the top of the dialog and on the submit button: "This is a high-risk setting. Your change will be sent for approval and will not take effect until a checker approves it."
  - On a 202 response, close the dialog, show an info toast "Sent for approval" and a persistent banner on the detail page: "Change sent for approval" with the link "View change request" to `/change-requests/{changeRequestId}`.
  - On 200 APPLIED show "Setting updated". On 200 SCHEDULED show "Scheduled for {{date}}".
- Remove city override: a prompt dialog for the required reason (max 500), then `DELETE ...?reason=`. The same 200/202 handling applies.

**Services:** `ConfigSettingsService` (`list`, `detail`, `set`, `removeOverride`, `history`, `rollback`), `ConfigCitiesService`, `ConfigContentService` (banners, faqs, app versions), `SettingValueFormatter` (pure formatting), `setting-validators.ts`.

**Components:** `SettingsList`, `SettingDetailPage`, `SettingEditDialog`, `SettingHistoryTable`, `CityOverridesTable`, `RiskBadge`, `RollbackDialog`.

**Constants:** `config-settings.constants.ts` holds `RISK_FILTERS`, `RISK_TONES`, `VALUE_TYPE_LABEL_KEYS`, `HISTORY_ACTION_LABEL_KEYS`, `SETTINGS_PAGE_SIZE = 100`, `REASON_MAX = 500`, `VALUE_MAX = 20000`, `CITY_CODE_PATTERN = /^[A-Z0-9_-]{2,20}$/`.

### N2b Cities (`/config-settings/cities`)
- Table: Code, Name, Timezone, Active, Updated by, Updated at. Actions: Edit, Deactivate.
- Create form: code (required, pattern `^[A-Z0-9_-]{2,20}$`, auto-uppercase), name (required, max 100), timezone (required, max 60, a select from IANA names such as `Asia/Kolkata`).
- Edit: name, timezone, active toggle (all optional; null leaves the value unchanged).

```ts
export interface CityView { code: string; name: string; timezone: string; active: boolean; createdBy: string | null; updatedBy: string | null; createdAt: string; updatedAt: string; }
export interface CreateCity { code: string; name: string; timezone: string; }
export interface UpdateCity { name?: string; timezone?: string; active?: boolean; }
```
- Calls: `GET /config/cities?activeOnly`, `POST /config/cities` (wrapped), `PATCH /config/cities/{code}` (wrapped), `PATCH /config/cities/{code}/deactivate`. Whether the list is paged is UNVERIFIED (treat it as a plain array).

### N2c Content: Banners, FAQs, App versions

Common shell: a table with filters, a side drawer form, a delete confirm. Audience and language and city are free text server-side ("ALL (default), CUSTOMER, DRIVER ..."). The permitted values are UNVERIFIED, so use a select with `ALL`, `CUSTOMER`, `DRIVER` and allow no other free text.

**Banners** (`GET /config/banners?q&audience&cityCode&language&active&page&pageSize`)
- Table columns: Image thumbnail, Title, Audience, City, Language, Window (startsAt to endsAt), Order, Active toggle, Actions.
- Form: `title` (required, max 200), `imageUrl` (required, max 500; upload through the existing document upload service, UNVERIFIED which), `linkUrl` (optional, max 500, URL pattern), `audience`, `cityCode` (empty means all), `language` (empty means all), `startsAt` and `endsAt` (optional; end must be after start), `displayOrder` (int ≥ 0), `active`.
- Update is a **full replace**: always send every field.
- Aditya's banner has extra fields (type promo/announcement/info, screen, bg_gradient, overlay). Rider's model is different. The "screen" placement concept has no equivalent (note for product).

**FAQs**
- Form: `question` (required, max 500), `answer` (required, max 20000), `audience`, `language` (default `en`, one of the 7), `cityCode`, `displayOrder`, `active`.
- Aditya has audience tabs user/driver, max question 100 and answer 500. Rider's limits are higher.

**App versions** (`GET /config/app-versions?app&platform&cityCode&active&page&pageSize`)
- Form: `app` (required, e.g. CUSTOMER or DRIVER), `platform` (required, ANDROID or IOS), `minVersion` (required), `latestVersion` (required), `forceUpdate`, `message` (max 500), `cityCode`, `active`.
- Recommended client validators: both versions match `^\d+\.\d+\.\d+$` (UNVERIFIED format) and `min ≤ latest`.

```ts
export interface BannerRequest { title: string; imageUrl: string; linkUrl?: string; audience?: string; cityCode?: string; language?: string; startsAt?: string; endsAt?: string; displayOrder?: number; active?: boolean; }
export interface BannerView extends Required<Pick<BannerRequest,'title'|'imageUrl'>> { id: number; linkUrl: string | null; audience: string; cityCode: string | null; language: string | null; startsAt: string | null; endsAt: string | null; displayOrder: number; active: boolean; createdBy: string | null; updatedBy: string | null; createdAt: string; updatedAt: string; }
export interface FaqRequest { question: string; answer: string; audience?: string; language?: string; cityCode?: string; displayOrder?: number; active?: boolean; }
export interface FaqView { id: number; question: string; answer: string; audience: string; language: string; cityCode: string | null; displayOrder: number; active: boolean; createdBy: string | null; updatedBy: string | null; createdAt: string; updatedAt: string; }
export interface AppVersionRequest { app: string; platform: string; minVersion: string; latestVersion: string; forceUpdate?: boolean; message?: string; cityCode?: string; active?: boolean; }
export interface AppVersionView { id: number; app: string; platform: string; minVersion: string; latestVersion: string; forceUpdate: boolean; message: string | null; cityCode: string | null; active: boolean; createdBy: string | null; updatedBy: string | null; createdAt: string; updatedAt: string; }
```
(DELETE is immediate and has no approval; these are LOW risk and "immediate" by design.)

**Files:** `AW/config-settings/` containing `config-settings-module.ts`, `config-settings-routing-module.ts`, `config-settings.constants.ts`, `config-content.constants.ts` (audiences, platforms, languages, drawer widths), `config-settings.models.ts`, `setting-validators.ts`.

**Sidebar (section `nav.sections.adminSystem`):** Settings `/admin/config-settings` (`system_config`), Banners `/admin/config-settings/banners`, FAQs, App versions (all `manage_content`), Cities (`system_config`), Change requests `/admin/change-requests` (`review_changes`).

**Full English key list: `adminConfig`**
```json
"adminConfig": {
  "title":"Settings","subtitle":"Platform settings, city overrides and content",
  "tabs": { "settings":"Settings","cities":"Cities","banners":"Banners","faqs":"FAQs","appVersions":"App versions" },
  "list": { "search":"Search settings…","category":"Category","allCategories":"All categories","risk":"Risk","allRisks":"All risks","count":"{{count}} settings","empty":"No settings match your filters","loadError":"Could not load settings","source": { "default":"Default","global":"Global value","cities":"{{count}} cities" },"pending":"Pending","awaitingApproval":"Awaiting approval","scheduledFor":"Scheduled for {{date}}","cityOverridable":"City overrides allowed" },
  "risk": { "LOW":"Low","HIGH":"High","highHint":"Changes need approval" },
  "type": { "STRING":"Text","INT":"Whole number","DECIMAL":"Decimal","BOOLEAN":"On / off","DURATION_SECONDS":"Duration (seconds)","ENUM":"Choice","JSON":"JSON" },
  "value": { "enabled":"Enabled","disabled":"Disabled","unset":"Not set" },
  "detail": { "back":"Back to settings","owner":"Used by {{service}}","constraints": { "range":"Allowed {{min}} to {{max}} {{unit}}","min":"At least {{min}} {{unit}}","max":"At most {{max}} {{unit}}","enum":"One of: {{values}}","length":"Length {{min}} to {{max}}" },
    "global": { "title":"Global value","effective":"Effective value","default":"Default","version":"Version","setBy":"Set by","reason":"Reason","effectiveFrom":"Effective from","change":"Change value" },
    "pendingBanner": "A change is waiting for approval","viewChangeRequest":"View change request","sentForApproval":"Sent for approval",
    "cities": { "title":"City overrides","empty":"No city overrides","add":"Add city override","city":"City","value":"Value","notOverridable":"This setting cannot be overridden per city","remove":"Remove override" },
    "recent":"Recent changes","history":"History" },
  "history": { "version":"Version","action":"Action","scope":"Scope","oldValue":"Old value","newValue":"New value","reason":"Reason","maker":"Maker","checker":"Checker","date":"Date","rollback":"Roll back to this","global":"Global","city":"City {{code}}","empty":"No history yet","filterScope":"Scope","actions": { "SET":"Set","REMOVE":"Removed","ROLLBACK":"Rolled back","SCHEDULED_ACTIVATED":"Scheduled change applied" } },
  "edit": { "title":"Change {{key}}","scope":"Scope","scopeGlobal":"Global","scopeCity":"City","city":"City","value":"New value","reason":"Reason for the change","reasonHint":"Required; recorded in the audit trail","effectiveFrom":"Take effect at (optional)","effectiveFromHint":"Leave empty to apply immediately","highWarning":"This is a high-risk setting. Your change will be sent for approval and will not take effect until a checker approves it.","submit":"Save change","submitForApproval":"Send for approval",
    "validation": { "required":"A value is required","integer":"Enter a whole number","number":"Enter a number","range":"Allowed {{min}} to {{max}} {{unit}}","enum":"Choose one of the allowed values","minLength":"At least {{min}} characters","maxLength":"At most {{max}} characters","json":"Enter valid JSON","reasonRequired":"A reason is required","reasonMax":"Reason must be 500 characters or fewer","future":"Choose a time in the future","cityRequired":"Choose a city" } },
  "rollback": { "title":"Roll back setting","body":"Restore {{key}} to the value it had after this change.","target":"Value to restore","confirm":"Roll back" },
  "removeOverride": { "title":"Remove city override","body":"{{city}} will use the global value again.","confirm":"Remove override" },
  "toast": { "applied":"Setting updated","scheduled":"Scheduled for {{date}}","sentForApproval":"Sent for approval","removed":"Override removed","rolledBack":"Setting rolled back" },
  "cities": { "title":"Cities","add":"Add city","edit":"Edit city","deactivate":"Deactivate","code":"Code","name":"Name","timezone":"Time zone","active":"Active","updatedBy":"Updated by","updatedAt":"Updated","codeHint":"2–20 letters, digits, - or _","codeInvalid":"Use 2–20 letters, digits, - or _","toast": { "created":"City created","updated":"City updated","deactivated":"City deactivated" },"deactivateConfirm":"Deactivate {{name}}?" },
  "content": { "audience": { "ALL":"Everyone","CUSTOMER":"Customers","DRIVER":"Drivers" },"allCities":"All cities","allLanguages":"All languages","active":"Active","inactive":"Inactive","order":"Order","window":"Visible window","deleteTitle":"Delete this item?","deleteBody":"This cannot be undone.","saved":"Saved","deleted":"Deleted",
    "banners": { "title":"Banners","add":"Add banner","edit":"Edit banner","image":"Image","bannerTitle":"Title","link":"Link URL","startsAt":"Starts at","endsAt":"Ends at","empty":"No banners","endBeforeStart":"End must be after start","linkInvalid":"Enter a valid URL" },
    "faqs": { "title":"FAQs","add":"Add FAQ","edit":"Edit FAQ","question":"Question","answer":"Answer","language":"Language","empty":"No FAQs" },
    "appVersions": { "title":"App versions","add":"Add app version","edit":"Edit app version","app":"App","platform":"Platform","minVersion":"Minimum version","latestVersion":"Latest version","forceUpdate":"Force update","message":"Message","empty":"No app versions","versionInvalid":"Use a version like 2.4.1","minAboveLatest":"Minimum cannot be above latest" } }
}
```

---

## 2.14 Partial cab screens (short specs; buildable parts only)

**C2 Cab rides (existing `AW/rides/*`)**
- Missing versus Aditya:
  - CSV export. Aditya: `GET /bookings/export` with filters. Rider has no export on `Rider_AdminAPI` `RideController` (gap G16).
  - A "stepper" timeline in the detail (requested, accepted, in progress, completed or cancelled). Rider's ride DTO would need the accepted timestamp (UNVERIFIED).
  - Cancellation-fee override. Aditya: `PATCH /bookings/:id/cancellation-fee {cancellation_fee, note}` (dialog: ₹ amount ≥ 0 and note). Rider only has `override-fare` (`POST /admin/rides/{id}/override-fare`), not a cancellation-fee endpoint (gap G16).
- Rider has more than Aditya: force-complete, reassign, cancel.
- Existing list endpoint `GET /api/v1/admin/rides?driverId&userId&status&vehicleType&from&to&page&size` already supports the date range and vehicle type. Verify that `AW/rides/rides.html` exposes the date filters (UNVERIFIED).

**C10 SOS alerts (new, partial backend)**
- Aditya shows two audience tabs (drivers and users) with booking status sub-tabs and a detail drawer (coordinates and map link, trip pickup/drop, user and driver contact).
- Rider: `GET /api/v1/sos` (privilege `RIDE_SOS_LIST`, `rider-ride`) returns the raw `SosAlertEntity[]`: `id, rideId, userId, userType, lat, lng, message, status` (starts as NEW), `createdAt, escalatedAt`.
- Gaps (G12): no filters or paging, no detail endpoint, no names or phones or pickup/drop, no status transitions (acknowledge, resolve), no admin-specific path.
- Interim buildable list: columns Time, Ride id, Raised by (userType + id), Location (link `https://maps.google.com/?q=lat,lng`), Message, Status, Escalated at.
- It needs a Material table, client-side filtering and polling (every 15 s, with `takeUntil`). Mark everything beyond that UNVERIFIED until the backend lands.

**C4/C5 Drivers and KYC**
- Existing `AW/drivers/*` covers approve, reject, suspend, reactivate, BGV clear, documents through DMS and onboarding of a driver.
- Missing versus Aditya:
  - Online-status tabs (online, on ride, offline, blocked).
  - Stats (completion rate, lifetime, this week and last week earnings) and a reviews section in the detail.
  - Bank details section.
  - A "Request re-upload" dialog with field checkboxes (Aadhaar front/back, DL front/back, PAN, RC, insurance, fitness) and a note.
- Rider backend:
  - `GET /api/v1/admin/drivers/{id}` shape for stats and reviews is UNVERIFIED.
  - Re-upload equivalent: `POST /api/v1/admin/onboarding-reviews/{submissionId}/return` in `Rider_OnboardingService` (privilege `ONBOARDING_ADMIN_REVIEW_*`; whether the gateway exposes `return` is UNVERIFIED, the privilege list only shows approve and reject).
  - Rider_Web already has an onboarding-reviews screen that may cover this.

**C1 Cab overview:** `AW/dashboard/*` uses `GET /admin/dashboard/summary`. Compare fields against Aditya's cab dashboard (ridesToday, revenueToday, activeDrivers, avgRating, ongoing, cancelled, pendingKyc, pendingPayouts, trend, status pie, revenue bars, recent rides). Parity is UNVERIFIED and is an S task once compared.

**C3 Live map:** blocked (see G15). Aditya's version is a fake grid with absolutely positioned car icons (`ADI/features/cab-map/pages/CabMap.tsx`) fed by `GET /cab/map/ongoing`. It is not a reference for a real map.

---

## 3. Backend gaps list

| ID | Gap | What is needed |
|---|---|---|
| G1 | **Admin cannot cancel a train booking for a user, and cannot preview the cancellation fee for a live booking.** `POST /api/v1/train/bookings/{id}/cancel`, `/file-tdr`, `/change-boarding-point`, `/opt-vikalp` and `/cancellation-charges` all use `CurrentUser.requireId()` and `store.loadOwned(...)`, which is owner-scoped (`cancellation/TrainCancellationService.java`). | Add `POST /api/v1/train/admin/bookings/{id}/cancel` (body `{psgnToken, reason}`), `POST /admin/bookings/{id}/cancellation-charges`, and optionally `/admin/bookings/{id}/file-tdr`, each with a gateway privilege `TRAIN_ADMIN_BOOKING_CANCEL_CREATE` etc. and an audit trail. |
| G2 | Admin download of a booking ticket PDF. `GET /train/bookings/{id}/ticket.pdf` is owner-scoped (UNVERIFIED). | `GET /train/admin/bookings/{id}/ticket.pdf`. |
| G3 | TDR screen has no TDR data. `GET /admin/tdr` returns bookings only (`findTdrPending`). | A persisted TDR record (tdrId, reason index and text, filedAt, IRCTC status, refund amount) and `GET /admin/tdr?page&status`. |
| G4 | `UserDirectory` has only `NoopUserDirectory` (`admin/AdminConfiguration.java`), so `userName`, `userPhone`, `ownerName` and `ownerPhone` are empty in every train admin response. Search by user name probably does not work (UNVERIFIED). | A UAM-backed `UserDirectory` bean. |
| G5 | Booking list does not support `travelClass` or `paymentStatus` filters, nor XLSX export (CSV only). Aditya sends both filters and `format=xlsx`. | Add `travelClass`, `paymentStatus` params and `format=xlsx` or drop them from the UI. |
| G6 | PNR lookup path `/api/v1/train/search/pnr/{pnr}` has no entry in `privilege.json` (only 61 rider-train entries, none for `search`). The response is an untyped `JsonNode`. | Add the privilege, a documented response DTO, and consider an admin alias without the per-IP rate limiter. |
| G7 | No Rider_TrainService privilege entries beyond those listed; confirm the gateway denies unknown paths and which roles hold each privilege (UNVERIFIED). | Seed role-to-privilege mappings for the new `view_train_ops`-style grouping. |
| G8 | Vikalp admin list/allotments. Only owner-scoped `vikalp-trains` and `opt-vikalp`. Aditya's page is a stub. | `GET /train/admin/vikalp` with a persisted allotment record (pnr, original train, alternate train, status). |
| G9 | Alerts feed. No endpoint. | `GET /train/admin/alerts` composed from reconciliation MANUAL_REVIEW, unverified payments, refund FAILED, flagged refunds. |
| G10 | Async report jobs. Aditya has `POST /reports/generate`, `GET /reports/jobs`, `GET /reports/jobs/{id}/download` with kinds bookings, revenue, tdr, users, performance and formats csv/xlsx/pdf. Rider has only synchronous TDR/performance/class-distribution (+CSV) and the bookings CSV. | A job table plus generate/list/download endpoints, and bookings/revenue/users report kinds. |
| G11 | Customer admin (list, detail with ride history and spend, suspend/reactivate with reason, export, counts, stats). `Rider_CustomerService` has `/internal/admin/customers` (list, stats, get, suspend, reactivate), service-token only; AdminAPI has only `CustomerServiceClient` for analytics and no controller. | AdminAPI controller `/api/v1/admin/customers/**` proxying those, plus an export endpoint, with gateway privileges. Rider_Web `onboarded-users` may already cover part of this (UNVERIFIED). |
| G12 | SOS: no filters, paging, detail, enrichment, or status transitions. | `GET /sos?status&userType&page`, `GET /sos/{id}` (ride, pickup/drop, names, phones), `PATCH /sos/{id}/status`. |
| G13 | Driver complaints: no entity or endpoint (complaint reasons, attachments, status pending/in_review/resolved/closed, admin note). | New complaints API (list by status, detail, patch status + note) and complaint-reason master. |
| G14 | Ratings moderation: only `GET /drivers/{id}/ratings/summary`, per-customer ratings, and the internal batch `InternalAdminRatingController`. | Admin ratings list (stars, feedback, ride, driver, customer, date) with filters. |
| G15 | Live map: no bulk fleet-positions or in-progress rides with coordinates. `GET /location/drivers/nearby` needs a centre point and radius. No map library in AW. | AdminAPI `GET /admin/fleet/live` (drivers with lat/lng/status/vehicle, in-progress rides with pickup/drop) and a map library decision. |
| G16 | Rides: CSV export and cancellation-fee override (`PATCH`/`POST /admin/rides/{id}/cancellation-fee`), plus an accepted-at timestamp for the stepper. | Add them to AdminAPI `RideController` and the Ride service internal admin controller. |
| G17 | Payouts: pending-per-driver summary, generate, mark-paid with UTR. | Per `docs/RIDER_VS_ADITYA_GAP_ANALYSIS.md` PAY-09 (existing finance payouts create empty batches). |
| G18 | Coupons admin CRUD (code generate, toggle, notify, usage counts). Rider has only `POST /pricing/promo/validate` and `GET /offers?userId=`; promo tables are duplicated across Pricing and Customer, usage is never recorded (PRM-01, PRM-02). | One promo owner with admin CRUD and usage tracking. |
| G19 | KYC re-upload with a field list. `onboarding-reviews/{id}/return` exists; the gateway privilege list shows only approve and reject. | Privilege for `return` and a field-level re-upload payload (UNVERIFIED). |
| G20 | **ConfigService is not reachable yet:** no gateway route/prefix for `rider/config` and no `rider-config` privileges in `privilege.json`. Catalog covers only 36 keys; Aditya's flags (maintenance mode, IRCTC sandbox, banner cycle time, support helplines, vikalp scheme, cab search radius, assign timeout, surge multiplier, geofencing, auto-cancellation limit) are absent. Whether `Rider_ConfigService` persists via JPA/Postgres or Mongo is inconsistent in `application.properties` (the schema is Flyway/Postgres but `railcab.config.persistence.type=mongo` is also set). | Gateway route, privileges (`CONFIG_SETTING_*`, `CONFIG_CITY_*`, `CONFIG_BANNER_*`, `CONFIG_FAQ_*`, `CONFIG_APPVERSION_*`), catalog additions. |
| G21 | Change requests: list lacks free-text search, maker/date filters and a count-only call (use `size=1`). Resolving UAM user ids to display names is not provided; the UI shows ids. | Optional: include maker/checker display names in `ChangeRequestView`. |
| G22 | Token compatibility between AdminWeb standalone login (AdminAPI JWT) and the UAM-signed JWT required by Train, Workflow and Config (§0.7). | Confirm a shared secret or use UAM login in standalone AdminWeb. |
| G23 | Content (banners): Aditya's banner model (type, screen placement, gradient, overlay text) differs from `ConfigBanner`. | Product decision on placement and type fields. |

---

## 4. Recommended build order and risks

### Batch 0: foundations (about 3 days)
1. Environment URLs (§0.6) and the envelope client (§2.0).
2. Shared components: status badge, pager, drawer, download helper.
3. New permission keys in AdminWeb and Rider_Web auth services, profile and admin-users constants.
4. Route registration in **both** routing modules.
5. Rider_Web sidebar entries and `nav.*` keys.
6. adminShared keys.
7. Check token acceptance by the three services (G22).

### Batch 1: train operations (backend fully ready)
Order: Bookings (list, drawer, export, refund/sync/reconcile actions, T2), Refunds and Stuck (T3, T4), Reconciliation (T7), Class commissions (T13), Dashboard (T1), Reports (T12 sync part), TDR basic list (T5), Travel users and IRCTC accounts (T11 part), PNR (T6) once G6 is closed.
- Effort: about 3 to 4 weeks for one engineer including i18n.
- Remove or redirect the old `train-bookings` module after cutover.

### Batch 2: Change Requests (N1)
- About 1 to 1.5 weeks. Build it right after Batch 1 because Settings depends on its detail route for the HIGH-risk link.
- Backend fully ready.

### Batch 3: Settings (N2), after ConfigService is routed
1. Gateway route and privileges (G20) first.
2. Settings list, detail, edit, history, rollback.
3. Cities.
4. Banners, FAQs and App versions.
- About 3 weeks.
- Start the Angular work against the verified DTOs in this spec but gate release on the gateway route.

### Batch 4: screens with backend gaps (needs backend work first)
Customers (G11), coupons (G18), SOS (G12), driver complaints (G13), ratings (G14), payouts (G17), async reports (G10), Vikalp (G8), alerts (G9), live map (G15), cab ride export and fee override (G16), driver detail enrichment.

### Risks
1. **Token compatibility (G22)** may break all three new services in the standalone app; it is fine under Rider_Web federation.
2. **Two envelopes and `{requestObject}` wrapping.** Using the existing `ApiService` will silently return `undefined`. Use the new envelope client, with unit tests for `success:false`.
3. **Owner-scoped train endpoints (G1).** Without new admin endpoints the drawer cannot cancel on behalf of a user or show a live fee. Decide whether to hide these buttons at launch.
4. **Blank user names (G4)** make the bookings, refunds and dashboard tables look broken until the UAM directory bean exists. Search by user name may also not work.
5. **ConfigService still moving.** Controllers appeared during this analysis; DTO field names may change. Keep DTOs in one `config-settings.models.ts` and re-read `setting/dto/*`, `city/dto/*` and `content/*/*Dtos.java` before coding.
6. **Maker identity comparison** for the four-eyes UI relies on matching the AdminWeb user id to Workflow's `maker`. If they differ, the UI will wrongly show Approve/Reject to the maker (the server still returns 403).
7. **Charts and map:** no chart or map library. Using CSS bars keeps the bundle small but is more code; adding a library needs a federation `shared` review (`federation.config.mjs`).
8. **i18n volume:** roughly 600 new keys times 6 non-English languages. Translation quality must be reviewed by native speakers (per CLAUDE.md). Missing keys fall back to English silently, so add a key-parity check to CI.
9. **Export and polling:** CSV export holds up to 50,000 rows in memory server-side. Use a blob download and disable the button while pending. Polling screens (SOS, reconciliation status) must stop in `ngOnDestroy`.
10. **Unverified items to confirm early:** `grouping` values for reports, the reconciliation queue response shape (list vs page), the workflow list `page` base, timeline entry types, the cities list shape, allowed audience/app/platform values, and the exact `FieldValidationError` shape.
