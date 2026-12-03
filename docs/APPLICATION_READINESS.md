# Application readiness: contract and design

Purpose: tell an ops user, per application and per organization, which configuration steps are done, which are missing and
what to do next, before the application fails in production. Rider_UAM combines the answers of the services; Rider_Web shows
them (Applications list, Readiness tab, and the guided "Application setup" card and alerts on the Today screen).

## Applications and support apps

- **Business applications** (the Rider_UAM application catalogue, final): `PASUPU_KUMKUMA_MATRIMONY_APP`, `BESTRIDE_RIDER_APP`,
  `FOOD_DELIVER_APP`, `ECOMMERCE_APP`, `CENTRALISED_WALLET_APP`. Created from Access management > Applications, per organization.
- **Default support apps** (fixed list in code, always available to every organization, never created from the screen):
  `UAM`, `DMS`, `NMS`, `REPORTS`. Every business application's readiness automatically includes the support-app steps.

## Who decides what

- A **service** reports FACTS only, for one application and one organization: a list of checks with a status. It never decides
  severity, phase, order or wording.
- **Rider_UAM** owns the *readiness profile* of each application (which check ids apply, in what phase and order, what each
  needs first, and whether a failure BLOCKs go-live or only WARNs). The profile is one list in code (one place to edit).
- **Rider_Web** translates the message keys (7 languages) and builds the screens.

## Service endpoint (one per service)

`GET <service internal base>/readiness?applicationCode=<CODE>&tenantId=<ORG ID>`

- Internal only: service token (`X-Rider-Service-Token`, role SERVICE) like the service's other internal endpoints; NOT exposed
  to users, NOT routed publicly by the gateway. The organization comes from the `tenantId` parameter (a trusted internal caller),
  and every query uses it: organization A's data is never counted for organization B.
- Never throws for a missing configuration: a missing thing is `FAIL`. A check that could not be evaluated (a dependency
  down, a timeout) is `UNKNOWN` for that check only. The endpoint answers within ~2 s and is read-only.
- Standard envelope, `responseObject`:

```json
{
  "service": "wallet",
  "applicationCode": "PASUPU_KUMKUMA_MATRIMONY_APP",
  "tenantId": "<organization id>",
  "evaluatedAt": "2026-10-26T10:15:30Z",
  "checks": [
    {
      "id": "WALLET_APP_REGISTERED",
      "status": "PASS",
      "messageKey": "readiness.wallet.appRegistered.pass",
      "params": {"displayName": "Matrimony"},
      "fixPath": "/wallet/admin/treasury?application=PASUPU_KUMKUMA_MATRIMONY_APP"
    }
  ]
}
```

- `status`: `PASS` | `FAIL` | `WARN` | `UNKNOWN` | `NOT_APPLICABLE` (the application does not use this service).
- `id`: stable UPPER_SNAKE, prefixed by the service (`WALLET_`, `REPORTS_`, `ONBOARDING_`, `DMS_`, `NMS_`, `UAM_`). Ids are never
  renamed once released (the profile and alerts refer to them).
- `messageKey`: `readiness.<service>.<camelCaseCheck>.<status lower case>`; Rider_Web owns the texts. `params`: string values
  only, no personal data, no secrets.
- `fixPath`: the Rider_Web route that fixes it, with `?application=<CODE>` so the screen opens scoped (absent for PASS and
  NOT_APPLICABLE).
- No severity, phase or order here.

## Switched off for now / removed

- **The setup checklist screens are gone from Rider_Web.** The Readiness page of an application (summary cards, progress, next
  step, checklist with Required/Recommended toggles and Fix buttons), the readiness column and badge on the Applications list
  and the Today "Application setup" card were removed. The owner team picker (organization builder link included) and the
  "Application access" section (grants for roles and users) were removed from the screen too. What stays in Rider_Web: the
  **go-live blocked dialog** (a refused go-live is explained, a SUPER_ADMIN can override with a reason) and the **go-live
  governance page** `/access-management/applications/:code/access` (last override and alert times), opened from the
  Applications list (row action, needs `APPLICATION_READINESS_GOVERNANCE_READ`; route permission `view_applications`).
- **The go-live guard is ON by default** (`railcab.uam.readiness.governance.guard-enabled`, env `UAM_READINESS_GUARD_ENABLED`; set
  it to `false` only as an emergency switch), and so is the scheduled re-check (`recheck-enabled`). A required step that fails
  refuses the switch-on with a typed 409 `GO_LIVE_BLOCKED`, audited and alerted. Alerts go to every SUPER_ADMIN with an email
  and, if the organization's link has one, to its owner team; an empty owner team just means super admins only. Required
  steps that remain: the application is active and linked to the organization, plus the wallet, onboarding, DMS and NMS
  steps of each application's profile.
- **Reports (switched off, product decision "for now").** None of the six `REPORTS_*` checks is part of any application's
  profile, so there is no `REPORTS_REACHABLE` connectivity step, Reports is not one of an application's remote sources and
  the go-live review no longer waits for it. The ids and templates stay defined: to switch them back on, delete the id from
  `ReadinessProfiles.SWITCHED_OFF`. `SWITCHED_OFF` (and the other constants `ReadinessProfiles.SEVERITIES` reads) must stay
  declared above `SEVERITIES`, or class loading fails with an `ExceptionInInitializerError` (a regression test covers it).
- **Removed entirely: `UAM_OWNER_TEAM_SET`, `UAM_ROLE_HAS_ACCESS`, `UAM_USER_HAS_ACCESS`.** The initial setup only asks that the
  application is active and linked to the organization (both Required). The three ids, their facts and their Rider_Web
  message keys are gone. An old stored severity override for one of them is ignored when a profile is read and dropped on the
  next save; changing or resetting one now answers 404 `READINESS_STEP_NOT_FOUND`. The owner-team governance feature (owner
  team on the organization's link, alerts) is separate and stays.

## Check ids per service (first release)

| Service | Check ids |
|---|---|
| UAM (Rider_UAM, written by the combiner itself) | `UAM_APPLICATION_ACTIVE`, `UAM_APPLICATION_IN_ORGANIZATION` |
| Wallet | `WALLET_APP_REGISTERED`, `WALLET_APP_ENABLED`, `WALLET_APP_CAN_ISSUE`, `WALLET_APP_CAN_CONSUME`, `WALLET_TREASURY_CONFIGURED`, `WALLET_SYSTEM_ACCOUNTS_READY` |
| Reports | `REPORTS_SYSTEM_CONFIGURATION_EXISTS`, `REPORTS_CONNECTION_TESTED`, `REPORTS_FORMATS_CONFIGURED`, `REPORTS_CUSTOM_FIELDS_EXIST`, `REPORTS_TEMPLATE_EXISTS`, `REPORTS_CONFIGURATION_EXISTS` |
| Onboarding | `ONBOARDING_TYPE_ACTIVE`, `ONBOARDING_SCHEMA_PUBLISHED`, `ONBOARDING_REVIEW_PROCESS_AVAILABLE` |
| DMS | `DMS_DOCUMENT_TYPES_CONFIGURED` |
| NMS | `NMS_TEMPLATES_EXIST` |

A service may add more ids later; Rider_UAM's profile decides which ones count for which application.

## Rider_UAM combiner (stage 1b)

`GET /api/v1/uam/applications/{code}/readiness` and `GET /api/v1/uam/applications/readiness` (summary of all applications of
the session organization). It evaluates its own UAM checks, calls the services in parallel through Rider_ResilientClient
(`ResilientCaller`, 2-3 s timeouts, never retried more than once, a down service gives `UNKNOWN` for its checks, never `PASS`),
applies the profile (phase, order, needs, BLOCK/WARN) and returns the ordered guide with `status` (`READY`, `NEEDS_SETUP`,
`BLOCKED`, `UNKNOWN`), counts and a `nextStep`. Short cache with an explicit re-check.

## Phases of the guided path

1 Access, 2 Support apps (UAM access, DMS, NMS), 3 Business setup (wallet, reports, onboarding, plans/fare engine, in dependency
order), 4 Connectivity and tests, 5 Go-live review.

## Implementation notes (wallet and reports, first release)

Where the two services had to interpret or deviate from the contract above:

- **Endpoints.** Wallet: `GET /api/v1/wallet/internal/readiness` (existing internal chain: `X-Rider-Service-Token` or a
  role-SERVICE JWT). Reports: `GET /api/v1/reports/internal/readiness`. The reports service had no internal endpoints
  before; it now has an `InternalServiceAuthFilter` for `/api/v1/reports/internal/**` that accepts only
  `X-Rider-Service-Token` (property `railcab.reports.internal.service-token=${RIDER_INTERNAL_SERVICE_TOKEN:}`; empty = 401
  for everyone), the same approach as Rider_DMS. Neither path is in `privilege.json`.
- **Gateway.** The wallet route already refuses `/wallet/internal/**` with 404 (`InternalPathGuard`). The reports route
  (`/api/v1/reports/**`) does **not** yet: an outside caller reaching `/api/v1/reports/internal/readiness` through the
  gateway gets 401 from the service (no service token), but the gateway should refuse it like the wallet one. Follow-up in
  Rider_ApiGateway: add `InternalPathGuard.blockInternalPaths(...)` with `^/api/v\d+/reports/internal(/|$)` to the reports route.
- **Applications.** Only the five catalogue codes are evaluated; any other code is `NOT_APPLICABLE` for every check
  (message key suffix `not_applicable`). Blank or malformed `applicationCode`/`tenantId` is 400 in each service's own error
  envelope (wallet `VALIDATION_ERROR`, reports `INVALID_DATA`).
- **UNKNOWN** carries `params.reason` (`timeout`, `error`, `busy`, `interrupted`) and keeps its `fixPath`. The time
  budget is `railcab.wallet.readiness.time-budget` / `railcab.reports.readiness.time-budget` (default 2 s); facts are read
  in parallel on a bounded pool.
- **Wallet scoping.** `wallet_app` is platform-wide (it has no organization), so `WALLET_APP_REGISTERED/ENABLED/CAN_ISSUE/
  CAN_CONSUME` give the same answer for every organization. Commission rules count the organization's own rules plus
  shared rules (no organization), because postings apply shared rules to every organization; another organization's rules
  are never counted. Treasury and system accounts filter on `tenant_id`.
- **Wallet dependent checks.** When the app is not registered, every other wallet check is `FAIL` (they cannot pass).
- **`WALLET_SYSTEM_ACCOUNTS_READY`.** System accounts are created on the first posting and only need the `wallet_app` row.
  FAIL when the app is not registered or any existing system account of the app in the organization is FROZEN/CLOSED;
  PASS when all 7 per-app system accounts exist; otherwise PASS with `createdOnDemand=true` if the app is enabled, FAIL if
  it is disabled.
- **`WALLET_TREASURY_CONFIGURED`.** The wallet treasury is opt-in (no row = issuing is not limited); the check still reports
  FAIL when there is no row. Rider_UAM's profile should decide whether that BLOCKs or only WARNs.
- **`REPORTS_CONNECTION_TESTED`.** The persisted result is the system configuration's `databaseConnectionVerified` flag:
  the reports setup screen sets it when its connection test succeeds, resets it when the connection details change, and
  it is saved with the configuration. The test endpoint itself does not write it, so the check reflects the last saved
  configuration, not a fresh test.
- **Reports counts.** Custom fields = field definitions in the current (latest, non-deleted) set; templates = active,
  non-deleted, style or HTML; report configurations = reports in the product's non-deleted configuration. All queries
  run bound to the requested organization (`TenantContext`), in both Mongo and JPA modes.

## Later stages

Stage 2 (remaining services and connectivity checks) and stage 3 (go-live guard, override, owner team, alerts, scheduled
re-check) are implemented; see the implementation notes below.

## Implementation notes: Onboarding, DMS, NMS (where they deviate from the contract)

- **Rider_OnboardingService** `GET /api/v1/internal/readiness`. Auth follows the service's own internal prefix: a bearer JWT
  with role SERVICE (`JwtAuthFilter`); `X-Rider-Service-Token` is not accepted there. The envelope is the service's own
  `{status, data, message}`, so the report is under `data`, not `responseObject`. The gateway has no route for
  `/api/v1/internal/**`.
- Onboarding types and form versions are platform-wide (no organization column), so the onboarding checks give the same answer
  for every organization; `tenantId` is echoed only. `ONBOARDING_REVIEW_PROCESS_AVAILABLE` asks Rider_WorkflowService, for
  every process key of the active mapped types that require review (the type's own key, else `generic-review`, which is what a
  submission starts when the type names none), whether it exists: `PASS` (`processKeys`) when all do, `FAIL` (`missingKeys`)
  when one does not, `UNKNOWN` (`reason=WORKFLOW_UNAVAILABLE`, or `TIMEOUT`, plus `processKeys`) only when the workflow service
  cannot answer, never `PASS` on a guess; `NOT_APPLICABLE` (`reason=NO_REVIEWED_TYPE`) when no type requires review. The lookup is
  Workflow's internal `GET /api/v1/workflow/internal/process-definitions/exists?processKey=&tenantId=` (SERVICE JWT only, 403 for
  anyone else, gateway answers 404): true when a deployed, not suspended definition of the key is shared or owned by the
  organization, so another organization's definition never counts. Deploy Workflow before Onboarding; until then the check is
  `UNKNOWN`.
  `ONBOARDING_SCHEMA_PUBLISHED` is `FAIL` with `reason=NO_ACTIVE_TYPE` when no mapped type is active.
- **Rider_DMS** `GET /api/v1/dms/internal/readiness` (`X-Rider-Service-Token` or SERVICE JWT, gateway answers 404). Document
  types carry no application link, so `DMS_DOCUMENT_TYPES_CONFIGURED` counts the organization's active types for every
  business application (`scope=ORGANIZATION`).
- **Rider_NMS** `GET /api/v1/nms/internal/readiness` (`X-Rider-Service-Token` or SERVICE JWT; the `X-NMS-API-Key` is NOT
  accepted on `/api/v1/nms/internal/**`, because the gateway adds it to every request it forwards). The gateway still routes
  `/api/v1/nms/**` including `/internal`; the service refuses it without a service credential. A gateway `InternalPathGuard`
  for NMS like DMS and wallet have is a recommended follow-up. `NMS_TEMPLATES_EXIST` counts active templates the organization
  would send with (its own plus shared ones, never another organization's) whose event code starts with the application's
  prefix (matrimony `MATRIMONY_`, ride `BOOKING_`/`DRIVER_`/`RIDE_`, wallet `WALLET_`); food and e-commerce have no events yet
  and are evaluated organization-wide (`scope=ORGANIZATION`).
- DMS and NMS answer `NOT_APPLICABLE` for any code that is not one of the five business applications (support apps included).
  An `UNKNOWN` from a failure or the time budget carries `reason` = `EVALUATION_FAILED` or `TIMEOUT` and keeps its `fixPath`.
  Time budget: `onboarding.readiness.time-budget`, `railcab.dms.readiness.time-budget`, `nms.readiness.time-budget` (2 s).

## Implementation notes: stage 3 (go-live guard, override, owner team, alerts, re-check)

Backend is in Rider_UAM (`readiness` package, `organization.subscription`) and Rider_NMS (templates). Rider_Web builds the screens.

### Go-live guard

- **Where.** `TenantApplicationService` (the one place a link becomes ACTIVE): `update` when the status changes to ACTIVE
  (so `PUT /organizations/{tenantId}/applications/{code}` and the applications screen on/off switch are both covered) and
  `subscribe` when a CANCELLED subscription is turned back on. A brand-new link is **not** guarded, because nothing can be set
  up for an application before it is linked; the guard protects "switch on / switch back on".
- **Rule.** Refused while a BLOCK step is `FAIL` or `UNKNOWN`. WARN steps never block. `GO_LIVE_REVIEW` (derived) and
  `UAM_APPLICATION_IN_ORGANIZATION` ("the link is ACTIVE", which is what is being switched on) are not counted. The
  evaluation is fresh (cache bypassed) for the organization of the link.
- **Switch.** `railcab.uam.readiness.governance.guard-enabled` (default `true`; env `RAILCAB_UAM_READINESS_GOVERNANCE_GUARD_ENABLED`).
- **Refusal = HTTP 409**, `errorCode` `GO_LIVE_BLOCKED`:

```json
{
  "success": false,
  "message": "This application cannot go live while required setup steps are failing or unknown",
  "errorCode": "GO_LIVE_BLOCKED",
  "responseObject": {
    "applicationCode": "CENTRALISED_WALLET_APP",
    "messageKey": "readiness.governance.goLiveRefused",
    "blockers": [
      { "stepId": "WALLET_APP_REGISTERED", "status": "FAIL", "messageKey": "readiness.wallet.appRegistered.fail",
        "params": {}, "fixPath": "/access-management/applications?application=CENTRALISED_WALLET_APP" }
    ]
  }
}
```

  `messageKey` of each blocker is the step's own readiness key (already translated by the readiness screen); `fixPath` may be null.

### SUPER_ADMIN override

`POST /api/v1/uam/applications/{code}/go-live-override`, privilege `APPLICATION_GO_LIVE_OVERRIDE_CREATE`, body in the usual
envelope: `{ "commonRequest": { "requestObject": { "reason": "text" } } }`. Session organization only. Switches the link to
ACTIVE even though blockers fail; records `by`, `at`, `reason` and the blocking step ids on the link; writes a domain audit
event (EXECUTE/WARNING, before and after status, user, application, organization, steps, reason); alerts. Returns the governance
state (below). Errors (plain failure envelope, English text; keys for the UI):

| Status | When | Key |
|---|---|---|
| 403 | caller is not a SUPER_ADMIN (an organization admin is always refused, whatever privileges they hold) | `readiness.governance.overrideForbidden` |
| 400 | reason shorter than `override-reason-min` (10) or longer than `override-reason-max` (500) after trimming | `readiness.governance.overrideReasonInvalid` (params min, max) |
| 400 | nothing is blocking, switch it on normally | `readiness.governance.nothingToOverride` |
| 404 | the session organization does not use the application | - |

### Owner team (department heads)

- The owner team is stored **per organization on the link** (`ownerTeamUserIds`, department heads' account ids). The old
  free-text `ownerTeam` on the shared application row is untouched and no longer read. No readiness check depends on the
  owner team any more (the former `UAM_OWNER_TEAM_SET` check was removed); the team only receives the go-live alerts.
- `GET /api/v1/uam/applications/owner-team-candidates` (`APPLICATION_OWNER_TEAM_CANDIDATE_LIST`): `[ { userId, name,
  departmentCode, departmentName } ]`, the active departments of the session organization whose head has an account (the org
  builder lookup, the same one the wallet uses). Empty in MongoDB mode (the org builder is PostgreSQL only) or when the
  organization has no department heads: the dropdown is then empty.
- `PUT /api/v1/uam/applications/{code}/owner-team` (`APPLICATION_OWNER_TEAM_UPDATE`), body `{ "userIds": ["..."] }` in the
  envelope; an empty list clears it. Every id must be in the candidate list (400 `readiness.governance.ownerNotEligible`
  otherwise); at most `owner-team-max` (10) people (`readiness.governance.ownerTeamTooLarge`).
- `GET /api/v1/uam/applications/{code}/readiness-governance` (`APPLICATION_READINESS_GOVERNANCE_READ`) returns the state used
  by all three endpoints above:

```json
{ "applicationCode": "...", "ownerTeam": ["userId"], "guardEnabled": true,
  "override": { "by": "userId", "at": "2026-10-25T10:00:00", "reason": "...", "blockingSteps": ["WALLET_APP_REGISTERED"] },
  "alerts": { "lastBlockedAt": "...", "lastRefusedAt": null } }
```

  `override` is null when there never was one. Show it on the application card (who, when, reason, steps) so a forced
  go-live stays visible. Names behind `by` and `ownerTeam` ids come from the candidate list or the users screen.

### Alerts

- Delivery: **currently off.** NMS has no templates for these events, so UAM's `NoopReadinessAlertSender` sends nothing; the
  recipient and throttle logic below still runs. To turn alerts back on, add the templates to NMS and a sender that calls it.
- Events (formerly NMS, email): `APPLICATION_READINESS_BLOCKED` (the scheduled re-check found an ACTIVE application with a newly failing
  BLOCK step), `APPLICATION_GO_LIVE_REFUSED` (a switch-on was refused), `APPLICATION_GO_LIVE_OVERRIDDEN`.
- Recipients: every active SUPER_ADMIN with an email, plus the application's owner team **of that organization** (only if they
  are still ACTIVE members of it). Nobody of another organization is ever alerted.
- Origin sent to NMS: source service `uam`, event code, entity type `TENANT_APPLICATION`, entity id `<tenantId>:<applicationCode>`,
  triggering user (null for the scheduler) and the correlation id. Message id `uam:<event>:<alertId>:<recipientUserId>`.
- **Throttle.** The same organization + application + blocking set is not alerted again within `alert-interval` (24 h); a
  different set alerts at once; when the set becomes empty the state is cleared. Refusal alerts are throttled separately from
  re-check alerts; override alerts are never throttled. The state (`lastBlockedAlert*`, `lastRefusedAlert*`) is kept on the link and
  is only saved after NMS accepted at least one message, so a total failure is retried by the next re-check.
- **Delivery is best effort.** Rider_UAM has no database outbox, so an alert that NMS cannot take is logged
  (`readiness.alert.failed` and the NMS drop log) and never fails the guard, the override or the re-check; the retry-on-next-run
  rule above is the only compensation. Moving this to an outbox needs an outbox table in UAM and is a follow-up.
- **Languages.** NMS templates have no language column, so each language is its own event: the English event has the base code and
  the others append `_HI`, `_TA`, `_TE`, `_KN`, `_ML`, `_AR`. UAM picks it from the recipient preferred language (account language
  `KA` maps to `kn`; `OD` and unset fall back to English; `AR` was added to the account language enum). Placeholders are identical in
  every language: all events `{{recipientName}} {{applicationName}} {{blockingSteps}}` (plus `{{organizationName}}`, added by NMS);
  refused adds `{{attemptedBy}}`; overridden adds `{{overriddenBy}} {{reason}}`. The 18 non-English texts are AI-written drafts and
  need a native-speaker review before production.

### Scheduled re-check

`ReadinessRecheckService`, registered by `GovernanceConfig` as a fixed-delay task: every `recheck-interval` (6 h; env
`RAILCAB_UAM_READINESS_GOVERNANCE_RECHECK_INTERVAL`), first run after `recheck-initial-delay` (5 m); off with `recheck-enabled=false`.
One instance at a time through a lease (`scheduler_locks` table in PostgreSQL, migration V17; a collection of the same name in
MongoDB), held for at most `lease-ttl` (30 m) and released at the end. Evaluates every ACTIVE, not expired link of an in-service
(ACTIVE) organization, cache bypassed, tenant named explicitly and `TenantContext` set per check, at most `recheck-concurrency` (2)
at once and `recheck-max-links` (500) per run. One failing check is logged and counted; it does not stop the rest.

### Properties (`railcab.uam.readiness.governance.*`)

`guard-enabled` true, `override-reason-min` 10, `override-reason-max` 500, `owner-team-max` 10, `alert-interval` 24h,
`alerts-enabled` true, `max-alert-recipients` 50, `recheck-enabled` true, `recheck-interval` 6h, `recheck-initial-delay` 5m,
`recheck-concurrency` 2, `recheck-max-links` 500, `lease-ttl` 30m.

### What Rider_Web must build

1. Handle the 409 `GO_LIVE_BLOCKED` on the applications on/off switch and on the organization-application status change: show the
   blockers (translate each `messageKey` with its `params`, link to `fixPath`) and, for a SUPER_ADMIN only, an "Override" action that
   asks for a reason (10 to 500 characters) and calls the override endpoint. Wrap it in `*rouHasPrivilege="'APPLICATION_GO_LIVE_OVERRIDE_CREATE'"`.
2. Owner team picker on the application screen: multi-select fed by `owner-team-candidates`, saved with the owner-team PUT
   (`*rouHasPrivilege` `APPLICATION_OWNER_TEAM_UPDATE` and `APPLICATION_OWNER_TEAM_CANDIDATE_LIST`). Show "no department heads yet,
   set them up in the organization builder" for an empty list.
3. A governance panel from `readiness-governance` (`APPLICATION_READINESS_GOVERNANCE_READ`): owner team names, the last override (who,
   when, reason, steps), last alert times.
4. Translate (7 languages) the keys `readiness.governance.goLiveRefused`, `.overrideForbidden`, `.overrideReasonInvalid` (params
   `min`, `max`), `.nothingToOverride`, `.ownerNotEligible`, `.ownerTeamTooLarge`, plus the labels of the new UI.
5. Register any new screen key in the audit registry.

## Required or recommended: per organization and application

An admin can change, for the session organization and one application, whether each setup step is **Required** (`BLOCK`: blocks
go-live and the go-live guard) or **Recommended** (`WARN`). Nothing else about a step (phase, order, `needs`, wording) changes.
Backend: Rider_UAM `readiness` package (`ReadinessSeverityRules`, `ReadinessSeverityService`, `ReadinessSeverityController`).

### Where the effective severity is decided

Only `ReadinessSeverityRules.effective(defaultProfile, overrides)` resolves it. `ReadinessEvaluator` calls it, so the counts
(`requiredTotal`, `requiredPassed`, `warningCount`), the overall `status`, `nextStepId`, `GO_LIVE_REVIEW`, the go-live guard
(`GoLiveRules`), the alerts and the scheduled re-check (they all read the evaluated steps) use the same answer. Overrides are
stored in `readiness_severity_overrides` (PostgreSQL migration V18; a collection of the same name in MongoDB): `tenant_id,
application_code, step_id, severity, updated_by, updated_at`, unique per organization + application + step, every query
filters on `tenant_id`. Only differences from the code default are stored. The 30 s readiness cache entry of that
organization + application is evicted on every change (other UAM instances serve their cached copy until it expires, at most 30 s).

### Rules

- **Locked** (`severityLocked: true`, cannot be changed, 409 `READINESS_SEVERITY_LOCKED`): `GO_LIVE_REVIEW`,
  `UAM_APPLICATION_ACTIVE`, `UAM_APPLICATION_IN_ORGANIZATION` and every `<SERVICE>_REACHABLE` step. A REACHABLE step still follows
  its service: Required while at least one other step of that service is (effectively) Required, Recommended otherwise.
  `GO_LIVE_REVIEW` always needs every effective Required step.
- **Dependencies** (a required step never waits on a recommended one): making a step Required also makes all its prerequisites
  (`needs`, transitively) Required; making it Recommended also makes every step that needs it (transitively) Recommended.
  Setting the value a step already has changes nothing. A value equal to the code default is stored as no override.
- **Reset one step** (`DELETE .../readiness-severity/{stepId}`): the step goes back to its default using the same dependency rule,
  then the customized steps linked to it (its prerequisites and the steps that need it, transitively) also go back to their
  defaults, unless that would leave a required step waiting on a recommended one that the defaults did not already have
  (for example another required step still needs that prerequisite). Resetting a step that is not customized changes nothing.
- **Reset all** (`DELETE .../readiness-severity`): removes every override of the application for the organization.
- A change or reset that alters anything writes a domain audit event (entity `TENANT_APPLICATION`, id `<tenantId>:<code>`,
  action UPDATE) whose old/new values hold the effective severity of every step that changed, plus `applicationCode` and `changedBy`.

### Endpoints (session organization from the token; the application must be linked to it, like the readiness GET)

Each returns the fresh `ApplicationReadiness` (same body as `GET /api/v1/uam/applications/{code}/readiness`).

| Call | Privilege |
|---|---|
| `PUT /api/v1/uam/applications/{code}/readiness-severity`, body `{"commonRequest":{"requestObject":{"stepId":"WALLET_APP_ENABLED","severity":"WARN"}}}` | `APPLICATION_READINESS_SEVERITY_UPDATE` (1002) |
| `DELETE /api/v1/uam/applications/{code}/readiness-severity/{stepId}` | `APPLICATION_READINESS_SEVERITY_DELETE` (1003) |
| `DELETE /api/v1/uam/applications/{code}/readiness-severity` | `APPLICATION_READINESS_SEVERITY_ALL_DELETE` (1004) |

Each step of the readiness body has three new fields: `defaultSeverity` (`BLOCK`/`WARN`), `customized` (`severity` differs from
`defaultSeverity`) and `severityLocked`. Errors use the failure envelope with `errorCode` and `responseObject.messageKey/stepId`:
409 `READINESS_SEVERITY_LOCKED` (`readiness.severity.locked`), 404 `READINESS_STEP_NOT_FOUND` (`readiness.severity.stepNotFound`; also
the plain 404 for an application not linked to the organization), 400 `READINESS_SEVERITY_INVALID` (`readiness.severity.invalid`).
New privileges are granted to SUPER_ADMIN only until an admin grants them to a role.
