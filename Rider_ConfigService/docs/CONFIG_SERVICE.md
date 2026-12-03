# Rider_ConfigService

## Data model (PostgreSQL, Flyway V1/V2)

`config_definition` (from the catalog, upserted at startup, never edited at runtime, removed keys become inactive),
`config_value` (one row per key and scope: `scope_type` GLOBAL or CITY, `scope_id` empty or the city code;
`status` ACTIVE or SCHEDULED; the `pending_*` columns hold a future-dated change on top of an ACTIVE value),
`config_value_history` (every applied change: SET, REMOVE, ROLLBACK, SCHEDULED_ACTIVATED, SEED; the unique
`change_request_id` makes the approval apply idempotent), `config_city`, `config_outbox`, `config_version_counter`
(single row), `config_banner`, `config_faq`, `config_app_version`, `scheduler_locks`.

Versions: every applied change takes the next value of the global counter (an `UPDATE` whose row lock is held to the
end of the transaction, so version order equals commit order). Versions may skip (a scheduled change consumes one
when it is stored and another when it is activated). They drive cache invalidation and `/internal/changes`.

## Resolution

CITY row (city given, setting city-overridable, row ACTIVE and effective), else GLOBAL row, else the catalog default.
Unknown or inactive cities simply have no overrides. Scheduled values never take part before activation.

## Validation

Type (INT whole number, DECIMAL, BOOLEAN true/false, DURATION_SECONDS not negative, ENUM member, STRING length, JSON
valid), min/max, and scope (city must exist and be active, the setting must be city-overridable, GLOBAL takes no
city). A reason is required (max 500 characters). Messages never echo values. Removing an existing override is
always allowed.

## Catalog: `src/main/resources/config-definitions.json`

`{"version":1,"definitions":[ ... ]}`. Entry fields: `key` (dotted camelCase, e.g. `dispatch.offerTtlSeconds`),
`valueType`, `defaultValue` (native JSON or string; the REAL current default of the owning service), `min`, `max`
(numbers; length for STRING), `enumValues`, `unit`, `category`, `description`, `risk` (LOW or HIGH),
`cityOverridable`, `ownerService`. Optional: `wave` (rollout wave, documentation), `consumerReadiness` (whether the
owner already reads the value live), `seed` (false = do not store the default as a value at first run; use it when the
default needs a business decision), `active` (false = retire the setting: the definition and its values are kept,
but it can no longer be resolved or set; e.g. `platform.rideSearchRadiusKm`).

To add a setting: append an entry and deploy; it is upserted and (unless `seed:false`) seeded at startup. Startup
fails listing every problem when a key is malformed or duplicated or a default violates its own definition. HIGH is
for money, fees, fare checks, refund automation and OTP/login limits. Tightening min/max does not rewrite stored
values. A key removed from the file is marked inactive; its values and history stay.

## First-run seeding

After the upsert, every active definition without a GLOBAL row gets one: catalog default, fresh version,
`set_by=system`, reason `initial default`, history action `SEED` (maker `system`), outbox event. Insert-if-absent
only; existing values are never touched; city rows are never seeded; no change request is created. Controlled by
`railcab.config.seed-defaults-on-startup` (env `CONFIG_SEED_DEFAULTS_ON_STARTUP`). Safe with several instances
starting at once.

## API

Envelope `CommonResponseObject`; POST/PUT/PATCH bodies are `CommonRequestObject{requestObject}`.

Admin (bearer JWT): `GET /settings?category&q&risk&page&pageSize`, `GET /settings/{key}`,
`PUT /settings/{key}` with `{scope, cityCode, value, reason, effectiveFrom?}` (200 applied or scheduled, 202 pending
approval), `DELETE /settings/{key}/cities/{cityCode}?reason=`, `GET /settings/{key}/history?scope&cityCode`,
`POST /settings/{key}/rollback` with `{toVersion|historyId, scope, cityCode, reason}` (restores the value the scope had
AFTER that version or history row; before the first change means no override), `GET/POST /cities`,
`GET/PATCH /cities/{code}`, `PATCH /cities/{code}/deactivate`, CRUD `/banners`, `/faqs`, `/app-versions`.

Internal: `GET /internal/resolve?city=&keys=a,b` returns `{version, values:{key:{value,type,source,version}}, unknownKeys}`;
`GET /internal/changes?since=` returns `{currentVersion, changes:[{version,key,scopeType,scopeId}], truncated}`;
`POST /internal/changes/apply` is the Workflow callback (raw JSON payload).

Public (Cache-Control max-age 60): `GET /public/banners` and `/public/faqs` with `city, audience, language`;
`GET /public/app-version?app&platform&city&current`. An omitted filter means the general case (ALL audience, all-city
content; FAQ language defaults to en). `forceUpdate` is true when current is below minVersion, or when the row forces
updates and current is below latestVersion.
`GET /public/support-contacts` returns `{supportPhone, supportEmail, supportWhatsapp}` (null when not set) from the
`support.phone`, `support.email`, `support.whatsapp` settings: the organization of the caller's bearer token wins, the
shared value is the fallback, an anonymous caller gets the shared values. Phone numbers must be E.164, the email a single
address (`StringSettingValidator`). Its Cache-Control is `private` with `Vary: Authorization`, as the answer differs by
organization.

Examples:

```
PUT /api/v1/config/settings/dispatch.offerTtlSeconds
{"requestObject":{"scope":"CITY","cityCode":"BLR","value":45,"reason":"traffic"}}
-> 200 {"responseObject":{"status":"APPLIED","version":812}}

PUT /api/v1/config/settings/train.fees.defaultAgentCharge
{"requestObject":{"scope":"GLOBAL","value":25,"reason":"fee review"}}
-> 202 {"responseObject":{"status":"PENDING_APPROVAL","changeRequestId":"7b05..."}}
```

## How a HIGH risk change flows

1. An admin calls PUT, DELETE or rollback on a HIGH setting. The service validates, then POSTs
   `/api/v1/workflow/change-requests` forwarding the admin's own bearer token (the admin is the maker): subjectType
   `CONFIG_SETTING`, subjectId `key|scope|cityCode`, before and after as `{key,scope,cityCode,value,version}` (after
   also carries `action, reason, maker, effectiveFrom`), callbackUrl = `railcab.config.callback-base-url` plus the apply
   path. The answer is 202 and the value is NOT changed. Workflow unreachable or circuit open gives 503 and nothing changes.
2. A different user approves it in Workflow, which calls the apply endpoint with a SERVICE bearer token.
3. Apply, in one transaction: take a version (global lock); if the change request id is already recorded answer 200
   without changes; recompute the SHA-256 of the canonical JSON of the CURRENT `{key,scope,cityCode,value,version}`
   (same algorithm as Workflow's CanonicalJson) and compare with `beforeHash` (mismatch: 409, nothing applied);
   validate the new value again; write value, history (maker, checker = approvedBy, change_request_id) and outbox.
   A future `effectiveFrom` stores it as pending and the activation job applies it later.

`railcab.config.maker-checker.enabled=false` applies HIGH changes directly; startup is refused unless every active
profile is local, dev or test (plus postgres, mongo, vault).

## Events and scheduling

Every applied change writes `config_outbox`; a relay under `SchedulerLock` publishes
`{version, keys, scopeType, scopeId}` through `ConfigEventPublisher` and marks the row published. The Redis pub/sub
channel `rider:config:changed` was removed because nothing subscribed to it: events are recorded in the outbox only
(`OutboxOnlyConfigEventPublisher`), and a bus failure would never fail a change. Consumers cache `/internal/resolve` and poll
`/internal/changes?since=` to learn of changes. One pending future change is kept per key and scope (a newer one replaces it).

## Owner / consumer contract

The owner service of a setting reads it through `/internal/resolve`. The catalog `defaultValue` must equal the
service's built-in default so behaviour does not change when a service starts reading live; `consumerReadiness`
records whether a service already does.

## Security and observability

Admin chain: UAM bearer JWT (tokens carrying the SERVICE role claim are rejected there). Internal chain
`/api/v1/config/internal/**`: a valid `X-Rider-Service-Token` or a valid SERVICE bearer token authenticates the call;
no role names are used anywhere. Public GETs are open. Logs carry key, scope and version, never values. Counters:
`config_changes_applied_total`, `config_changes_rejected_total`, `config_changes_stale_total`,
`config_changes_submitted_for_approval_total`, `config_events_published_total`, `config_events_publish_failures_total`.
`X-Correlation-ID` is honoured and forwarded to Workflow.
