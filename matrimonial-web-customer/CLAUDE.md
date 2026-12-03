# CLAUDE.md — Matrimonial Platform Web — Customer (Angular)

## Project
- **App name:** matrimonial-web-customer
- **Purpose:** Public-facing web client for end users, consuming `matrimonial-api`. No business logic here — this is a thin client over the API.
- **Audience:** customers (public signup). This is a SEPARATE app from `matrimonial-web-ops` (internal operations portal) — do not add any ops/admin screens, review queues, or approval actions here. If a feature involves reviewing/approving another user's profile or platform configuration, it belongs in `matrimonial-web-ops`, not this app.
- **MVP scope:** registration/login (email/password + Google), TOTP enrollment (optional), push notification opt-in, profile creation & edit, search/filter, match suggestions list, interest send/accept/decline, messaging (post-accept only), privacy settings screen.
- **Explicitly out of scope for MVP1:** payments/premium UI, document verification UI, video calling, any profile-review/approval UI (ops-only).
- **Note on profile visibility:** newly created profiles are `PENDING_REVIEW` server-side until an ops user approves them. The UI should communicate this state clearly to the user (e.g. "Your profile is under review") rather than assuming instant visibility.

> **CURRENT STATE - read this first; it supersedes the template notes below where they disagree.**
> - A standalone app with its own sign-in (not a federated remote of Rider_Web). Built on the same stack and look as Rider_Web
>   and `rou-shared-lib` (theme, toast, dialogs, language switcher, common table/footer, page header, stat cards).
> - **Sign-in:** a one-time code to a mobile number or email (Rider_UAM `/identity/auth/{phone|email}/send-otp` and `verify-otp`,
>   user type CUSTOMER, header `X-Application-Code: PASUPU_KUMKUMA_MATRIMONY_APP`), then an authenticator code if the account has MFA. No passwords,
>   no privileges: every screen is open to a signed-in member, and what a member sees of someone else is decided by the API.
> - **API:** `environment.matrimonyApiUrl` (`<gateway>/v1/matrimony`, same paths as the Flutter app) through `core/services/api.service.ts`;
>   matrimonial-api has no response envelope. UAM is `environment.uamApiUrl`.
> - **Audit:** screens report under channel `CUSTOMER_APP` (platform `web`); keys are in `core/constants/screen-view.constants.ts`
>   or a route's `data.screenKey`.
> - **i18n:** every string under `customerApp.*` in `src/assets/i18n/{en,hi,ta,te,kn,ml,ar}.json`, all seven kept in step.
> - **Built so far:** foundation (auth, shell, theme, language, idle timeout, audit), Home, Profile (view, create/edit, photos), Search and
>   suggestions with other members' pages (favourite, block, report), Interests, Messages (thread polled every 8 s, attachments, delete for
>   everyone), Notifications (Rider_NMS in-app, bell), Favourites, Profile viewers, Referrals, Blocked members, Settings (verification,
>   phone verification, notification choices, sign out everywhere, deactivate, delete), Partner preferences, Success stories (wall, mine,
>   submit), Membership plans and payment history, Credits (Rider_WalletService: balance and history).
>   **Language:** a signed-in member's language choice is sent to `PUT /account/language` (Arabic has no API code and is not sent). **Not built:** buying credits (credit packs are discontinued
>   server-side; credits come from the wallet), real-time (STOMP).
> - **Payments:** `core/services/checkout.service.ts` finishes the gateway leg by the purchase's completion mode: nothing (development
>   gateway), Razorpay's checkout widget (script loaded on demand; CSP allows checkout.razorpay.com), or the gateway's own page in a new
>   tab (redirect / form post) after which the member confirms. The server always re-checks with the gateway on confirm.
>   The Flutter app (`matrimonial-flutter/lib/features/*`) is the reference for behaviour and endpoints.
> - **Branding:** the Pasupu Kumkuma logo (`src/assets/pasupu-kunkuma-logo.png`) via `src/assets/config/*/*.json`.

## Stack
- Angular 21 with NgModules per feature (`standalone: false`), zone.js change detection, Reactive Forms only.
- Styling: SCSS on the shared theme tokens (`--theme-hero-start`, `--button-accent-start`, `--workspace-panel`, ...); no hardcoded colours.
- HTTP: `ApiService` (matrimonial-api) and `AuthService` (UAM); the auth interceptor adds the token and correlation id and
  refreshes an expired token once.
- Run: `npm install --legacy-peer-deps` (rou-shared-lib comes from the packed `rou-shared-lib-0.0.1.tgz`), `npm start`
  (port 4300, development environment), `npx ng build --configuration realboom`, `npx ng test --watch=false`.

## Folder structure
```
src/app/
  core/            # auth service + guards + interceptor, session store, idle timeout, language, branding, audit
  layout/          # signed-in shell: sidebar, header, nav items
  auth/            # login (one-time code)
  shared/          # SharedModule and the shared workspace styles
  features/<area>/ # one NgModule per feature: component, service, models, constants, scss
```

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
- Payments and wallet-credit UI are a later phase; ask before starting them.
- Don't duplicate matching/scoring logic on the frontend — the API returns ranked results; the UI just displays them.

## Testing expectations
- Unit tests for feature services (API interaction, error handling).
- Component tests for key flows: registration form validation, search filter behavior, interest send/accept/decline UI states.
- E2E (if set up): registration → profile creation → search → send interest happy path.

## Notes / gotchas
- <fill in as they come up — e.g. API base URL per environment, CORS setup with matrimonial-api, photo upload flow/limits>
