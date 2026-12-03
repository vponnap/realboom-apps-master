# realboom-wallet-web

The RealBoom Wallet web portal, for **agents and administrators only**. It is a standalone Angular app, not a federated remote inside Rider_Web. It signs users in against Rider_UAM itself and talks to [Rider_WalletService](../Rider_WalletService) through the API gateway (`/api/v1/wallet/**`). Customers don't use it; the customer apps show wallet history themselves.

- Design: [`docs/WALLET_LEDGER_SERVICE_DESIGN.md`](../docs/WALLET_LEDGER_SERVICE_DESIGN.md) §12
- API contract: [`docs/WALLET_API_CONTRACT.md`](../docs/WALLET_API_CONTRACT.md)

## Who can sign in

- Sign-in is UAM username and password, plus an authenticator code when MFA is on.
- After sign-in the app loads the user's privileges (`GET /api/v1/uam/identity/me/privileges`). It lets the user in only if they can open at least one wallet screen:
  - an agent key: `view_agent_wallet`, `load_agent_wallet`, `view_agent_customers`, `view_agent_earnings`;
  - or a `view_wallet_*` admin key from rou-shared-lib's `ROU_PERMISSION_PRIVILEGES`.
- If privileges can't be loaded, the role fallback (`ROU_PERMISSION_ROLES`) decides.
- Anyone else is refused, and their token is discarded **locally only**. UAM logout revokes all of a user's sessions, so calling it here would also sign a customer out of their mobile app.
- A user who must change their password is told to do it in the main RealBoom portal.
- The user lands on the first screen they can open, admin screens first: `src/app/core/constants/wallet-access.constants.ts` → `LANDING_SCREENS`.

Every screen is guarded by `permissionGuard` and every action by `*rouHasPrivilege`. These are UI hints only; the gateway enforces privileges 850–880 on every call. Until UAM grants those privileges to the AGENT/ASSOCIATE and staff roles, only SUPER_ADMIN can use the portal.

## Screens

| Area | Route | Permission key | Audit screen key |
|---|---|---|---|
| Agent | `/agent` | `view_agent_wallet` | `agent_wallet.overview` |
| | `/agent/load` | `load_agent_wallet` | `agent_wallet.load` |
| | `/agent/transactions` | `view_agent_wallet` | `agent_wallet.transactions` |
| | `/agent/customers` | `view_agent_customers` | `agent_wallet.customers` |
| | `/agent/earnings` | `view_agent_earnings` | `agent_wallet.earnings` |
| Admin | `/admin` | `view_wallet_overview` | `admin.wallet` |
| | `/admin/users[/:userId]`, `/admin/agents[/:userId]` | `view_wallet_users`, `view_wallet_agents` | `admin.wallet.users`, `admin.wallet.agents` |
| | `/admin/journals[/:journalId]` | `view_wallet_journals` | `admin.wallet.journals` |
| | `/admin/system-accounts` | `view_wallet_overview` | `admin.wallet.system-accounts` |
| | `/admin/agent-links`, `/admin/apps` | `view_wallet_agent_links`, `view_wallet_apps` | `admin.wallet.agent-links`, `.apps` |
| | `/admin/reports`, `/admin/reconciliation` | `view_wallet_reports`, `view_wallet_reconciliation` | `admin.wallet.reports`, `.reconciliation` |

## Platform pieces this app provides itself

It doesn't run inside the Rider_Web shell, so it carries its own versions of what the shell normally provides. They are ported from Rider_Web and live under `src/app/core/`:

- auth service and interceptor (single-flight token refresh; adds `X-Correlation-Id` to every gateway call);
- privilege service and guards;
- idle sign-out (570 s idle plus a 30 s warning);
- screen-view audit reporting, with audit channel **`WALLET_WEB`** (added to Rider_AuditService and to the AdminWeb audit filters);
- language service (7 languages, Arabic right-to-left);
- branding (`src/assets/config/*`).

These copies are candidates to move into rou-shared-lib, so Rider_Web and this app share one implementation.

## Run, build, test

Node 20.19+ is required (Angular 21).

```bash
npm install --legacy-peer-deps      # rou-shared-lib comes from the packed rou-shared-lib-0.0.1.tgz (git-ignored)
npm start                           # http://localhost:4300 (development environment: gateway http://localhost:8999)
npx ng build --configuration realboom   # realboom | adityarailcab | development | production
npx ng test --watch=false
```

- After rebuilding rou-shared-lib, copy the new tgz here, reinstall, and update the lib's `integrity` in `package-lock.json` (same rule as Rider_Web).
- Unit tests use the `build:test` configuration, which has **no zone.js polyfill**, the same way Rider_Web's tests effectively run. With zone.js loaded, the test bundler wraps specs in lazy-init functions, and Vitest's transform then leaves imported constants in class-field initialisers undefined. Components must therefore notify change detection themselves (signals, async pipe or `markForCheck`) rather than rely on zone.js.

## Deploy

- `Dockerfile`: build with Node 22 and `ARG PROFILE=realboom`, then serve with nginx.
- `nginx.conf`: SPA fallback; `index.html` is never cached.
- `security-headers.conf`: a strict CSP (`script-src 'self'`). Production builds turn off critical-CSS inlining because its `onload` handler would be blocked. Add each deployment's gateway origin to `connect-src`.
- **The gateway must allow this app's origin.** `http://localhost:4300` is in the default `railcab.gateway.cors.allowed-origins`. Add the production origin to the gateway's `CORS_ORIGINS`.
