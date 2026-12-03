# `Rider_IMSWeb` Code Review & Security Analysis Report

**Target:** `Rider_IMSWeb` (`railcab-ims`, Angular `21.2`, Native Federation v4 remote)  
**Scope Inspected:** `package.json`, `package-lock.json`, `angular.json`, `federation.config.mjs`, `tsconfig*.json`, `src/environments/*`, `src/index.html`, and all Angular modules/components/dialogs/services/guards/interceptors under `src/app/`, cross-checked against `Rider_IMS` backend APIs and repository standards (`CLAUDE.md`, `angular-app-testcoverage.md`).

---

## 1. Executive Summary

`Rider_IMSWeb` implements the Inventory Management UI (`dashboard`, `items`, `locations`, `ledger`, `receiving`, `transfers`) exposed as a Native Federation remote (`./InventoryRoutes`). While templates are clean of raw DOM injection sinks (`innerHTML` / `bypassSecurityTrust*`), the app currently has **broken build scripts, missing access-control/privilege enforcement, hardcoded cleartext HTTP production URLs, invisible federated toast notifications, multiple backend state-machine mismatches, pervasive TypeScript `any` usage, and 0% unit test coverage**.

| Category | Key Findings | Risk Level |
|---|---|---|
| **OWASP / Security** | No route/UI privilege guards (`permissionGuard`, `*rouHasPrivilege` absent); unused broken `authGuard`; cleartext `http://35.154.15.238:9008` in `environment.ts` bypassing gateway; unencoded URL path interpolation; `localStorage` token + external fonts without SRI/CSP | **Critical** |
| **Bugs & Runtime** | `prestart`/`prebuild` (`sync-theme`) fails (missing `../shared/theme-web`); missing `src/assets` & inverted `anyComponentStyle` budget; federated toasts silently dropped; 7 Item/Receipt/Transfer state-machine mismatches; cycle crash risk in `buildHierarchy`; `[value]` stringifies page `limit`; idempotency key regenerated on retry | **High** |
| **SAST** | Client-side URL path traversal/injection via unescaped `${id}`; non-secure-context `crypto.randomUUID()` crash over HTTP; unsubscribed `valueChanges` & leaked `setTimeout` timers | **High** |
| **SCA & Federation** | Missing `rou-shared-lib`, `@ngx-translate/core`, lint, coverage (`test:coverage`), and audit scripts; `strictVersion: true` federation drift risk; unused `zone.js` in zoneless app; redundant `@angular-devkit/build-angular` | **High** |
| **SOLID & Maintainability** | Fat components calling `ApiService` directly (no feature services); 41 `any` usages; duplicated `getErrorMessage`/pagination/badge helpers; inline constants; 0 `*.spec.ts` files; hardcoded English strings (no i18n) | **High** |

---

## 2. Bugs & Runtime Issues

1. **Broken `prestart` / `prebuild` Build Hooks (`package.json`) — High**
   - [`package.json:6-8`](../package.json#L6-L8) executes `node ../shared/theme-web/sync-theme.js src/app/shared/theme-shared`, but `../shared` does not exist. `npm start` and `npm run build` fail immediately before invoking `ng serve` / `ng build`.
   - **Fix:** Remove the stale `sync-theme` hooks or migrate theme sharing to `rou-shared-lib`.

2. **Missing `src/assets` & Inverted Style Budget (`angular.json`) — High**
   - [`angular.json:72-76`](../angular.json#L72-L76) configures an asset copy from `src/assets`, which does not exist on disk.
   - [`angular.json:97-100`](../angular.json#L97-L100) sets `anyComponentStyle` `maximumWarning: "250kB"` and `maximumError: "150kB"` (error threshold lower than warning threshold).
   - **Fix:** Add `src/assets` (for i18n JSONs) or remove the entry, and set sensible budgets (e.g., warning `8kB`, error `16kB`).

3. **Federated Toast Notifications Silently Dropped — High**
   - [`app.html:2`](../src/app/app.html#L2) mounts `<app-toast-host>`, which is **not** bootstrapped when `Rider_Web` loads `./InventoryRoutes` ([`inventory-remote-routes.ts`](../src/app/inventory-remote-routes.ts)). Feature components inject local `NotificationService` -> local `ToastService` (`src/app/shared/services/toast-service.ts:13-28`) instead of `RouNotificationService` from `rou-shared-lib`. All toasts push into an unsubscribed `BehaviorSubject` and never display in federated mode.

4. **Backend State-Machine & Validation Mismatches — High**
   - **Item reinstate** (`src/app/items/item-detail-dialog/item-detail-dialog.ts:194-196`): allows `RESTRICTED || DISCONTINUED`, while `Rider_IMS` `ItemService.reinstate` only allows `DISCONTINUED`.
   - **Item obsolete** (`item-detail-dialog.ts:198-200`): allows `ACTIVE || RESTRICTED || DISCONTINUED`, while `ItemService.obsolete` only allows `DISCONTINUED`.
   - **Item discontinue** (`item-detail-dialog.ts:190-192,129`): hides Discontinue for `RESTRICTED` items (allowed on backend) and hardcodes `override: false`, making it impossible to discontinue items with stock (`FR-ITM-013`).
   - **Item edit** (`src/app/items/items.html:108`): enables Edit on `OBSOLETE` items, which `ItemService.update` rejects.
   - **Item completeness gate** (`src/app/items/item-form-dialog/item-form-dialog.ts:57-59`): `categoryId` and `shelfLifeDays` lack required validators even though `Item.gateFieldErrors()` blocks `submit` when missing.
   - **Receipt reverse** (`src/app/receiving/receipt-detail/receipt-detail.ts:129-131`): enables Reverse in `IN_PROGRESS`, whereas `ReceiptService.reverseReceipt` only permits `PUTAWAY_PENDING` / `CLOSED`.
   - **Transfer cancel** (`src/app/transfers/transfer-detail/transfer-detail.ts:117-119`): enables Cancel in `IN_TRANSIT` / `RECEIVED`, whereas `TransferService.cancelTransfer` only permits `DRAFT` / `RELEASED`.

5. **Unsafe Template Access & Nullable Type Mismatches — Medium**
   - `models.ts:42,88,96,268,341` types `Location.temperatureBand` and `*.audit` as non-null despite nullable backend fields (`TRANSIT` locations have `temperatureBand == null`, JPA `AuditInfo` may be `null`). Templates `item-detail-dialog.html:156-174` and `transfer-detail.html:268-286` dereference `.audit.createdBy` without `?.`.

6. **Infinite Recursion Risk in `Locations.buildHierarchy` — Medium**
   - `src/app/locations/locations.ts:320-360` (`depthOf` / `visit`) traverses `parentId` recursively without a visited set; any cycle in location data throws `RangeError: Maximum call stack size exceeded`.

7. **Pagination `limit` Bound as `string` Instead of `number` — Medium**
   - `items.html:125-126` and `ledger.html:119-120` use `[value]="s"` instead of `[ngValue]="s"` on `<select [(ngModel)]="limit">`, coercing `limit` to a `string` on selection.

8. **Concurrency, Retry, Validation & Lifecycle Bugs — Medium**
   - **Idempotency key regenerated on retry:** `PostMovementDialog.submit` (`src/app/ledger/post-movement-dialog/post-movement-dialog.ts:93`) generates a new `Idempotency-Key` on every click instead of reusing one per form submission attempt, risking duplicate postings on network retry.
   - **In-flight request races:** `ReceiptDetail` (`receipt-detail.ts:110-131,267-275`) does not cross-disable `Add Line` / `releaseQuarantine` vs `Post`/`Close`/`Reverse`; `Locations.createLegalEntity` (`locations.ts:257-289`) has no submit lock; `Items.fetchItems`, `Ledger.fetchBalances`, and `Locations.fetchLocations` do not use `switchMap` to cancel stale responses.
   - **Snapshot route params:** `ReceiptDetail.ngOnInit` and `TransferDetail.ngOnInit` read `route.snapshot.paramMap` instead of subscribing to `paramMap`.
   - **Whitespace, numeric, and UTC date bugs:** `ItemFormDialog`/`LocationFormDialog` allow whitespace-only inputs; `AppDialog.submit()` (`src/app/shared/dialogs/app-dialog/app-dialog.ts:76`) returns untrimmed values; `PostMovementDialog.validate()` and `ReceiptDetail.validateAddLine()` allow negative `unitCost`; `TransferDetail.validateDespatchForm()` allows `fxRate <= 0`; `today()` uses `new Date().toISOString().slice(0, 10)` (UTC date rather than local date).
   - **Memory/timer leaks & initialization:** `ItemFormDialog.ngOnInit` subscribes to `perishable.valueChanges` without unsubscribe; `ToastService.add` does not store/clear `setTimeout` handles; `ThemeService` is never initialized in `App`.

---

## 3. OWASP & SAST Analysis

| Category / CWE | Observed Findings | Location | Remediation |
|---|---|---|---|
| **OWASP A01: Broken Access Control (CWE-284 / CWE-862)** | • **Zero route or UI privilege gating:** Neither [`inventory-remote-routes.ts`](../src/app/inventory-remote-routes.ts#L8-L16) nor `app-routing-module.ts` configures `permissionGuard` / `authGuard`, and no buttons/actions use `*rouHasPrivilege` or `RouPrivilegeAccessService.can(...)` (`CLAUDE.md` requirement).<br>• **Dead/flawed `authGuard`:** [`auth.guard.ts`](../src/app/shared/guards/auth.guard.ts#L9-L16) is unused, checks only `Boolean(localStorage.getItem('access_token'))` (no JWT expiry/claim validation), and redirects to `/dashboard` (infinite loop if attached to `/dashboard`).<br>• **Missing screen-view audit keys** (`*_SCREEN_KEY` per `CLAUDE.md`). | `inventory-remote-routes.ts`, `auth.guard.ts`, all feature HTML/TS | Adopt `rou-shared-lib` (`permissionGuard`, `*rouHasPrivilege`), align route/action codes with `privilege.json`, fix/remove broken standalone `authGuard`, and register screen keys. |
| **OWASP A02 / A05: Cleartext Transport & Misconfiguration (CWE-319)** | • **Hardcoded HTTP raw IP in production config:** [`environment.ts:6`](../src/environments/environment.ts#L6) sets `imsApiUrl: 'http://35.154.15.238:9008/api/ims'`. Transmits Bearer JWTs in cleartext, triggers Mixed Content blocking under HTTPS hosts, bypasses `Rider_ApiGateway` privilege/audit enforcement, and conflicts with `Rider_IMS` `CorsConfig` (`localhost:4200,4202`).<br>• **Non-secure-context `crypto.randomUUID()`:** [`api-service.ts:48`](../src/app/shared/services/api-service.ts#L48) throws `TypeError` if run on non-localhost HTTP. | `src/environments/environment.ts`, `api-service.ts` | Point `imsApiUrl` to the HTTPS API Gateway path (`/api/ims` or gateway origin); add fallback UUID v4 generator if needed. |
| **SAST / CWE-22 / CWE-918: Client-Side URL Path Injection** | User-supplied IDs (`openByIdValue`, dialog inputs, route `:id`) are interpolated into URL paths without `encodeURIComponent(...)` or format validation. | `receiving.ts:120`, `transfers.ts:134`, `receipt-detail.ts`, `transfer-detail.ts`, `item-detail-dialog.ts`, `item-form-dialog.ts`, `locations.ts:221`, `ledger.ts:189` | Validate ID pattern and wrap all dynamic path segments in `encodeURIComponent(...)`. |
| **OWASP A03 / A08: XSS & External Asset Integrity (CWE-79 / CWE-353)** | • **XSS check:** No `innerHTML`, `outerHTML`, `bypassSecurityTrust*`, `eval`, or unsafe `document.write` sinks found.<br>• **Token storage & SRI:** [`auth-interceptor.ts:15`](../src/app/shared/interceptors/auth-interceptor.ts#L15) reads `localStorage.getItem('access_token')`; `src/index.html:11-18` loads external Google Fonts stylesheets without SRI or CSP headers. | `auth-interceptor.ts`, `src/index.html` | Ensure strict CSP headers on host/nginx, consider memory/BFF session handling, and self-host or add SRI for external fonts. |

---

## 4. SCA (Software Composition Analysis) & Federation Hygiene

Inspected [`package.json`](../package.json), `package-lock.json`, [`angular.json`](../angular.json), and [`federation.config.mjs`](../federation.config.mjs):

1. **Missing Platform Shared & i18n Packages (`CLAUDE.md` compliance):**
   - `rou-shared-lib` (`file:rou-shared-lib-0.0.1.tgz`), `@ngx-translate/core`, and `@ngx-translate/http-loader` are absent from `package.json`. Shared UI/privilege/toast/dialog code was copied locally into `src/app/shared/` instead of consuming `rou-shared-lib`.
2. **Missing Coverage, Linting & Audit Tooling:**
   - No `test:coverage` script or `@vitest/coverage-v8` (`CLAUDE.md` mandates `npm run test:coverage` with 70% floor / 90% target).
   - No ESLint / `@angular-eslint` configuration or `npm audit` CI gate in `package.json`.
3. **Native Federation `strictVersion: true` Drift Risk:**
   - [`federation.config.mjs:10-25`](../federation.config.mjs#L10-L25) configures `shareAll({ singleton: true, strictVersion: true, requiredVersion: 'auto' })`. `package.json` uses caret ranges (`^21.2.0` -> `21.2.20`, `@angular/material` `21.2.14`, `@angular-architects/native-federation-v4` `21.2.10`), which can fail at runtime if the host (`Rider_Web`) resolves a different minor/patch version.
4. **Unused / Redundant Dependencies:**
   - `zone.js` (`^0.16.2`) is in runtime `dependencies` (and shared via `shareAll`) even though `app-module.ts:27` uses `provideZonelessChangeDetection()` and `angular.json` omits `zone.js` polyfills.
   - Both `@angular-devkit/build-angular` and `@angular/build` are listed in `devDependencies`.

---

## 5. SOLID Principles, Code Smells & Maintainability

| Principle / Area | Findings | Recommendation |
|---|---|---|
| **S — Single Responsibility** | Every page/dialog (`items.ts`, `locations.ts`, `ledger.ts`, `receiving.ts`, `receipt-detail.ts`, `transfers.ts`, `transfer-detail.ts`, `dashboard.ts`) directly constructs HTTP URLs, executes API calls, handles `HttpErrorResponse` parsing, formats statuses, and drives UI state. `getErrorMessage()` is copy-pasted across 10+ files. | Extract feature services (`ItemsService`, `LocationsService`, `LedgerService`, `ReceivingService`, `TransfersService`) and shared `*.helpers.ts` utilities for `ProblemDetail` parsing, `shortId`, and status badge mapping. |
| **O — Open / Closed** | Status badge/pill mapping and action-gating logic are duplicated inline across list pages and detail components instead of centralized constant/config maps. | Move status maps, page size options, and state rules into `*.constants.ts` / `*.helpers.ts`. |
| **L — Liskov / Type Safety** | **41 occurrences of TypeScript `any`** across [`api-service.ts`](../src/app/shared/services/api-service.ts#L18-L38), `item-detail-dialog.ts`, `transfer-detail.ts`, `location-form-dialog.ts`, `items.ts`, `ledger.ts`, `receiving.ts`, `transfers.ts`, `dashboard.ts` bypass compile-time contracts. | Replace all `any` with typed request/response interfaces, `HttpErrorResponse` / `unknown`, and typed query parameter records. |
| **I — Interface Segregation** | `SharedModule` imports/exports all 33 Angular Material modules via `material-module.ts` plus `FormsModule`/`ReactiveFormsModule`/`CommonModule` into every feature module. | Import only the Material modules each feature needs (or use `RouMaterialModule` / standalone imports) to reduce chunk size. |
| **D — Dependency Inversion** | Components depend directly on concrete HTTP URL paths via `ApiService` rather than feature service abstractions; local `ToastService`/`AppDialogService` replace `rou-shared-lib` tokens. | Inject domain-level feature services and `rou-shared-lib` services (`RouNotificationService`, `RouAppDialogService`, `RouPrivilegeAccessService`). |
| **Testing & i18n Gaps** | **0 `*.spec.ts` files** exist (`0%` coverage vs `CLAUDE.md` 70% floor / 90% target). All UI strings, toasts, and validation messages are hardcoded in English with no `@ngx-translate/core` or 7-language JSON files. Dead code: `auth.guard.ts`, `pending-changes.guard.ts`, `Dashboard.retryAll()`. | Add Vitest specs + `test:coverage` threshold enforcement, wire `@ngx-translate/core` across all 7 locales, and delete dead guards/methods. |

---

## 6. Prioritized Action Plan

1. **P0 — Immediate Blockers & Security**
   - Fix `package.json` (`sync-theme` hook) and `angular.json` (`src/assets`, `anyComponentStyle` budget).
   - Replace `environment.ts` raw HTTP IP (`http://35.154.15.238:9008/api/ims`) with HTTPS API Gateway routing.
   - Integrate `rou-shared-lib`: replace local toast/dialog/material services (fixing silent federated toasts), add `permissionGuard` + `*rouHasPrivilege` + screen audit keys to all routes/actions, and fix/remove `authGuard`.
   - Wrap all interpolated URL path IDs in `encodeURIComponent(...)`.
2. **P1 — Correctness & Backend Alignment**
   - Align `ItemDetailDialog`, `Items`, `ItemFormDialog`, `ReceiptDetail`, and `TransferDetail` state transitions and validators with `Rider_IMS` backend rules.
   - Fix `PostMovementDialog` idempotency key reuse on retry, `ReceiptDetail` / `Locations` action locking, `switchMap` cancellation, `[ngValue]` pagination binding, `Locations.buildHierarchy` cycle guard, local-date `today()`, and `models.ts` nullability + `?.` template guards.
3. **P2 — Maintainability, SCA/SAST & Test Coverage**
   - Extract feature API services & shared helpers, eliminate all 41 `any` usages, move inline constants to `*.constants.ts`, clean up `zone.js` / `@angular-devkit/build-angular`, and migrate UI strings to `@ngx-translate/core`.
   - Add ESLint (`@angular-eslint`), `npm audit` CI gate, `vitest` + `@vitest/coverage-v8` (`test:coverage`), and unit tests achieving >= 70% (target 90%) coverage across all modules.
