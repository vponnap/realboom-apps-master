# Rider_FranchiseService: extraction contract

Status: in progress. Follows `FRANCHISE_MODEL_SPEC.md`. This file is the single source of truth for the three workstreams
(A: new service, B: Rider_UAM side, C: consumers). Where it disagrees with the spec, this file wins; the spec was written
before the existing UAM franchise feature was known.

## Decisions (confirmed by the product owner)

1. Everything franchise moves out of Rider_UAM into the new **Rider_FranchiseService**: franchises, per-application terms
   (agent places + fee), franchise plans (country/state/city), agents (agent-role links were dropped later, see "Role model" below), owner/agent welcome and
   "more agents" mails, the by-code lookup and the franchise claim lookup.
2. **Rider_UAM keeps** only: users, roles, tenants/memberships, application subscriptions and grants, and the `franchiseIds`
   JWT claim (now fetched from the new service). UAM exposes a service-to-service "franchise-access" API (below) so the new
   service can create logins, roles and grants without touching UAM tables.
3. Paths are re-homed from `/api/v1/uam/franchises/**` to `/api/v1/franchise/**`. **Privilege ids and names stay** (only the
   `apipath` and `service` slug change), so role grants keep working and no id is reused.
4. **Franchise ids are preserved**: the new `franchise.id` equals the old `org_unit.id`. Tokens, `users.franchise_id` in
   matrimonial-api and the claim stay valid. A one-off data copy script moves the rows (`Rider_FranchiseService/ops/`).
5. The UAM franchise **tables are not dropped** in this change (irreversible). They stay until the copy is verified in
   production; a later migration drops them. UAM code that reads/writes them is deleted.
6. The franchise is no longer an `org_unit`; an agent is a `franchise_member` row (user id), not an org employee. No ladder,
   position or assignment is created any more.
7. The spec's commercial engine is added in shadow mode only (domain + application + stores + tests, **no REST endpoints, no
   wallet, no events consumer, no new privileges**, because the spec says new privileges must be confirmed first).
8. "vertical" in the spec = the existing `application_code` (MATRIMONY, RIDE, FOOD ...). Do not remodel the franchise around
   city+vertical in this change.

## New service

- Folder `Rider_FranchiseService`, package `com.railcab.franchise`, Eureka name `RealBoom-FranchiseService`, port
  `${FRANCHISE_PORT:9124}`, Gradle + Spring Boot 4.1.0 exactly like `Rider_AuditService`/`Rider_UAM` (same plugins, Java 21,
  composite builds `../Rider_ResilientClient`, JaCoCo + `coverage` task, Dockerfile, README, Flyway on Postgres, **Postgres
  only**). Clean architecture layout `domain / application / adapter.in / adapter.out / config` like Rider_UAM's
  `orgstructure`.
- Auth in: same as other services behind the gateway (JWT verification + gateway headers + `X-Rider-Service-Token` for
  `/internal/**`). Copy the pattern from `Rider_AuditService` `config/security`.
- Auth out: UAM and NMS calls through `Rider_ResilientClient` `ResilientCaller` with the service token and correlation id.
  UAM base url property `franchise.uam.base-url` (default lb `http://RealBoom-UAM`), NMS likewise.
- Tenant from the token only. Every table has `tenant_id`; every query filters on it.
- Eureka/graceful-shutdown properties as in CLAUDE.md "Merging, deploying and operating".

### Public API (all behind the gateway, privileges unchanged)

Base `/api/v1/franchise`. Same request/response shapes as the old `FranchiseController` (envelope `CommonResponseObject`):

| Method + path | Privilege name (existing) |
|---|---|
| `GET /plans`, `POST /plans`, `PUT /plans/{planId}`, `DELETE /plans/{planId}` | existing plan privileges |
| `GET /` , `POST /` | existing list/create |
| `GET /mine` | existing |
| `POST /{franchiseId}/applications`, `PUT /{franchiseId}/applications/{applicationCode}` | existing |
| `POST /{franchiseId}/applications/{applicationCode}/more-agents` | existing |
| ~~`GET/POST /agent-roles`, `DELETE /agent-roles/{applicationCode}/{roleCode}`, `GET /{franchiseId}/agent-roles`~~ | removed (privilege ids 1065-1068 retired, never reused) |
| `GET /{franchiseId}/agents`, `POST /{franchiseId}/agents` | existing |

The exact privilege names/ids are whatever `Rider_UAM/src/main/resources/privilege.json` holds today for the 16 entries
whose `apipath` starts with `/api/v1/uam/franchises`.

### Internal API of the new service (service token only, not in privilege.json)

- `GET /api/v1/franchise/internal/by-code/{code}?tenantId=&applicationCode=` -> `CommonResponseObject.success(FranchiseRef)`,
  `FranchiseRef(boolean found, String franchiseId, String code, List<String> applications)` (same shape as today).
- `GET /api/v1/franchise/internal/claims?tenantId=&userId=` -> `success(List<String> franchiseIds)`: ACTIVE franchises the user
  owns, plus those where they are an ACTIVE member (agent), sorted.

## Rider_UAM "franchise-access" internal API (workstream B builds it, workstream A consumes it)

Base `/api/v1/uam/internal/franchise-access`, service token only (same security config as the other UAM `internal` endpoints),
envelope `CommonResponseObject`. All are thin wrappers over what `UamFranchiseAccess` and `LoginAccounts` do today.

| Method + path | Body / query | Returns |
|---|---|---|
| `GET /applications/{code}/exists` | | `{exists}` |
| `GET /applications/{code}` | | `{found,code,name,landingPage,baseUrl}` (`found=false`, other fields null, for an unknown code) |
| `GET /users/by-email` | `?tenantId=&email=` (both required) | `{found,userId,displayName,email,roles[]}` |
| `GET /users/{userId}` | `?tenantId=` (required) | same shape |
| `GET /tenants/{tenantId}/members/{userId}` | | `{active}` |
| `POST /tenants/{tenantId}/members` | `{userId,actor}` | `{}` |
| `GET /tenants/{tenantId}/support-email` | | `{email}` (null when none) |
| `GET /tenants/{tenantId}/role-codes` | | `{codes[]}` |
| `GET /email-in-use` | `?email=` | `{inUse}` |
| `POST /roles/ensure` | `{roleCode,name,description,privileges[]}` | `{}` (create when missing; when it exists, ADD the privileges it lacks, never remove one, never change name, description or flags; 500 if the role still lacks one afterwards) |
| `POST /users/{userId}/roles` | `{roleCodes[]}` | `{}` |
| `GET /tenants/{tenantId}/subscriptions/{applicationCode}` | | `{subscribed,organizationName,applicationName}` (read only: `subscribed` is true for an ACTIVE subscription of that organization that has not passed its end date; the names are for the refusal message and may be null) |
| `GET /tenants/{tenantId}/users/{userId}/privileges/{privilege}` | | `{granted}` (true when the user is an ACTIVE member of the organization and holds the privilege through a shared role or a role of that organization; privileges only, never role names) |
| `POST /tenants/{tenantId}/subscriptions` | `{applicationCode,actor}` | `{}` (kept for other callers; the franchise service no longer calls it) |
| `POST /users/{userId}/application-grants` | `{applicationCode,actor,note}` | `{}` (kept for other callers; the franchise service no longer calls it) |
| `POST /tenants/{tenantId}/logins` | `{email,name,phone,roleCodes[]}` | `{userId}` |

Conflicts map to HTTP 409 with the UAM message; the new service turns them into its own conflict error.

**Attaching an application no longer subscribes or grants (owner decision).** Opening a franchise, adding an application to one and
adding an agent do not call `POST /tenants/{tenantId}/subscriptions` or `POST /users/{userId}/application-grants` any more. The franchise
service asks `GET /tenants/{tenantId}/subscriptions/{applicationCode}` (port method `UamAccess.subscription` / `isSubscribed`) and answers **409**
`Subscribe <Organization> to <Application> first in Access management > Organizations` when the organization is not already subscribed;
nothing is created in that case. Logins and the fixed per-application roles are still created. Access to the application is granted
deliberately by an administrator in UAM (`POST /api/v1/uam/application-access`, privilege `APPLICATION_ACCESS_GRANT`, for the role
`FRANCHISE_OWNER_<APP>` / `FRANCHISE_AGENT_<APP>` or a single user). The privilege lookup above is used when an application is opened with
commission or referral values: the franchise service requires the caller to hold `COMMISSION_PLAN_CREATE` / `REFERRAL_PLAN_CREATE`.

Server-side limits (they do not depend on the caller, since anyone holding the shared service token can reach this API):
`by-email` and `users/{userId}` answer `found=true` only for an ACTIVE member of `tenantId` (an account that exists but is not
a member reads as not found). `POST /users/{userId}/roles` and `POST /tenants/{tenantId}/logins` refuse SUPER_ADMIN, ADMIN, any
`*_ADMIN` role and any code in `railcab.uam.franchise-access.denied-roles` (409), and `roles` additionally refuses a role that
does not exist (400) or that is owned by an organization the user is not in (409; shared roles are fine). `POST /roles/ensure`
refuses the same role codes, any role that is not a fixed franchise role (its code must be one of `railcab.uam.franchise-access.fixed-role-bases`,
default `FRANCHISE_OWNER,FRANCHISE_AGENT`, or a base + `_` + application code; 403), and any privilege that is not exactly one of
`railcab.uam.franchise-access.allowed-privilege-prefixes` (default: the union of the owner and agent privilege sets, no wildcard), and
never creates a system role. `POST /roles/ensure` is additive and idempotent: a missing role is created, an existing one gains
the missing privileges (never loses one, keeps its name, description, active and system flags), so roles an older release
created with no permissions are repaired by the next ensure. The request and response shapes are unchanged, so an older franchise
service still works against the new UAM (deploy UAM first). `email-in-use` stays platform-wide on purpose
(emails are unique across all organizations).

UAM side of the claim: `FranchiseClaims` stays as the interface in `security`; its only implementation becomes a
`RemoteFranchiseClaims` calling `GET {franchise}/api/v1/franchise/internal/claims` through `ResilientCaller`. It **throws** on
failure (never returns an empty list on error). Property `railcab.uam.franchise.service.enabled` (default `true`;
`false` = no claims, for dev setups without the franchise service) and `railcab.uam.franchise.service.base-url`.

## Data model (Postgres, Flyway `V1__...` in the new service)

`franchise`(id = old unit id, tenant_id, code, owner_user_id, status ACTIVE|SUSPENDED|CLOSED, version, created_at, updated_at;
unique tenant_id+code), `franchise_application`(as `org_franchise_application`), `franchise_member`(id, tenant_id, franchise_id,
user_id, member_type AGENT, application_code, role_code NULL, status ACTIVE|REMOVED, name, email, phone, onboarded_at,
version; unique franchise_id+application_code+user_id), `franchise_plan`(as `org_franchise_plan`), `franchise_agent_role`
(as the UAM table from V26/V27), plus the shadow-mode tables `commission_plan`, `commission_plan_line`, `ledger_entry`
(spec section 3, append-only, unique (event_id, party, party_ref)). The agent place check locks the franchise row
(`select ... for update`) exactly as today.

## Workstreams

- **A (new service):** everything under `Rider_FranchiseService`, including tests (coverage floor 70%, target 90%), the data
  copy script, README, and the commission calculator + ledger (golden cases from spec section 9).
- **B (Rider_UAM):** build the franchise-access API, `RemoteFranchiseClaims`, delete all franchise code/tests/config that moved
  (listed by `grep -ril franchise Rider_UAM/src`), keep the migrations V23-V27 untouched (applied; tables stay), remove the
  franchise controllers/use cases/stores/notifier, `FranchiseProperties`, application.properties franchise keys that moved
  to the new service. Does **not** touch `privilege.json` (workstream C does).
- **C (consumers):** both `privilege.json` copies (re-path 16 entries, byte-identical, `cmp`), gateway route/swagger/CB/retry
  config for the new service, `ROLE_ACCESS_AREA_BY_SEGMENT` + area names in all 7 languages, `rou-privilege-map.ts` if it
  references the paths, Rider_Web franchise API base url (`franchise-api.ts` + spec), matrimonial-api
  `FRANCHISE_BY_CODE_PATH` and its client, Jenkins/Devops/docker-compose wiring, NMS (templates stay; check nothing else
  moves), `realboom-qa` rows only if screen keys change (they do not).


## Role model (replaces the agent-role links)

Franchise roles are no longer linked by hand per application and audience. Each application attached to a franchise has two fixed
roles, ensured in UAM through `POST /roles/ensure` when the application is attached or an agent is onboarded:
`FRANCHISE_OWNER_<APPLICATION_CODE>` ("Franchise owner - Matrimony", the owner privileges, including the four own-wallet statement ones) and
`FRANCHISE_AGENT_<APPLICATION_CODE>` ("Franchise agent - Matrimony", the agent privileges: own earnings, own payouts and the own-wallet statement). The owner gets the owner role of each of the
franchise's applications, an agent the agent role of the application they were added for.

* Removed: `GET|POST /agent-roles`, `DELETE /agent-roles/{applicationCode}/{roleCode}`, `GET /{franchiseId}/agent-roles`, the
  privileges `FRANCHISE_AGENT_ROLE_LIST/_CREATE/_DELETE/_MINE_LIST` (ids 1065-1068, retired), `FranchiseAgentRole*` classes. The
  table `franchise_agent_role` stays in the database untouched (no data loss) but is no longer read or written.
* `roleCode` in the add-agent request is deprecated and ignored.
* UAM: the sign-in franchise lookup setting is now `railcab.uam.franchise.service.lookup-role-prefixes` (env `UAM_FRANCHISE_LOOKUP_ROLES`
  keeps its name): a role matches a prefix when it is that code or that code + `_` + a suffix, case-insensitive. The franchise-access
  allow-list no longer includes `FRANCHISE_AGENT_ROLE_MINE_LIST`. The `*_ADMIN` denial still applies, so an application whose code ends
  in `ADMIN` cannot be given to a franchise.
* Existing franchises: people keep their generic `FRANCHISE_OWNER` / `FRANCHISE_AGENT` roles, which still count as owner / agent.
