# Public self-signup: choosing an organization

An applicant without a login sees a list of organizations and picks the one to onboard into. This page is the contract for the Flutter and web clients.

## Eligibility

An organization is offered for an application only when all three hold:

1. its status is ACTIVE;
2. it has an active, unexpired subscription to the application (same rule as everywhere else: status ACTIVE, end date empty or today or later);
3. it has opted in to self-signup (flag below, off by default).

## The opt-in flag

Stored in the organization's settings as `openForSelfSignup` (boolean, absent means false). It lives in the existing `settings` map of the organization (a JSON column in Postgres, a map in Mongo), so there is no schema change and both persistence modes behave the same; no Flyway migration was needed.

Set it with the existing organization create/update call (`POST /api/v1/uam/organizations`, `PUT /api/v1/uam/organizations/{id}`, same privileges as today) by adding `"openForSelfSignup": true|false` to the request object. On update, leaving it out keeps the current value.

## 1. Public list (UAM, no login)

`GET /api/v1/uam/identity/auth/signup-organizations?applicationCode=<CODE>`

Chosen under `identity/auth/**` because that path is already public in UAM security and the gateway, carries the gateway's strict auth rate limit, and is not in `privilege.json` (no catalogue entry, no gateway change).

Response (standard envelope):

```json
{ "success": true, "message": "Success",
  "responseObject": [ { "code": "ACME", "name": "Acme Corp" } ] }
```

- Only `code` and `name` per item; never the internal id, status, counts or settings.
- Sorted by name (case-insensitive), then code; at most 100 items.
- Unknown, missing or malformed `applicationCode` gives an empty list (200), never an error.
- Cache-friendly but do not cache for long: an organization can opt out or lapse at any time.

## 2. Submission with a choice (Onboarding, no login)

`POST /api/v1/onboarding/{type}/submissions` with body `{ "organizationCode": "ACME" }` (field optional). A `userId` or a raw tenant id in the body is never used.

Rules, for a type that maps to an application (today `MATRIMONY_MEMBER`):

| Situation | Result |
|---|---|
| Code given and eligible | Submission is stamped with that organization; approval provisions the member into it. |
| Code unknown or not eligible | 400, "The selected organization is not available for this application." (same message for both, so it does not reveal which organizations exist) |
| Code malformed | 400, "organizationCode is not valid." |
| No code, more than one organization eligible | 400, "organizationCode is required: ..." The client must show the list and send a choice. |
| No code, zero or one organization eligible | Unchanged behaviour (no organization stamped; UAM uses its default). |
| UAM unreachable (timeout, breaker open, 5xx) | 503, never silently the default organization. |

For a type with no application mapping, a code is refused with 400 and nothing is looked up.

Client flow: call the public list with the application's code; if it has more than one item, require a pick; if it has exactly one, you may preselect it (sending its code is always safe); if empty, omit the code.

## 3. Internal resolution (service token only)

Used by Onboarding, never by clients; not routed through the public catalogue.

- `GET /api/v1/uam/internal/self-signup-organizations?applicationCode=<CODE>` returns the eligible organizations with `organizationId`, `code`, `name`, same order and cap.
- `GET /api/v1/uam/internal/self-signup-organizations/resolve?applicationCode=<CODE>&organizationCode=<CODE>` returns one, or 404 with a single generic message for unknown and ineligible.

Onboarding calls both as idempotent GETs through `ResilientCaller` (retry with backoff, breaker, correlation id forwarded). Provisioning at approval still re-validates the organization (ACTIVE and subscribed) in UAM's provision-user, so an organization that stops being eligible between submission and approval is refused there.

## Rollout order

1. UAM (new endpoints, flag in settings).
2. Onboarding (needs the UAM internal endpoints; deploying it first makes every submission for an application type fail with 503).
3. Clients (organization picker, send `organizationCode`).
4. Admins opt organizations in; until then every application's list is empty and the old behaviour holds.

## Notes

- Rate limiting: the public path gets the gateway's `authRateLimiter` through the `uam-auth-api` route.
- The list is a lookup of public organization names; the opt-in flag is the organization's consent to being listed.
