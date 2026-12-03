# CLAUDE.md — Matrimonial Platform Web (Angular)

> **CURRENT STATE - read this first; it supersedes older sections below where they disagree.**
> - **No ops login, TOTP or ops-user management in this app.** Staff sign in through Rider_Web / UAM; this app only consumes
>   UAM tokens. The old default admin / `POST /api/ops/bootstrap` / TOTP-enrolment notes below no longer apply.
> - **Staff pickers read UAM** (`StaffDirectoryService` -> `GET /api/v1/uam/directory/users?roleCode=MATRIMONY_RM`).
> - **RM Cases:** "Assign" can name a manager, assign to yourself, or **Allocate automatically** (opens a workflow case that the
>   allocation policy hands to a relationship manager; the assignment appears once allocated).
> - **Menu and access are privilege-based, drawn by the host.** The portal's menu is Rider_Web's (`nav-items.constants.ts`,
>   matrimony sections); the old role-based `shared/nav-items.ts` and the in-app sidebar are gone. Each content route carries
>   `data.permission` (a screen key from `MATRIMONY_ROUTE_PERMISSIONS`, the same keys as the host menu) and `accessGuard`
>   checks it against the user's privileges (`RouPrivilegeAccessService.canOpen`), never role names. A new screen needs its key
>   here, in Rider_Web's menu and in rou-shared-lib's `ROU_PERMISSION_PRIVILEGES`. The journey-ordered navigation note below is history.
> - Review and photo-verification queues still exist here; the same work can also be done as workflow tickets once
>   `WORKFLOW_ENABLED` is on in the API. Do not remove the queues until that flow is verified in production.

## Project
- **App name:** matrimonial-web
- **Purpose:** Web client for the matrimonial platform, consuming `matrimonial-api`. No business logic here — this is a thin client over the API.
- **MVP scope:** registration/login, profile creation & edit, search/filter, match suggestions list, interest send/accept/decline, messaging (post-accept only), privacy settings screen.
- **Explicitly out of scope for MVP1:** payments/premium UI, document verification UI, video calling, push notifications (email only, so no in-app notification center needed yet).

## Stack
- Angular <version — e.g. 18>, standalone components (no NgModules unless the project already uses them)
- State: <Signals / NgRx / a simple service+RxJS store — pick one, don't mix>
- HTTP: Angular `HttpClient` with a single `ApiService`/interceptor layer — no direct `HttpClient` calls scattered in components
- Auth: JWT stored per your security policy (prefer httpOnly cookie over localStorage if the API supports it); route guards for authenticated routes
- Styling: <Tailwind / Angular Material / SCSS — pick one>
- Forms: Reactive Forms only (no template-driven forms)

## Folder structure
```
src/app/
  core/            # auth guard, interceptors, api service, app-wide singletons
  shared/          # shared components, pipes, directives used across features
  features/
    auth/          # login, register, OTP verify
    profile/       # create/edit profile, privacy settings
    search/        # search/filter UI
    matches/       # match suggestions list
    interests/     # sent/received interest requests
    messaging/      # conversation list + thread (post-accept only)
  app.routes.ts
  app.config.ts
```
Each feature is self-contained: its own components, services, and routes. Shared code only in `shared/` or `core/`.

## Conventions
- Components stay presentational where possible; API calls and business logic live in feature services, not components.
- One `ApiService` (or per-feature API service) wrapping `HttpClient` — never call `HttpClient` directly from a component.
- All API calls handle loading + error states explicitly — no silent failures.
- Route guards protect authenticated feature routes (`profile`, `search`, `matches`, `interests`, `messaging`).
- Respect API-driven privacy: if the API withholds a field (contact info, etc.) based on PrivacySetting, the UI must gracefully show "hidden" state, not assume the field exists.
- Naming: `kebab-case` files, `PascalCase` classes/components, `camelCase` variables/methods — standard Angular style guide.

## Commands Claude should run to verify its own work
```
ng test
ng lint
ng build            # sanity check production build compiles
```
Don't consider a task complete until tests pass and lint is clean.

## What NOT to do
- Don't add new npm packages without asking first.
- Don't put API calls directly in components — always go through a service.
- Don't build payment, verification, or notification-center UI — out of scope for MVP1.
- Don't duplicate matching/scoring logic on the frontend — the API returns ranked results; the UI just displays them.

## Testing expectations
- Unit tests for feature services (API interaction, error handling).
- Component tests for key flows: registration form validation, search filter behavior, interest send/accept/decline UI states.
- E2E (if set up): registration → profile creation → search → send interest happy path.

## Notes / gotchas
- <fill in as they come up — e.g. API base URL per environment, CORS setup with matrimonial-api, photo upload flow/limits>


# CLAUDE.md — Matrimonial Platform Web — Operations Portal (Angular)

## Project
- **App name:** matrimonial-web-ops
- **Purpose:** Internal-only web portal for operations staff, consuming `matrimonial-api`'s `/api/ops/**` endpoints. No business logic here — thin client over the API, same as the customer app.
- **Audience:** internal ops/admin staff ONLY. This is a SEPARATE app from `matrimonial-web-customer`. There is no public signup — ops accounts are provisioned, not self-registered. Do not add a registration screen to this app.
- **MVP scope:**
  - Ops login (email/password + mandatory TOTP — no Google login for ops accounts)
  - Profile verification queue: list of PENDING_REVIEW profiles
  - Approve / reject a profile, with optional notes
  - Basic platform setup/config screens (whatever config values the platform needs tunable without a redeploy — define as they come up)
  - Basic ops user account management (view/deactivate ops accounts) — full CRUD not required for MVP1 if accounts are seeded manually
- **Explicitly out of scope for MVP1:** customer-facing features (search, matching, messaging — none of that belongs here), document/ID verification. (Payments, analytics dashboards and the audit log UI *were* on this list and have since been built — see the Payments console note below.)

## Stack
- Angular <version — match matrimonial-web-customer's version for consistency>, standalone components
- State: <same choice as matrimonial-web-customer for consistency>
- HTTP: single `ApiService`/interceptor layer targeting `matrimonial-api`'s `/api/ops/**` endpoints
- Auth: JWT (role must be `OPS`) — route guard rejects any token without the OPS role, not just unauthenticated users
- Styling: <match matrimonial-web-customer, or a distinct internal-tool look if preferred — call it out explicitly>
- Forms: Reactive Forms only

## Folder structure
```
src/app/
  core/            # auth guard (OPS-role-aware), interceptors, api service
  shared/          # shared components/pipes
  features/
    auth/          # login + TOTP verification (no registration screen)
    review-queue/  # pending profiles list, approve/reject actions
    config/        # platform setup/config screens
    accounts/      # ops account management (view/deactivate)
  app.routes.ts
  app.config.ts
```

## Conventions
- Every route beyond `/login` is guarded and requires `role === 'OPS'` — verify this server-side too (the API must reject non-OPS tokens on `/api/ops/**`, this app's guard is a UX convenience, not the real security boundary).
- Components stay presentational; API calls and business logic live in feature services.
- Approve/reject actions should require explicit confirmation (this is a real decision affecting a real user's profile) — don't make it a single accidental click.
- Show enough profile detail in the review queue for a reviewer to make a real decision (photos, key fields) — don't make them open another tool to see what they're approving.

## Commands Claude should run to verify its own work
```
ng test
ng lint
ng build
```
Don't consider a task complete until tests pass and lint is clean.

## What NOT to do
- Don't add a public registration/signup screen — ops accounts are provisioned only.
- Don't add any customer-facing feature (search, matches, interests, messaging) to this app.
- Don't add new npm packages without asking first.
- Don't put API calls directly in components — always go through a service.
- Don't skip the confirmation step on approve/reject actions.

## Testing expectations
- Unit tests for feature services (API interaction, error handling).
- Component tests: login + TOTP flow, review queue rendering, approve/reject confirmation flow.
- Guard tests: verify non-OPS tokens are rejected client-side (in addition to server-side enforcement).

## Notes / gotchas
- **Default local-dev admin account** — seeded via `POST /api/ops/bootstrap` against the backend's
  default dev bootstrap secret (`change-this-development-only-bootstrap-secret`, the fallback value
  of `app.ops.bootstrap-secret`/`OPS_BOOTSTRAP_SECRET` when no env override is set — see
  `matrimonial-api/DEPLOYMENT_SECRETS.md`). Dev-only; a real deployment must override
  `OPS_BOOTSTRAP_SECRET` and not rely on this account existing.
  - Email: `admin@pasupukumkuma.net`
  - Password: `Admin@12345`
  - On first login this account is forced through 2FA enrollment (`totpSetupRequired: true`) —
    scan the QR with any authenticator app; there is no way to skip it.
  - `POST /api/ops/bootstrap` self-disables (`409 OPS_ACCOUNT_ALREADY_EXISTS`) once any OPS account
    exists, so this only ever needs to run once per fresh backend database. Additional ops accounts
    are provisioned from inside the portal itself (Ops Users screen → `POST /api/ops/users`).
- **Reusable pagination** (`shared/components/pagination-bar`) — a single `<app-pagination-bar>` component now backs every table/list in the portal (profile review, reports, success stories, ops users, platform config, RM cases): a pill-shaped first/previous/next control group, an active-page badge, an optional rows-per-page selector, and an honest "Showing X-Y" range - never an "of N total" claim, since the API has no total-count metadata (see the pagination metadata gap noted in matrimonial-api's CLAUDE.md).
  - **Two usage modes, both driven by the same `page`/`size`/`itemCount`/`hasMore` inputs**: profile review, reports, and success stories page server-side (the `page`/`size` params go to the API, `hasMore = results.length === size`). Ops users, platform config, and RM cases page **client-side** (over a fully-fetched array, sliced by `page`/`size` in the component) because their backing endpoints (`GET /ops/users`, `GET /ops/config/options`, `GET /ops/rm-assignments/mine`) don't accept `page`/`size` at all - they always return everything. Both modes emit the exact same `pageChange`/`sizeChange` events; only whether `load()` re-fetches or just re-slices differs.
  - Client-side pages clamp back to the last valid page after a fresh load if the current page would now be out of range (e.g. deactivating the last row on the last page).
  - Unit-tested (`pagination-bar.spec.ts`) - range math, disabled-state logic, and event emission, independent of any single screen's wiring.
- **RM case reassignment** (`rm-cases.ts`/`rm-cases.html`) — the "My RM Cases" screen only ever
  lists cases assigned to the logged-in ops user (`GET /ops/rm-assignments/mine`); there is no
  team-wide caseload view, since the backend has no "list all assignments" endpoint (only
  `findByOpsUserId`) — adding one would be a backend change, out of scope for this frontend-only pass.
  Within that constraint, two things were added on top of the existing self-assign-only flow:
  - The "assign a profile" row now has an ops-user picker (defaults to "myself", matching the API's
    own default-to-caller behavior) instead of always assigning to whoever's logged in - backed by
    `GET /ops/users` (list ops users), a backend endpoint added in a concurrent session's work.
  - Each row in the table has a "Reassign to…" dropdown that hands the case to a different ops user
    via the same `PUT /ops/profiles/{id}/rm-assignment` endpoint with an explicit `opsUserId` -
    confirmed first (`AppDialogService.confirm`, matching this app's approve/reject pattern), since a
    reassigned case immediately drops off the current user's list.
  - **Not live-verified in a browser** - a backend instance was already running (started by a
    concurrent session) under the seeded admin account with TOTP already enrolled, so a fresh login
    wasn't possible without that authenticator code; starting a second instance wouldn't have helped
    either, since `/api/ops/bootstrap` refuses once any ops account exists in the same database.
    Verified instead via: `ng build`/`ng test` passing, and a direct line-by-line comparison of the
    new API calls against `OpsRmController`/`RmCaseService`/`OpsUserController`'s actual request and
    response shapes. Worth an actual click-through once ops credentials are available.

- **Payments console** (`payments/`, `/api/ops/payments`) — added after the customer app grew a
  full payment lifecycle and ops turned out to have no visibility into it at all: no way to see a
  transaction, settle a stuck one, or answer *"I paid and got nothing, here's my reference"*.
  - **Search is server-side and paged in the query**, unlike the client-side-paged ops screens
    (ops users, platform config, RM cases) — payments are unbounded across all customers, so they
    get a real `Page<T>` from `PaymentTransactionRepository.search(criteria, pageable)`, implemented
    per backend (Mongo `Criteria`, JPA `Specification`) rather than filtered in memory.
  - **Three interventions, all audited** (`AuditAction.PAYMENT_STATUS_OVERRIDDEN` /
    `PAYMENT_REFUNDED`): re-check against the gateway (safe, non-destructive), manual status
    override, and refund. Override and refund both require a typed reason via the existing
    `AppDialogService.confirm({ withNotes, notesRequired })` — the same pattern as profile reject.
  - **A manual override never grants entitlements itself.** Forcing a payment to SUCCEEDED only
    makes it *confirmable*; the customer's own confirm still does the granting, so there stays one
    code path that hands out what was paid for.
  - **Refunds reverse entitlements only after the money actually moves** — gateway first, then
    revoke. The reverse order would strip a customer's credits over a refund the gateway refused.
    Credits already spent floor the balance at zero rather than going negative (a negative balance
    would block every future purchase); the shortfall is recorded in `Refund.entitlementOutcome`.
    The `PaymentTransaction` stays SUCCEEDED — the charge really happened; the `Refund` row records
    the reversal.
  - **Only Razorpay and the dev gateway have a real refund integration.** PayU and Toucan throw
    `REFUND_NOT_SUPPORTED`; ops refunds in the provider's own dashboard and records it here as a
    `MANUAL` refund, which still reverses entitlements and writes the audit trail. Implementing
    money-movement against an API that can't be exercised or sandbox-tested here would have been
    guesswork in the worst possible place — don't add one without a sandbox to verify against.
  - Revenue tiles on the dashboard report **gross and net separately**, never just net.
  - **Not live-verified in a browser** — same blocker as the RM-cases note above (no ops
    credentials/TOTP available in this environment). Verified via `ng build` + `ng test`, the
    backend's own unit tests, and line-by-line comparison against `OpsPaymentController`'s shapes.

- **Journey-ordered navigation** (`shared/nav-items.ts`, `layout/sidebar/`) - the sidebar is
  grouped by the *member lifecycle*, not by internal department. Reading it top to bottom walks a
  member from sign-up to wedding story: Overview -> 1 Onboarding & Trust -> 2 Matching & Support ->
  3 Safety & Moderation -> 4 Plans & Payments -> 5 Outcomes -> Platform. Each section states both
  sides of that moment (a `client:` line and an `ops:` line) so a new reviewer can learn what the
  portal is for from the menu alone, and each item carries a one-line `hint`.
  - `NAV_SECTIONS` is the single source of the journey; `NAV_ITEMS` only references a section key.
    Adding a screen means adding one entry with a `section` and a `hint` - the sidebar, the header's
    quick-navigate search (grouped by the same stages, matching hints as well as labels) and the
    header page title all derive from it. The old hand-maintained `PAGE_TITLES` map in `layout.ts`
    had gone stale - payments, blocks and audit log all showed "Dashboard" - so it is now generated
    from `NAV_ITEMS` with only the two non-menu routes (`profile`, `settings`) listed by hand.
  - **Live "waiting" badges** come from `PendingCountsService`, which reuses
    `/ops/analytics/summary` (there is no dedicated counts endpoint) behind a 30s throttle shared
    across the app, fails silently, and resets on logout so the next ops user on the tab never sees
    the previous one's queue depths. Only the three counts the summary actually returns are badged
    (profile review, reports, success stories) - photo verification has no pending count on the API.
  - The 72px collapsed rail shows a stage-numbered spine plus a dot for "something is waiting"; the
    full label, hint and count live in the tooltip (`.journey-tooltip` in `styles.scss` widens
    Material's default single-line tooltip to fit).
  - Section folds persist in `localStorage` (`ops.sidebar.collapsedSections`), but a section holding
    the active route always re-opens - a folded section hiding the page you're on is never intended.
  - Expanded sidebar is 288px (was 256px) to fit the two-line rows; `layout.scss`'s content margin
    follows it.
  - **Not live-verified in a browser** - same blocker as the notes above (no ops credentials/TOTP in
    this environment). Verified via `ng build` and `ng test` (22 passing, including new
    `nav-items.spec.ts` and `sidebar.spec.ts`).

- **Account avatar** (`shared/services/avatar-service.ts`, header + My Profile) — ops staff can now
  view, upload/replace and remove their own picture; it shows in the header button, the user menu,
  and the My Profile hero, falling back to initials wherever there is none.
  - Needed a **backend addition** — the API had no avatar concept at all. Ops accounts have no
    `Profile`, so the customer photo endpoints (`/profiles/me/photos`) could never have served this.
    Added `User.avatarFileId` plus `POST`/`GET`/`DELETE /api/account/avatar` (see matrimonial-api's
    `AccountAvatarService`), and `avatarFileId` on `AccountSelfResponse`.
  - `GET /account/avatar` returns raw bytes behind the Bearer header, so a plain `<img src>` can't
    load it. `AvatarService` fetches once via `HttpClient` and shares one object URL with every
    view - which is also why the header and My Profile stay in sync without knowing about each
    other. The URL is revoked and replaced on each change, so the replaced picture is never shown.
  - An upload binds the **locally picked file** immediately instead of re-downloading bytes the
    browser already has; the returned `avatarFileId` is recorded as current so the following
    `/account/me` reload doesn't trigger a redundant fetch.
  - Type/size are checked in the browser against the same rules the API enforces (JPEG/PNG/WEBP,
    the platform-wide `maxPhotoSizeBytes`) - the server still has the final say. Removal is
    confirmed through `AppDialogService`, matching the app's other destructive actions.
  - The header seeds the avatar (it's the only always-mounted component) and drops it on logout, so
    the next ops user on the same tab never sees the previous one's picture.
  - Unit-tested in `avatar-service.spec.ts` (fetch/no-refetch/upload/remove/logout paths).
  - **Not live-verified in a browser** - same no-ops-credentials blocker as the notes above;
    verified via `ng build`, `ng test` (29 passing) and the backend's own 664-test suite.

- **Insights screen** (`insights/`, `/insights`) — the counts-only dashboard answered "how many";
  this answers "which way is it going, where do we lose people, where does the money come from,
  and who is actually on the platform". Four tabs (Trends, Journey & Team, Revenue, Members) over
  the new `/ops/analytics/**` range endpoints.
  - **ApexCharts** (`apexcharts` + `ng-apexcharts`, agreed before installing) is imported only in
    `InsightsModule` and only as the standalone `ChartComponent`, so it stays in that lazy chunk -
    the initial bundle is unchanged and nobody who never opens Insights downloads it.
  - **Chart colours are read from the live CSS custom properties**, never hard-coded: the app has
    four accent palettes plus dark mode, and `ChartThemeService` re-emits on either changing so the
    component rebuilds its options (Apex will not re-read them on its own).
  - One load fills all four tabs, so switching tabs costs nothing; the range presets deliberately
    coarsen the bucket (90 days → weekly, 12 months → monthly) because daily bars stop being
    readable, and the chosen bucket is printed next to the picker rather than left to be inferred.
  - A chart with no data renders as `null` and the tab shows an empty state - never an empty frame.
  - **Layout classes are component-scoped, and that bit once.** `.stat-grid`, `.revenue-grid`,
    `.revenue-tile`, `.list-card` and `.tab-fade` are *not* global - dashboard, ops-users, profile
    and operational-settings each declare their own copy. Insights first shipped using them without
    declaring them, so every "grid" rendered as a stack of unstyled full-width divs on a wide
    monitor. They are now declared in `insights.scss` too (following the existing convention rather
    than promoting them to `styles.scss`, which would have changed three other screens). Before
    reusing a class seen in another feature's template, check whether it lives in `styles.scss`.
  - Charts sit in a `.chart-grid` (`auto-fit` at 560px, so two per row on a desktop and one on a
    laptop); charts whose category labels are long - the funnel, reviewer emails, city names - carry
    `.chart-card--wide` and span the full row instead of truncating. `:host` is capped at 1440px:
    unconstrained, a five-column table spreads its columns metres apart on a 1900px screen.
  - In tables here every column but the first is right-aligned and `nowrap`, with the label column
    absorbing the leftover width - numbers are only comparable when they line up.
  - **Bar charts size themselves from their data.** Horizontal charts (funnel, reviewers, cities)
    take a height of `rows * 38 + 96` clamped to 190-460px, and bar thickness drops to 26% at one
    or two categories - with a single gateway or a single city a fixed height and a 60% bar render
    one slab across the whole card, which is exactly what early real data looks like.
  - **Live-verified in a browser** by the user - the first ops screen that has been. The Mongo query
    bug noted in matrimonial-api's CLAUDE.md came out of that same run, which is worth remembering:
    mocked repositories cannot catch Spring Data query derivation, and `ng build` cannot catch a
    class that resolves to no styles.
