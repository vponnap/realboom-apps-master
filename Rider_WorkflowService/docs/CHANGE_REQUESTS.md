# Change requests (maker-checker)

A **maker** proposes a change to a record that another service owns (a configuration, a price list, a rule set...).
A **checker** looks at the previous value and the proposed value side by side, then approves it or rejects it with a
comment. Only after approval is the change applied, by telling the **owner** of the data to apply it.

Workflow never knows what the record is. It stores the two JSON snapshots, runs the approval, and calls the owner.

```
maker --POST /change-requests--> Workflow ---- review task (CONFIG_CHECKER) ----> checker
                                    |                                              |
                                    |<------------ approve / reject + comment -----+
                                    |
                                    +-- approved --> POST <callbackUrl> --> owner applies it --> 200 (APPLIED)
                                                                                 409 (STALE: value moved on)
                                                                                 other / timeout (APPLY_FAILED, retried)
```

## Status of a request

| Status | Meaning |
|---|---|
| `PENDING` | Waiting for a checker. |
| `APPROVED` | Approved; the owner has not confirmed yet (normally only for a moment, or until the job runs). |
| `REJECTED` | A checker rejected it; `checkerComment` says why. Nothing was applied. |
| `WITHDRAWN` | The maker took it back while it was pending. |
| `APPLIED` | The owner answered 2xx. Final. |
| `STALE` | The owner answered 409: its current value no longer matches `before`. Nothing was applied. Final: the maker must submit a fresh request (optionally with `previousRequestId`). |
| `APPLY_FAILED` | Approved, but the owner could not be reached or answered an error. Retried automatically; it stays in this status when the attempts run out (`nextApplyAt` is then null). |

## API (`/api/v1/workflow/change-requests`)

All responses use the usual envelope `{ "status": true, "object": ..., "errorMsg": null }`.

| Method and path | What it does |
|---|---|
| `POST /` | Submit. The caller is the maker. 201 with the detail. |
| `GET /?status=&subjectType=&subjectId=&mine=&pendingForMe=&page=&size=` | One page, newest first (`size` 1-100, default 20). Total in the `X-Total-Count` header and in `object.total`. `mine=true`: the caller's own. `pendingForMe=true`: PENDING requests the caller may review (offered to them; never their own). |
| `GET /{id}` | Detail: the request, `before`, `after` and the computed `diff`. |
| `POST /{id}/approve` | Body optional: `{ "comment": "..." }`. 403 for the maker or anyone not offered the step; 409 if no longer pending. On approval the owner is called straight away. |
| `POST /{id}/reject` | Body `{ "comment": "..." }`, **required** (400 without). |
| `POST /{id}/withdraw` | Maker only, only while `PENDING` (403 / 409 otherwise). |
| `GET /{id}/timeline` | History: submit, claims, the decision with its comment, and every apply attempt (`CHANGE_APPLIED`, `CHANGE_STALE`, `CHANGE_APPLY_FAILED` entries). |

### Submit body

```json
{
  "subjectType": "PRICING_CONFIG",
  "subjectId": "default",
  "title": "Raise base fare",
  "summary": "Q3 fare review",
  "before": { "baseFare": 50, "fees": { "payment": [1, 2, 3] } },
  "after":  { "baseFare": 60, "fees": { "payment": [1, 2, 4] } },
  "callbackUrl": "http://rider-pricing:9017/internal/change-requests/apply",
  "flowKey": "change-approval",
  "previousRequestId": null,
  "comment": "please check the new fare"
}
```

- `subjectType`, `subjectId`, `title`, `before`, `after`, `callbackUrl` are required.
- `before` and `after` must be JSON **objects**, each at most 256 KB, and must differ (numbers by value: `1` equals `1.0`).
- `callbackUrl` must be an absolute `http`/`https` URL with a host and no user info. If
  `workflow.change-requests.callback-allowed-hosts` is set, the host must be in the list.
- `flowKey` defaults to `change-approval`. `previousRequestId`, when given, must be a request for the same record.
- `before` should be the owner's current value **exactly as the owner returns it**, so the owner can verify it later.

### Diff

`diff` is `{ "entries": [...], "added": n, "removed": n, "changed": n }`. Each entry is
`{ "path", "change": "ADDED|REMOVED|CHANGED", "before", "after" }`.

- Paths: dots for keys, brackets for indexes: `fees.payment[2].pct`. A key that is not a plain identifier is written
  `["odd.key"]`. The root is `$`.
- Objects are compared key by key (sorted), arrays by index. A whole object or array that exists on one side only is
  one `ADDED`/`REMOVED` entry.
- A missing key differs from a key set to `null`. A value that changes type is one `CHANGED` entry with both whole values.

## The approval flow

The bundled process `change-approval` (`src/main/resources/processes/change-approval.bpmn20.xml`) has one user task,
**Review change**, offered to the role `CONFIG_CHECKER`. An admin can change the role (or use a group), add an SLA,
or add steps in Workflow > Definitions, like any other flow. Each instance starts with:
`changeRequestId`, `makerId`, `fourEyes=true`, `subjectType`, `subjectId`, `reference` (= the request id).

**Four-eyes rule.** Because `fourEyes` is true and `makerId` is the maker, the maker can never claim, complete or be
assigned the review task: 403 "You made this request, so someone else must review it." This holds for SUPER_ADMIN too;
only a backend service caller is exempt. The rule is generic: any process started with `fourEyes=true` and a `makerId`
gets it.

A checker may decide through this API or through the normal task inbox; the request catches up either way (on the
next read, or within a minute through the background job).

## The owner contract

When a request is approved, Workflow sends the owner:

```
POST <callbackUrl>
Authorization: Bearer <internal service token (role SERVICE, signed with the shared jwt.secret)>
Idempotency-Key: <changeRequestId>
X-Correlation-Id: <correlation id, if any>
Content-Type: application/json

{
  "changeRequestId": "7b054cc6-48dc-465c-90cf-8cd7a6488558",
  "subjectType": "PRICING_CONFIG",
  "subjectId": "default",
  "before": { "baseFare": 50, "fees": { "payment": [1, 2, 3] } },
  "after":  { "baseFare": 60, "fees": { "payment": [1, 2, 4] } },
  "beforeHash": "9a0e...64 hex characters...",
  "approvedBy": "checker-1",
  "approvedAt": "2026-10-05T16:04:11.512Z",
  "checkerComment": "looks right"
}
```

The owner answers:

| Answer | Meaning | What Workflow does |
|---|---|---|
| `200` (any 2xx) | Applied (or already applied earlier: see de-duplication). | `APPLIED`. |
| `409` | The owner's current value no longer equals `before`. Nothing was applied. | `STALE`, no retry. |
| anything else, or no answer within 10 s | Could not apply right now. | `APPLY_FAILED`, retried. |

The owner's response body is ignored (never stored). Do not return secrets in the status line either.

### 1. Authenticate the call

Validate the bearer token exactly as you validate Workflow's other service calls (same shared `jwt.secret`, role
`SERVICE`). Do not apply anything for an unauthenticated call. The endpoint should be internal (not routed through the
public gateway).

### 2. Verify `before` against the current value

Between the maker's submit and the approval the record may have changed. Applying `after` blindly would overwrite
that change. So, **before writing**, load the current value of `subjectType`/`subjectId` and check that it still equals
`before`. Either:

- compare the values yourself (field by field, numbers by value); or
- compute `beforeHash` of your current value and compare it with the one received.

`beforeHash` is the lower-case hex SHA-256 of the UTF-8 bytes of the **canonical JSON** of the value:

- no whitespace;
- object keys sorted by UTF-16 code unit (plain string order), recursively;
- strings as JSON strings (standard escapes);
- `true`, `false`, `null` as in JSON;
- numbers by value, without trailing zeros: `1`, `1.0` and `1.00` are all `1`; `0.0` and `-0` are `0`; `1.50` is `1.5`.

Example: `{"b": 2.0, "a": 1}` has canonical form `{"a":1,"b":2}`. If you cannot reproduce this form exactly (for
example in a language with a different number model), compare the values field by field instead.

If the current value does not match, answer **409** and change nothing.

### 3. Apply atomically, and de-duplicate

The same request can reach you more than once (a retry after a timeout, or a crash between your commit and your
reply). `changeRequestId` is the same on every attempt and is also sent as the `Idempotency-Key` header. Keep a record
of applied ids (a table with a unique key on `changeRequestId`, written in the **same transaction** as the change):

1. If `changeRequestId` is already recorded: answer **200** without changing anything.
2. Otherwise verify `before` (step 2); on mismatch answer 409.
3. In one transaction: write `after`, insert `changeRequestId`. Commit, answer 200.

Workflow never calls again after a 2xx, and never calls again after a 409.

### 4. Switch a direct-write endpoint to "submit a change request"

A consumer service that today has `PUT /config` writing straight to the database changes in three places:

1. **The write endpoint** no longer writes. It loads the current value (`before`), builds the proposed value (`after`),
   and `POST`s a change request to Workflow (with its own service token or the user's token, so the user is the maker),
   with `callbackUrl` pointing at the new internal endpoint. It answers `202 Accepted` with the request id.
2. **A new internal endpoint** (the `callbackUrl`) implements steps 1-3 above. It is the only code that writes.
3. **The UI** shows "waiting for approval" with a link to the request (`GET /change-requests?subjectType=...&subjectId=...`).

A maker should not be able to queue several conflicting requests for one record unnoticed: list
`GET /change-requests?subjectType=X&subjectId=Y&status=PENDING` before submitting, or rely on the owner's 409 check.

## Retries

The first attempt happens when the checker approves. After a failure the job retries with exponential backoff: the wait
after attempt *n* is `interval * 2^(n-1)` (default 1 min, 2, 4, 8, 16), at most a day. With the default of 6 attempts the
last try is about 31 minutes after the first. After the last failure the request stays `APPLY_FAILED` with `applyError`
(a short reason such as `Owner answered HTTP 500`; no response bodies or secrets) and `nextApplyAt` null. The job is
guarded by the `change-request-apply` lease in `workflow_locks`, so with several Workflow instances only one runs it,
and each attempt claims the request row first, so one request is never in flight twice.

## Configuration

| Property (env var) | Default | Meaning |
|---|---|---|
| `workflow.change-requests.callback-allowed-hosts` (`WORKFLOW_CHANGE_REQUEST_CALLBACK_HOSTS`) | empty = any host | Comma separated host names a callback may use; `*.example.com` matches sub-domains. Set this in production so a maker cannot make Workflow call an arbitrary address. |
| `workflow.change-requests.apply-max-attempts` (`WORKFLOW_CHANGE_REQUEST_MAX_ATTEMPTS`) | 6 | Apply attempts, including the first. |
| `workflow.change-requests.apply-interval-ms` (`WORKFLOW_CHANGE_REQUEST_INTERVAL_MS`) | 60000 | How often the retry job runs, and the base of the backoff. |
| `workflow.change-requests.apply-initial-delay-ms` (`WORKFLOW_CHANGE_REQUEST_INITIAL_DELAY_MS`) | 60000 | Delay before the first run after start-up. |
| `workflow.change-requests.apply-timeout-seconds` (`WORKFLOW_CHANGE_REQUEST_TIMEOUT_SECONDS`) | 10 | Timeout of one call to the owner. |

Storage: `workflow_change_requests` (one row per request, with both snapshots) and `workflow_change_request_events`
(apply attempts), created idempotently by `workflow-schema.sql`.
