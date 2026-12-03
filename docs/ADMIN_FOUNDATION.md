# Admin screens: foundations (batch 0) and conventions

Applies to `Rider_AdminWeb` (and the sidebar in `Rider_Web`). Source spec: `docs/ADMIN_SCREENS_SPEC.md`. Where this
file and the spec differ, this file wins (the config service is now routed; the audit module set the conventions).

## What exists

| Area | Where |
|---|---|
| Service URLs | `environments/environment*.ts`: `trainApiUrl`, `workflowApiUrl`, `configApiUrl` (prefix `/api/rider/<svc>`, NOT under `apiUrl`, so a 401 from them never triggers the AdminAPI auto-logout). Per-resource bases in `shared/constants/service-urls.constants.ts` (`TRAIN_ADMIN_URL`, `CHANGE_REQUESTS_URL`, `CONFIG_SETTINGS_URL`, ...). |
| HTTP client | `shared/services/envelope-http.service.ts` (`EnvelopeHttpService`); pure helpers in `shared/utils/envelope.util.ts`; types in `shared/models/api-envelopes.models.ts`. |
| Error text | `shared/services/api-error.service.ts` (`ApiErrorService`); keys `adminShared.errors.*`. |
| Confirm dialogs | `shared/services/confirm-dialog.service.ts` (`ConfirmDialogService`, takes translation keys). |
| Shared UI | `shared/ui/shared-ui-module.ts` (`SharedUiModule`): `app-status-badge`, `app-data-pager`, `app-side-drawer`, `app-key-value-list`, `app-loading-state`, `app-empty-state`, `app-error-state`, `app-screen-placeholder`. |
| Download helper | `shared/utils/download.util.ts` (`saveBlob`, `filenameFromContentDisposition`) and `EnvelopeHttpService.download()`. |
| Routes | `admin-feature-routes.ts` (`ADMIN_FEATURE_ROUTES`) is spread into BOTH `app-routing-module.ts` and `remote-entry/admin-remote-entry-module.ts`. |
| Screen keys | `shared/constants/screen-keys.ts`: `ADMIN_SUB_SCREEN_KEYS`. |
| Stub modules | `train-admin/<screen>/`, `change-requests/`, `config-settings/<screen>/` (placeholders, replace in place). |
| i18n merge | `scripts/merge-i18n-fragments.mjs`, fragments in `i18n-fragments/`. |
| Sidebar | `Rider_Web/src/app/layout/sidebar/sidebar.ts` + `nav.sections.adminTrain/adminSystem` and `nav.items.*` in Rider_Web's 7 JSON files. |

## i18n fragments (how to add keys)

1. Write `i18n-fragments/<name>.<lang>.json` for all 7 languages (`en hi ta te kn ml ar`). Each file is an object
   whose top-level keys are `admin*` namespaces, e.g. `{ "adminTrainBookings": { "title": "Bookings" } }`.
2. `node scripts/merge-i18n-fragments.mjs` (from `Rider_AdminWeb/`). `--dry-run` validates only, `--check` validates
   the seven JSON files, `--keep` keeps fragments, `--overwrite` allows replacing an existing different value.
3. The script takes a lock (`i18n-fragments/.merge.lock`, mkdir-based, waits up to 60 s), rejects non-`admin*`
   namespaces, key-set differences between languages, and `{{param}}` differences against English, merges the valid
   sets (existing key order kept, new keys appended alphabetically), deletes merged fragments, and exits 1 listing every
   problem. An incomplete set (fewer than 7 files) is skipped and left in place. Never edit `src/assets/i18n/*.json`
   by hand in parallel work.
4. Tests of the script: `node --test scripts/merge-i18n-fragments.test.mjs`.

## Conventions for screen agents

**Folder per screen.** Work only inside your folder (`train-admin/bookings/`, `config-settings/banners/`,
`change-requests/`). Files: `<folder>-module.ts`, `<folder>-routing-module.ts`, `<folder>.ts/.html/.scss`,
`<folder>.constants.ts`, `<folder>.models.ts`, `<folder>.service.ts` (+ `.spec.ts`). Component class
`TrainAdmin<Folder>` (train), `Config<Folder>` (config). Do not edit the parent routing modules,
`admin-feature-routes.ts`, `shared/*`, the app routing modules or other screens' folders; ask for a shared change
instead (the foundation owner makes it).

**Module template** (the stub already has it): `imports: [SharedModule, SharedUiModule, <Screen>RoutingModule]`,
`declarations: [<Screen>, ...]`. Replace the `ScreenPlaceholder` route with your component; keep the route path
`''`. The screen key and permission are on the parent route (already set); sub-routes you add (detail, history) set
their own `data: { screenKey: ADMIN_SUB_SCREEN_KEYS.<reserved> }`.

**Service pattern** (logic out of the component):
```ts
@Injectable({ providedIn: 'root' })
export class TrainAdminBookingsService {
  private readonly api = inject(EnvelopeHttpService);
  list(page: number, size: number, f: BookingFilter) {
    return this.api.getPage<TrainBookingItem>('train', `${TRAIN_ADMIN_URL}/bookings`, page, size, { status: f.status, query: f.query });
  }
  exportCsv(f: BookingFilter) { return this.api.download(`${TRAIN_ADMIN_URL}/bookings/export`, 'bookings.csv', { ... }); }
  syncRefund(id: number) { return this.api.post<RefundResult>('train', `${TRAIN_ADMIN_URL}/refunds/${id}/sync`); }
}
```
- `kind` is `'train' | 'config' | 'workflow'`. Train/Config writes are wrapped as `{ requestObject }` automatically
  (`{ wrap: false }` to opt out); Workflow bodies are plain. A POST/PUT with no body sends no body.
- Pages: pass the ONE-BASED UI page; the client sends the right base (Train/Config one-based `page`+`pageSize`,
  Workflow zero-based `page`+`size`) and returns `PageView { items, total, page (1-based), pageSize, totalPages }`.
  Train list extras (e.g. `statusCounts`) are not in `PageView`; use `get()` and read the raw object if you need them.
- Errors are thrown as `UnwrappedError { message, errorCode?, status, fieldErrors? }`, also for `success:false`
  answered with HTTP 200. In the component: `error: (e) => this.errors.notify(e, 'adminTrainX.loadError')` or
  `this.errors.messageFor(e)` into an `<app-error-state>`; `fieldErrorsFor(e)` for form fields.
- Confirmations: `ConfirmDialogService.confirm({ titleKey, messageKey, params, variant:'danger', confirmKey })`,
  `confirmWithReason(...)`. Toasts: `NotificationService` with `TranslateService.instant(...)`.
- Unsubscribe: `takeUntil(this.destroy$)` / `async` pipe; stop polling in `ngOnDestroy`. No `any`.
- Status badges: map code -> tone in the screen's constants (`StatusTone`), label via a translation key map that falls
  back to the raw code.

**Permissions.** Client-side hints only (gateway privileges enforce). Keys: `view_train_ops`, `manage_train_refunds`,
`manage_train_config`, `review_changes`, `manage_content` (+ existing `system_config`). Use
`AuthService.canAccess(key)` to hide action buttons (e.g. refund actions need `manage_train_refunds`).

**Screen keys.** Every route has one in `ADMIN_SUB_SCREEN_KEYS` (all planned screens already registered; reserved
detail/history keys exist). A new key = one line in the block of your feature, then use it on the route.

**Gateway client URLs** (verified in `RouteConfig` `PrefixEntry` + controller mappings): the canonical form is
`{gateway}/api/v1/<service>/<feature>`, e.g. `/api/v1/ride/rides/history`, `/api/v1/customer/customers/{id}`,
`/api/v1/workflow/change-requests`, `/api/v1/config/banners`, `/api/v1/train/admin/bookings`, `/api/v1/location/drivers/live`,
`/api/v1/pricing/geo-zones`, `/api/v1/dispatch/drivers`, `/api/v1/onboarding/onboarding/{type}/...`, `/api/v1/audit/events`,
`/api/v1/payment/payments/...`. For workflow, config, location, train, pricing and audit the service name is optional
in the repeat (`/api/v1/workflow/workflow/change-requests` works too). The older `/api/rider/<svc>/...` and
`/api/v1/rider/<svc>/...` forms are still accepted. WebSockets: `/api/v1/ride/ws` (STOMP) and `/api/v1/ride/ws-signal/{rideId}`.
Gateway privileges: rider-train 579-639, rider-workflow 640-646 (change requests), rider-config 647-672. There is NO
gateway privilege for a PNR lookup endpoint (spec gap G6/G7 still open) and none for Train booking cancel-on-behalf.

## Token compatibility (G22): findings

- AdminAPI no longer issues tokens: `JwtTokenService` there only VERIFIES UAM tokens with the platform secret
  (`jwt.secret`, env `JWT_SECRET`), and there is no auth controller in AdminAPI. `app.security.jwt-secret` is a
  fallback only. The gateway has no route for `POST /api/v1/auth/login` (only a stale privilege row 142
  `ADMIN_AUTH_LOGIN`, service `admin`). AdminWeb's standalone `AuthService.login` posts exactly there
  (`${apiUrl}/auth/login`), so the standalone login is probably dead (not exercised against a live gateway).
- Federated under Rider_Web the token is the UAM token (`iss=railcab-uam`, claims `sub`, `role`, `roles`). Gateway
  (`railcab.gateway.auth.jwt-secret`), UAM (`railcab.uam.auth.jwt-secret`), AdminAPI, Train, Config and Workflow all
  resolve their HMAC secret from the same `JWT_SECRET`/vault `jwt-secret`, so the token IS accepted in any
  deployment where that variable is identical across services. Local dev defaults differ per service (Train, Config,
  AdminAPI have different dev fallbacks; Workflow has an empty one), so locally set `JWT_SECRET` for all.
- Train/Config only read `sub`, `roles`/`role` and perform no role checks; Workflow reads `role`, `roles`, `username`.
- Options: (A, recommended) point the standalone AdminWeb login at UAM (`/api/uam/identity/auth/login`, as Rider_Web
  does) and store the UAM token; (B) support AdminWeb only as the federated remote; (C) leave it (standalone login
  fails regardless of the new services).
