<!-- gitnexus:start -->
# GitNexus — Code Intelligence

This project is indexed by GitNexus as **realboom-apps** (172314 symbols, 415732 relationships, 974 execution flows).

> Index stale? Run `node .gitnexus/run.cjs analyze --index-only` from the project root — it auto-selects an available runner. No `.gitnexus/run.cjs` yet? Bootstrap with `npx`, `bunx`, or `pnpm dlx` — e.g. `bunx gitnexus@latest analyze` (npm 11 npx crash; #1939).

## Always Do

- **MUST run impact before editing.** Use `impact({target: "symbolName", direction: "upstream"})` or `node .gitnexus/run.cjs impact "symbolName" --direction upstream --repo .`; report callers, processes, and risk. Never substitute grep for graph analysis.
- **MUST analyze graph changes before committing.** Use `detect_changes({scope: "all"})` (MCP) or `node .gitnexus/run.cjs detect-changes --scope all --repo .` (CLI fallback). `partial: true` or `truncated: true` is not a clean check — a zero means unseen, not unaffected; re-run it. For regression review: `detect_changes({scope: "compare", base_ref: "master"})` or `node .gitnexus/run.cjs detect-changes --scope compare --base-ref "master" --repo .`.
- MUST warn on HIGH/CRITICAL `risk` pre-edit; never use `riskSharedAxes` to waive a HIGH/CRITICAL `risk` warning. Compare File/symbol: MCP File omits axes; Graph-RAG expands File.
- **MUST treat `risk: UNKNOWN` as unresolved, not as low.** An empty caller set is not evidence the symbol is unused — it can also mean the callers are not resolvable by the index (plain-object property access, dynamic dispatch, cross-language calls). `impact` pairs `UNKNOWN` with a `riskNote` saying so. Confirm with a text search before treating the symbol as safe to change or delete; do not proceed on the strength of a zero.
- **MUST use `query({search_query: "concept"})` for concepts/flows, `context({name: "symbolName"})` for a named symbol, or `impact` for blast radius, on read-only callers, dependencies, imports, or execution flow.** Graph first; text search only for empty/`UNKNOWN`/literals.
- For security review, `explain({target: "fileOrSymbol"})` lists taint findings (source→sink flows; needs `analyze --pdg`).

## Never Do

- NEVER edit a function, class, or method before MCP/CLI impact analysis.
- NEVER ignore HIGH or CRITICAL risk warnings from impact analysis, and never read `UNKNOWN` as an all-clear — it means the walk could not answer, which is the one verdict that requires confirming by other means.
- NEVER rename symbols with find-and-replace — use `rename` which understands the call graph.
- NEVER commit before MCP/CLI graph change analysis.

## Resources

| Resource | Use for |
| --- | --- |
| `gitnexus://repo/realboom-apps/context` | Codebase overview, check index freshness |
| `gitnexus://repo/realboom-apps/clusters` | All functional areas |
| `gitnexus://repo/realboom-apps/processes` | All execution flows |
| `gitnexus://repo/realboom-apps/process/{name}` | Step-by-step execution trace |

## CLI

| Task | Read this skill file |
| --- | --- |
| Understand architecture / "How does X work?" | `.claude/skills/gitnexus-exploring/SKILL.md` |
| Blast radius / "What breaks if I change X?" | `.claude/skills/gitnexus-impact-analysis/SKILL.md` |
| Trace bugs / "Why is X failing?" | `.claude/skills/gitnexus-debugging/SKILL.md` |
| Rename / extract / split / refactor | `.claude/skills/gitnexus-refactoring/SKILL.md` |
| Tools, resources, schema reference | `.claude/skills/gitnexus-guide/SKILL.md` |
| Index, status, clean, wiki CLI commands | `.claude/skills/gitnexus-cli/SKILL.md` |

<!-- gitnexus:end -->

## i18n — every new screen must be translated

Both `Rider_Web` and `Rider_AdminWeb` are being translated into 7 languages: `en`, `hi`, `ta`, `te`, `kn`, `ml`, `ar` (`@ngx-translate/core`, JSON files at `src/assets/i18n/{lang}.json` in each app). This is an ongoing, in-progress rollout — most screens are done, but not all. **Any new screen, component, or user-visible string added from here on must follow this pattern from the start**, not be retrofitted later:

- Template text: `{{ 'namespace.key' | translate }}` / `{{ 'namespace.key' | translate: { param } }}` — never a hardcoded string in a template.
- TS-side strings (toasts, validation messages, dialog titles passed to `AppDialogService`): `inject(TranslateService).instant('namespace.key')`.
- Add the new key to **all 7** language JSON files in the same app, not just `en.json` — a missing key in one language falls back silently, so parity matters. Pick a namespace scoped to the feature (e.g. `payments.*`, `accessManagement.roles.*`) and check the existing JSON first for a key you can reuse instead of duplicating (shared/common strings live under `common.*` or `shared.*`).
- In `Rider_AdminWeb` specifically: prefix keys so they can never collide with a same-named `Rider_Web` key if the two ever get merged at the federation boundary (the existing convention there is e.g. `auth.login.*`, not a bare `login.*`).
- Translation quality for the 6 non-English languages should be a careful, context-aware best effort — not English copy-pasted into other languages' slots. Flag to the user that AI-written translations need a native-speaker review before production; that caveat doesn't excuse skipping the translation itself.
- Enum/status/type codes that go to or come from the backend stay untranslated; show a translated *label* through a key map (kept in the screen's `*.constants.ts` as translation keys) and fall back to the raw code when no key exists. Never translate API data, currency codes or placeholder examples.
- In `Rider_AdminWeb`, use screen-scoped `admin*` top-level namespaces (`adminFinance.*`, `adminUsers.*`, `adminShared.*` for shared words like Cancel/OK) so keys can't collide with `Rider_Web` at the federation boundary.
- A new screen is not done until: no hardcoded user-visible text remains in its `.html`/`.ts` (including `title`, `placeholder`, `aria-label`, toasts, dialogs, validation messages), all 7 JSON files contain the same key set, and every `{{param}}` matches across languages.
- Don't touch per-deployment branding strings (`BrandingService`/`environment.configFile`-sourced appName/tagline/poweredBy/logo) — that's a separate, already-built customization system, not part of this i18n rollout.

## Privileges — every new endpoint, screen and action must be mapped

Access is privilege-based end to end: the gateway enforces every API call from `privilege.json`, and the web apps use the same privileges to decide which screens and individual actions to show. The UI is only a hint (never rely on hiding something for security), but it must match the gateway, so a new piece of work is not done until all of the following are in place.

**New or changed backend endpoint**
- Add it to `privilege.json` in **both** `Rider_ApiGateway/src/main/resources` and `Rider_UAM/src/main/resources`. The two copies must stay byte-identical: check with `cmp` after editing.
- Use the next free `privilegeId` (ids are unique and never reused), an `UPPER_SNAKE` name that describes the action, the `service` slug of the owning service, and the `apipath` in backend form (e.g. `/api/v1/admin/customers/{customerId}/block`).
- The `operation` must match the HTTP method: CREATE = POST, READ or LIST = GET, UPDATE = PUT/PATCH, DELETE = DELETE. If a path is in the catalog but no entry matches the method, the gateway lets the request through unprotected. `docs/PRIVILEGE_CATALOG_AUDIT.md` lists the endpoints that already have this problem; don't add more.
- Every `operation` is either **View** or **Manage** in the role builder (Access management → Roles), so choose it by what the call does, not by habit:
  | Operation | Role builder level | Use it for |
  |---|---|---|
  | `READ`, `LIST` | View | calls that only look (GET): one record, a list, a search that is a GET |
  | `CREATE`, `UPDATE`, `DELETE` | Manage | calls that change something (POST, PUT/PATCH, DELETE) |
  | `MANAGE` | Manage | one entry covering a whole path with a wildcard; use sparingly, a specific entry always wins over it |
  A role with only View must never be able to create, change or delete: so a privilege whose name ends in `_LIST` or `_READ` is READ or LIST, and one ending in `_CREATE`, `_UPDATE`, `_DELETE` or `_MANAGE` has exactly that operation. Name a new privilege so its last word says what it does. A POST that only reads is still CREATE (the gateway matches the operation to the HTTP method), so name it for what it does, e.g. `..._QUERY`, not `..._LIST`. `PrivilegeCatalogConventionsTest` in Rider_UAM enforces this, with a closed list of old exceptions that must not grow.
- Do not put a self-service endpoint under a path covered by a wildcard MANAGE entry (for example `/api/v1/uam/users/**`), or every caller needs that privilege. Self-service identity endpoints live under `/api/v1/uam/identity/**`, which is not in the catalog (authenticated only).
- New privileges are **not granted to any role** except SUPER_ADMIN. Tell the user which roles need them; until they are granted, other staff cannot use the feature.
- Adding catalog entries changes who may do what: confirm them with the user before adding, and list them in the hand-over.

**New screen (Rider_Web or Rider_AdminWeb)**
- Give its menu item (`Rider_Web/src/app/layout/nav-items.constants.ts`) and its route (`canActivate: [permissionGuard]`, `data: { permission: '<key>' }`) a screen permission key such as `view_customers`. A screen with no key is open to everyone who is signed in.
- Map the key to the privilege codes that unlock it (any one is enough) in `ROU_PERMISSION_PRIVILEGES`, in the shared library (`Rider-angular-common/projects/rou-shared-lib/src/lib/privilege/rou-privilege-map.ts`). Every code must exist in `privilege.json`.
- Do not add fixed role names anywhere: screen access is decided only by privileges, which UAM roles are granted dynamically.
- The screen opens when the user holds a privilege for its main read or list call.

**Every action on a screen**
- Each button, row action, menu item, tab or column that calls a privileged endpoint is wrapped in `*rouHasPrivilege="'<PRIVILEGE_CODE>'"` (or an array: any one code is enough), using the code of the endpoint it calls. In TypeScript use `RouPrivilegeAccessService.can(...)`. A user who may view a screen but not change anything there must see no change actions.
- Don't invent codes: use the exact `name` from `privilege.json`.
- Add or update a spec for any screen logic that depends on `can(...)`.

**Shared web code lives in `rou-shared-lib`, not in each app**
- Anything both web apps need (privilege map and directive, toast and notification services, confirm/prompt dialog, Material module, document upload, theme) belongs in `Rider-angular-common/projects/rou-shared-lib`, with the `Rou` prefix. Do not copy it into Rider_Web and Rider_AdminWeb. An app may keep a one-line alias (`export { RouXService as XService } from 'rou-shared-lib'`) so existing imports keep working.
- The library has no translation dependency: text an app must translate is passed in (an `@Input`, or a provider such as `ROU_APP_DIALOG_TEXTS` in each app's `SharedModule`).
- After changing the library run `Rider-angular-common/build.sh` (builds, packs and copies `rou-shared-lib-0.0.1.tgz` into both apps), then `npm install` in each app. The packed file is not committed; if the lock-file hash for `rou-shared-lib` is stale npm silently reuses the old cached copy, so update the `integrity` of `node_modules/rou-shared-lib` in each `package-lock.json` too.

**Session idle timeout**
- Rider_Web signs users out after inactivity (`IdleTimeoutService`, warning dialog then sign-out). Rider_AdminWeb runs inside Rider_Web as a federated remote (same page, same storage), so it is covered; don't add a second idle timer.

## Organizations (multi-tenancy) — read before touching users, roles, org structure or any per-organization data

One platform serves several organizations; the default one has code `DEFAULT` (id `default`). The rules below are in force, so new work must follow them:

- **The session's organization is the `tenantId` claim of the access token.** Sign-in and refresh choose it from the `X-Organization-Code` header, and only from an organization the account is an ACTIVE member of (a SUPER_ADMIN may open any active one). Services take the organization from the token (`TenantContext`, `CallerContext.tenant()`), never from a request body, and never fall back to `default` for a signed-in caller.
- **Users and organizations are separate things.** A user is one login account; a *membership* (`tenant_memberships`) links it to an organization with a status (ACTIVE, SUSPENDED, REMOVED). One account may belong to several organizations. Anything that lists "people of this organization" (for example the org builder's person picker) lists active members, not all users. A login created from an organization's structure is added as a member of it.
- **Applications are linked to an organization** (`tenant_applications`); `railcab.uam.tenancy.enforce-subscriptions` makes the token's applications follow those subscriptions (off by default).
- **Per-organization data carries `tenant_id` and every query filters on it.** Org structure (departments, ladders, positions, drafts, imports, role rules, employees) already does. A new table or endpoint holding organization data must do the same, and ships with a test proving organization A's data is invisible to organization B (see `OrgStructureServiceTest`, `TenantMembershipServiceTest`, `UamRoleServiceTenantTest`).
- **Roles belong to an organization.** A role an organization's admin creates gets that organization's id; only a SUPER_ADMIN making a system role creates a shared one (no organization). Lists show shared roles plus the session organization's own; an organization admin cannot edit or delete a shared role, and cannot give a user a role owned by another organization. Role codes stay unique across the platform.
- **Screens show whose data it is:** the header organization switcher (`OrganizationContextService`) and the organization name on the org builder, chart and import screens. Switching refreshes the session with the other organization and reloads.

## Role builder: View and Manage — keeps the privilege catalogue and the role screen in step

- The role form (Rider_Web → Access management → Roles) shows a plain-language picker (`role-access/` in `access-management`) over the permission catalogue: **areas** (Access management, Matrimony, Train ...), **features** (the permission name without its action word) and a None / View / Manage choice per feature, with the technical codes behind an Advanced switch. What it stores is still the flat list of permission names.
- An area comes from the first segment of the permission's API path (`/api/v1/<segment>/...`), mapped in `ROLE_ACCESS_AREA_BY_SEGMENT` (`role-access.constants.ts`). **When a service adds a new path segment, add it to that map and its area name in all 7 language files**, otherwise its permissions are listed under "Other".
- Feature text comes from the catalogue's own `description`, so write each privilege's description as a short sentence about what it allows ("Allows viewing a user's details"). View = READ and LIST; Manage = View plus CREATE, UPDATE, DELETE and MANAGE (see the operation rules under Privileges).
- Access is decided only by privileges. Do not add fixed role names (no `ROLE_*` lists, no `hasRole`) to the web apps or the backend: what a role may do is whatever privileges UAM grants it.

## Code coverage — mandatory for every web app and backend service

Unit-test coverage is a delivery requirement, not a nice-to-have. **Target 90% or more; the floor is 70%** — a change that leaves an app or service below 70% is not done.

- **Scope:** every Angular app (Rider_Web, Rider_AdminWeb, realboom-wallet-web, matrimonial-web-ops, matrimonial-web-customer, realboom-reports-web, rou-shared-lib) and every Gradle service (all `Rider_*` services and `matrimonial-api`). Flutter apps follow the same targets once their coverage tooling is set up.
- **What is measured:** lines and statements, branches, and functions. Each must be at least 70% (target 90%). New and changed code must be covered at 90% or more even when the overall figure is already high; never lower the existing figure.
- **Commands** (one word, no spaces):
  - Angular: `npm run test:coverage` in the app folder (`scripts/test-coverage.mjs` sets the heap and worker count). Report: `coverage/index.html`.
  - Backend: `./gradlew clean coverage` in the service folder (tests, then JaCoCo). Report: `build/reports/jacoco/test/html/index.html`; XML for CI: `build/reports/jacoco/test/jacocoTestReport.xml`.
- **Quality, not just numbers:** tests assert behaviour (outputs, state, calls made, errors raised), including failure paths, privilege checks (`can(...)`, `*rouHasPrivilege`), tenant isolation and translations. No tests written only to execute lines, no empty assertions, no `@Disabled`/`xit` to dodge a failure.
- **Allowed exclusions** (list them in the app's coverage config, never exclude silently): generated code, DTO/record-only classes with no logic, `main`/bootstrap and pure wiring configuration, route tables, and environment files. Business logic, services, guards, interceptors, helpers, mappers and adapters are never excluded.
- **Enforcement:** coverage thresholds live in the build config (Vitest `coverage.thresholds`, JaCoCo `jacocoTestCoverageVerification`) at the current floor and are ratcheted up as coverage grows, never down. A pull request states the coverage before and after for what it touched.
- **Gaps:** if 70% is genuinely out of reach for a piece of code (for example it needs a real device or a live third-party), say so in the hand-over with the reason and the manual check that covers it.

## UI screen tests — every new screen needs a test case

Every screen of Rider_Web, of the portals mounted in it (admin, wallet, reports, matrimony ops) and of the matrimony customer web app is a test case of its own in `realboom-qa` (see `realboom-qa/README.md`, "One test case per screen", and `docs/QA_DASHBOARD_DESIGN.md`).

- A new screen is not done until it has a line in `realboom-qa/qa-ui/src/test/resources/data/screens-<app>.csv` (next free `ROU_<APP>_<number>`, never reused or renumbered; screen key = the screen's audit key, `area.screen`, same as its `*_SCREEN_KEY` constant) and the generated feature is refreshed with `node realboom-qa/scripts/gen-screen-features.mjs`.
- `node --test realboom-qa/scripts/*.test.mjs` fails when a sidebar screen has no test case or a generated feature is out of date.
- Tags follow the suite's vocabulary (`@riderweb`, an area tag such as `@uam`/`@wallet`, `@screen-<key>`, `@regression`, `@readonly`); never invent a second id scheme.

## Merging, deploying and operating

- **Merging branches that both touched `privilege.json`:** ids are never reused, so after a merge check for duplicate ids and names, keep the ids that were already released, give the newcomers fresh ids above the highest one, then run `PrivilegeCatalogConventionsTest` and `cmp` the two copies. Never accept "ours" or "theirs" for the whole file, and look for definitions silently dropped by a merge (it happened to the wallet client in the Flutter app).
- **Every service that registers with Eureka** sets `eureka.instance.lease-renewal-interval-in-seconds=5`, `eureka.instance.lease-expiration-duration-in-seconds=15`, `eureka.client.registry-fetch-interval-seconds=5` and `server.shutdown=graceful`, so a deploy leaves and joins the registry within seconds. The registry runs with self-preservation off and fast eviction. The gateway retries a failed GET twice on another instance (never a write). Copy these settings into any new service.
- **Deploy order:** registry first, then UAM, Rider_FranchiseService, gateway, NMS and the matrimony API together, then the web apps. UAM's first start runs the default-organization setup and membership backfill, so give it time. Rider_FranchiseService must be up before anyone signs in: UAM asks it for the `franchiseIds` token claim and fails the sign-in when it cannot answer (`UAM_FRANCHISE_SERVICE_ENABLED=false` switches this off for setups without franchises). It calls UAM and NMS only when a request needs them, so it can start in any order after the registry. Its data was copied out of UAM with `Rider_FranchiseService/ops/migrate-from-uam.sql`; the old UAM franchise tables stay until that copy is verified. New privileges are granted to nobody but SUPER_ADMIN until an admin grants them to a role.
- `scripts/seed_org_test_users.sh` creates test users through the UAM APIs and adds them to an organization; run it only against a test environment.

## Angular best practices for new screens

This codebase is inconsistent about a few standard Angular practices today (constants/config defined inline in component files rather than extracted, mixed typing rigor, etc.) — don't copy that inconsistency into new work. For anything you build from here on:

- **Constants and config objects belong in their own file**, not as a module-level `const` sitting above a `@Component`/`@Injectable` in the same file. If a component needs a config array/object (dropdown options, a field-definition list, a lookup table, default/fallback values), put it in a sibling `<name>.constants.ts` (or `.config.ts`) file and import it — don't define it inline in the component/service file itself, even for a single small array.
- **Avoid `any`.** Type API responses, form models, and service method signatures properly (an interface in `shared/models/` if it's reused, a local interface/type if it's component-specific). Reach for `unknown` + narrowing over `any` when a type genuinely isn't known yet.
- **Unsubscribe from long-lived subscriptions.** Anything subscribing to `Router.events`, a service's `BehaviorSubject`/`Observable`, or similar outside a one-shot HTTP call needs cleanup in `ngOnDestroy` (a `Subscription[]` collected and unsubscribed, `takeUntil(this.destroy$)`, or the `async` pipe in the template instead of manual `.subscribe()` where that fits).
- **Keep business logic in services, not components.** API calls and data transformation belong in a service; component classes should mostly orchestrate state for their own template.
- This is a retrofit concern as well as a going-forward one: when you're already editing a file for an unrelated reason and it clearly violates one of the above in a way that's cheap to fix in passing, fix it. Don't go out of your way to refactor unrelated existing code outside the task at hand without the user asking for that specific cleanup.

## Audit and communication logs — every new screen and API must be traceable

The platform keeps one central audit trail of who accessed which screen/API, plus delivery logs for outbound communication (NMS notifications) and payment-gateway traffic. All are viewed in a single AdminWeb screen filterable by user, role, feature/module, screen, API, outcome and date. New work must feed it from the start, not retrofit it later:

- **Every new screen, in every client** (Rider_Web, Rider_AdminWeb, and the Flutter Rider_CustomerApp and Rider_DriverApp) has a stable screen key (a constant in its `*.constants.ts` for Angular, or the route-name constants file for Flutter, e.g. `payments.refunds`) and reports a screen-view event to the audit service when it opens. Keys are not translated and not renamed once released (they are queryable history). In the Flutter apps this is done once in the router observer (go_router) rather than per screen, so a new route only needs its named-route constant; events are batched and sent in the background, dropped silently when offline, and must never block navigation or leak into the UI. Customer and driver users appear in the audit screen under their own role (customer, driver) just like staff.
- **Every new backend endpoint** must be in `privilege.json` (so the gateway knows its feature/privilege id) and is audited automatically at the gateway with user id, role(s), privilege id, method, path, status and correlation id. Don't add a second, ad-hoc audit mechanism in a service for plain access logging; services only add domain audit events for business actions (approve, refund, config change) with before/after where relevant.
- **Audit records keep request/response headers and bodies**, because investigations need them, but only after redaction: credentials and secrets (Authorization, cookies, service tokens, API keys, passwords, OTPs, PINs, refresh/access tokens, card numbers/CVV, signatures) are replaced with `***` before storage, phone/email are masked, bodies are size-capped (default 16 KB, flagged as truncated), and binary/multipart bodies and the login/OTP/password/payment-card endpoints store only content type and size. Payloads live in a separate store with the same retention and are readable only with their own privilege. Don't add a new endpoint that carries secrets in a place the redaction rules can't see (e.g. a secret in a URL path or query string — put it in the body).
- **Anything that sends a notification** (via NMS) must pass an origin (source service, event/template code, triggering user or entity id, correlation id) so each message can be traced origin to destination across its attempts, channel and failure reason. **Anything that calls a payment gateway** must record the call outcome, gateway reference and failure reason against the payment.
- A new screen is not done until it appears in the audit screen's filters (screen key and feature registered) and its API calls show up there under the right privilege.

## Java / Spring Boot best practices for new and touched backend code

Apply these to every new class, and fix them in passing when you are already editing a file that breaks one cheaply (don't mass-refactor unrelated code).

**Clean architecture (dependency rule: source code dependencies point inward only)**
- Within each feature package, keep four layers, inner to outer:
  1. `domain` — entities, value objects, domain services, domain exceptions and the repository/gateway **ports** (interfaces). Plain Java only: no Spring, JPA, Mongo, Jackson, Lombok-on-entities-with-framework-annotations beyond what the persistence split requires, no HTTP types.
  2. `application` — use cases / application services that orchestrate the domain through ports; transaction boundaries live here; they take and return application DTOs/commands, never web or persistence types.
  3. `adapter.in` (web controllers, Kafka consumers, schedulers) and `adapter.out` (Mongo/JPA adapters, WebClient clients, outbox publishers) — these implement or call the ports and do all mapping to/from external shapes (request/response DTOs, documents, entities).
  4. `config` / bootstrap — wiring only (beans, properties, security chains).
- Dependencies point inward: adapters → application → domain. The domain never imports from `application`, `adapter` or `config`; the application never imports an adapter class or a persistence/web type; a controller never touches a repository or a client directly, only a use case. Cross-feature calls go through the other feature's published application interface (or an event), not into its adapters or domain internals.
- Keep persistence models (`*Entity`, `*Document`) in the adapter layer and map them to domain objects there; keep web DTOs in the inbound adapter. Rider_UAM, Rider_TrainService, Rider_ConfigService and Rider_AuditService are the reference layouts; bring older services toward it only when you are already restructuring a feature, not as a drive-by.

**Constants and configuration values (own file, never inline)**
- Constants live in their own files, never as `static final` fields or magic strings/numbers scattered through a class: one `<Feature>Constants` final class (private constructor) per feature in its own package for fixed values (header names, event/topic names, status codes as strings, default limits, regexes, error codes/messages keys), and enums for closed sets (status, type, channel) instead of string constants. Constants used by more than one feature go in a `shared`/`common` constants file; never duplicate the same literal in two places.
- Values that differ per environment, tenant or brand are not constants: they come from `@ConfigurationProperties` (with defaults and validation) or the config service. A constant is only for something that never changes at runtime.
- Constants respect the layers: domain constants live in `domain`, wire/HTTP constants (header names, paths, media types) live with the adapter that uses them, and nothing inner imports an outer layer's constants. Don't put constants in an interface, and don't reference another class's constants through inheritance.
- A class may keep a private `static final` only for a genuinely local implementation detail (a logger, a compiled `Pattern` used once); anything with a business meaning moves to the constants file.

**Structure and design**
- Package by feature, with ports/adapters (controller → use case → repository port → Mongo/JPA adapter), as in Rider_UAM. Controllers stay thin: parse, validate, delegate, map the response. No business logic and no repository access in controllers; no `@Transactional` on controllers.
- Never expose persistence entities/documents through the API. Use request/response DTOs (prefer `record`s: immutable, no boilerplate) and map explicitly. Don't use Lombok `@Data` on entities (equals/hashCode on mutable or lazy fields).
- Constructor injection only (`final` fields, `@RequiredArgsConstructor` or an explicit constructor). No `@Autowired` on fields. Exception: one constructor needing `@Autowired` when a class has several.
- Depend on interfaces (ports) at boundaries so adapters and tests can be swapped; keep classes small and single-purpose.
- Configuration through `@ConfigurationProperties` records/classes with validation, not scattered `@Value` strings. Constants and defaults live in their own `*Constants`/properties types, not inline magic strings/numbers.

**Helper methods (own class, never scattered private statics)**
- Reusable helper logic (parsing/reading values, building query parameters, resolving the caller/tenant, formatting, mapping utilities) goes in a dedicated, named helper class (`final`, private constructor, static methods, or a stateless component when it needs injection), not as `private static` methods copied into each controller, service or adapter. Name it for what it does (`PayloadReader`, `SqlParams`, `CallerContext`), not `Utils`/`Helper`.
- Place it in the layer that uses it and respect the dependency rule: domain-neutral helpers in `domain`, SQL/Mongo/HTTP-shape helpers in the `adapter` that needs them, request-context helpers in `adapter.in`. A helper used by more than one feature goes in `shared`/`common`; never duplicate the same helper in two features.
- A private method stays inside its class only when it is a genuinely single-use step of that class's own flow (e.g. a one-off DTO mapping method in the adapter that owns the DTO). When you are already editing a class that has a reusable private helper, move it out in passing.
- Helpers are pure and unit-tested; they hold no business rules (those belong in domain/use cases) and no mutable state. The same applies to Angular: shared pure functions go in a `*.helpers.ts`/`*.utils.ts` file, not as private methods repeated across components.

**Errors and validation**
- Validate at the edge (`@Valid` + Bean Validation on DTOs) and return the standard `CommonResponseObject` error envelope through a single `@RestControllerAdvice`; never leak stack traces, SQL or internal class names.
- Throw specific, typed exceptions; don't catch `Exception`/`Throwable` unless you're at a boundary (scheduler loop, async handler, request advice) and you log with context and either rethrow or deliberately degrade. No empty catch blocks, no `printStackTrace`/`System.out`.
- Don't use `Optional.get()` without a presence check; use `orElseThrow(...)` with a meaningful exception, and don't return `null` collections (return empty).

**Persistence and data**
- Use optimistic locking (`@Version`) on mutable aggregates; make money/ledger changes transactional, idempotent and keyed. Keep transactions short and never hold one open across an HTTP call.
- Paginate every list endpoint with a capped page size and a stable sort; no unbounded `findAll()` on growing tables. Add indexes for every filter/sort field you query on, and a Flyway migration (never edit an applied migration) with Mongo/JPA parity where the service is dual-persistence.
- Use `BigDecimal` (with explicit scale/rounding) for money, `Instant`/`Duration` (UTC, injected `Clock`) for time. Never `double` for money, never `new Date()`/`LocalDateTime.now()` in business logic (inject a `Clock` so tests are deterministic).

**Security**
- Authorization is privilege-based (gateway catalog + service token for internal endpoints); no `hasRole`/`@PreAuthorize`. Never trust identity from the request body; take it from the token. No secrets, tokens or default credentials in source or committed properties (fail fast at startup if a required secret is missing). Don't log secrets or full personal data; mask phone/email.
- Compare secrets/tokens in constant time; hash OTPs and passwords; limit attempts.

**Concurrency, performance and resilience**
- Virtual threads enabled (`spring.threads.virtual.enabled=true`); no unbounded thread pools or queues; bound every executor, cache and in-memory buffer. Scheduled jobs must be safe on multiple instances (ShedLock / DB lease) and idempotent.
- Outbound calls follow the service-to-service rule below. Don't call `Thread.sleep` in request paths; no blocking calls inside reactive chains outside the resilient-client helper.
- Avoid N+1 queries and per-item remote calls in loops; batch them.

**Logging, observability, API docs**
- SLF4J with parameterised messages (`log.info("x {}", id)`), correct levels, and the correlation id in the log pattern. No logging inside tight loops. Expose health/metrics through Actuator.
- Public classes and non-trivial methods get Javadoc (what and why, not a restatement of the name); controllers carry OpenAPI annotations so Swagger stays accurate.

**Testing and build quality**
- Every new service/feature ships with unit tests plus a slice or integration test for its controller and persistence adapter (both Mongo and Postgres modes where dual); tests are deterministic (no real network, no sleeps; inject `Clock`), and cover failure paths (downstream down, validation, concurrency/duplicates) not just the happy path.
- Keep the build green with `./gradlew test` before handing work over; no `@Disabled` without a ticket reason; don't commit generated `build/` output or logs.

## Service-to-service calls

Calls from one Rider service to another use `WebClient` through the shared `Rider_ResilientClient` library (composite build, `ResilientCaller`), never a bare `WebClient`/`RestTemplate`: explicit timeouts, circuit breaker, bulkhead, and retry with exponential backoff and jitter. Only retry calls that are idempotent (GETs, or writes carrying an idempotency key); never retry a non-idempotent write. A downstream outage must surface as `DownstreamUnavailableException` (503 or an explicit degraded path), never as an empty result. Must-not-lose messages go through a database outbox, best-effort ones are fire-and-forget, and the correlation id is forwarded on every call.

## Service boundaries — read before adding a service, an endpoint or a cross-service call

Every service owns specific data and does specific work; the map is in `docs/SERVICE_BOUNDARIES.md` (read its section 2 and 3 first, and add a row there for any new service). A new service or feature must follow these rules from the start:

- **One owner per fact.** If the data already has an owner (the "Who writes what" table), add the endpoint there; do not copy the data into a new service or keep a second balance, profile, role list or audit trail. Reports, screens and one more field on an existing record are not reasons for a new service. A new service is justified only when it owns a fact nobody owns.
- **No shared databases.** A service connects only to its own database or schema. Never query, join or migrate another service's tables, even in the same Postgres server.
- **UAM owns identity.** Logins, roles, tenants and memberships, application access, the token and `privilege.json` belong to UAM. A new service asks UAM through a UAM internal endpoint (service token); it never creates logins or roles on its own and never trusts a user id, role or tenant from a request body. Every sign-in goes through UAM, which builds the whole token; when the token needs a fact another service owns, UAM asks that service, and any other service that needs more detail asks the owner.
- **Money has one writer.** Balances and the ledger change only in `Rider_WalletService`; gateway traffic only in `Rider_PaymentService`. Others request a posting with an idempotency key; they never keep a balance.
- **Cross-cutting duties go to their owner.** Notifications through NMS (with an origin), documents through DMS, audit events to `Rider_AuditService` (no second audit query API in any service), search through `Rider_SearchAPI` (no Elasticsearch in other services).
- **No call cycles.** If A calls B on a request path, B must not call A. Use an event, or move the shared piece to a third service. State who calls the new service and whom it calls in its README, and check the result for cycles.
- **Internal endpoints are internal.** `/internal/**` accepts only the service token, is blocked at the gateway for external callers, and its tenant comes from the caller's token or a required, validated header, never a silent default. Do not hang a self-service call under an internal path.
- **Every service's README** states what it owns, what it does not own, the API it serves, whom it calls, its datastore and the deploy order it needs.
- **Before handing over a new service**: a row in `docs/SERVICE_BOUNDARIES.md`, the gateway route and privileges, Flyway migrations, tenant filter and tests, Eureka and graceful-shutdown settings, the Jenkins pipelines, and a note on which other service must be up first. If a rule above cannot be met, say so and get the owner's decision before building.
