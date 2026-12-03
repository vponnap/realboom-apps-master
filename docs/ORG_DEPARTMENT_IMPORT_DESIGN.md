# Department import from CSV (Org structure > Import)

Status: in build (2026-10-26). Lets an organization load its department tree from a CSV, then import employees into it. Follows the existing
employee import (`/api/v1/uam/org-structure/imports`, OrgImportService, V8 tables): upload to DMS, validate (preview), confirm, apply in the
background, cancel. Everything is per organization (`tenant_id` from the token, never from the body).

## CSV
Header (lower-case, in any order, extra columns ignored): `code,name,parent_code,unit_type,ladder` (`unit_type` and `ladder` optional). Sample: `docs/samples/org-departments-import-sample.csv`.
Row rules (domain, pure, unit-tested; a bad row is REJECTED with a plain message, the rest still import):
- `code` required, `^[A-Za-z0-9._-]{1,100}$`, unique inside the file (a later duplicate row is rejected: "Duplicate code in the file (first on row N)").
- `name` required, at most 200 characters.
- `unit_type` optional, at most 50 characters (stored as given).
- `parent_code` optional (blank = top level). It must be the code of a department that already exists in the organization (ACTIVE) OR is defined by another VALID row of the same file, in any order. A parent that is neither: "Unknown parent X". A parent that is itself rejected: "Parent X was rejected (row N)".
- No loops: A under B under A, or A under itself, inside the file or combined with the existing tree: "Parent chain loops".
- `ladder` optional: the NAME of an existing position ladder of the organization (matched ignoring case and surrounding spaces; ladders have no code). Why it matters: the employee import only accepts a department that has its OWN ladder (`org_unit.ladder_id`, it is not inherited) and a position that is in that ladder, so a department imported without a ladder rejects every employee with "Department X has no position ladder". Rules: a named ladder that does not exist: reject the row "Unknown ladder X" (`LADDER_UNKNOWN:<name>`); a blank `ladder` on a NEW unit inherits the ladder of its parent (the existing parent's ladder, or the parent row's ladder from the same file, resolved parents-first); no parent ladder either: the unit is created without a ladder and the row is still valid, but the preview shows a note "N departments have no position ladder: employees cannot be placed in them until one is set" (count in the import response as `withoutLadder`). A blank `ladder` on an EXISTING unit leaves its ladder unchanged; a named one changes it (the same operation the org builder uses for `UNIT_SET_LADDER`). Creating ladders and positions stays in the org builder.
- A `code` that already exists in the organization is UPDATED (name, unit_type, and parent when `parent_code` is given and different; moving under a descendant of itself is the loop case above); otherwise it is CREATED. A blank `parent_code` on an existing unit leaves its parent unchanged (a top-level move is done in the org builder).
- Limits: the same `railcab.uam.org-import.max-rows` as the employee import; at most `max-depth` levels (use the existing org structure limit if there is one).
Never trusted from the file: ids, tenant, status.

## API (under `/api/v1/uam/org-structure/department-imports`, same shapes as the employee import; platform envelope `CommonResponseObject`)
| Method + path | Purpose | Privilege (new, granted to nobody but SUPER_ADMIN) |
|---|---|---|
| `POST /department-imports` body `{ "requestObject": { "documentId": "..." } }` | read the file from DMS, validate, store the preview | CREATE `ORG_DEPARTMENT_IMPORT_CREATE` |
| `GET /department-imports` | recent imports (capped) | LIST `ORG_DEPARTMENT_IMPORT_LIST` |
| `GET /department-imports/{id}` | status and counts | READ `ORG_DEPARTMENT_IMPORT_READ` |
| `GET /department-imports/{id}/errors?afterRow=&limit=` | rejected rows (keyset) | LIST `ORG_DEPARTMENT_IMPORT_ERROR_LIST` |
| `POST /department-imports/{id}/confirm` | apply the valid rows (background), parents before children | CREATE `ORG_DEPARTMENT_IMPORT_CONFIRM` |
| `POST /department-imports/{id}/cancel` | cancel a validated import | CREATE `ORG_DEPARTMENT_IMPORT_CANCEL` |
Response of create/get: `{ id, status (VALIDATED|APPLYING|APPLIED|FAILED|CANCELLED), fileName, totalRows, validRows, errorRows, createdCount, updatedCount, withoutLadder, message, createdAt, appliedAt }` (like the employee import). Rejected row: `{ rowNo, code, name, parentCode, unitType, ladder, errors: [string] }`.
The file is read with `DmsImportFileSource` (it already uses the document's `objectKey`).

## Applying
Through the same domain operations the org builder uses, so the department closure table, the structure snapshot/audit and the `OrgStructureChanged` event stay correct (the backend fork finds the right entry point: do not write org_unit rows by hand if a service method exists). Order: parents first. One import applies at a time per organization (reuse the employee import's queue/lock approach). Applying twice is harmless (idempotent by code). Audit: one domain event per import with the counts and the actor.

## Data (Flyway, next free version; Postgres only like the employee import)
`org_dept_import` (id, tenant_id, status, file_name, document_id, total_rows, valid_rows, error_rows, created_count, updated_count, message, created_by, created_at, applied_at, version) and `org_dept_import_row` (import_id, row_no, status, code, name, parent_code, unit_type, ladder, errors) and `without_ladder` on the batch - or add a `kind` to the existing tables if that is clearly simpler and keeps the employee import byte-for-byte unchanged. Indexes for every filter. Tenant isolation test: organization A cannot see or confirm organization B's import.

## Screen (Rider_Web, Access & configuration > Import employees, route `/org-structure/import`, screen key unchanged)
A switch at the top: **Employees | Departments** (departments needs `ORG_DEPARTMENT_IMPORT_CREATE`; the confirm and cancel buttons need their own privileges; the lists need LIST/READ). Departments mode: choose a CSV (same uploader to DMS as today), "Download sample" (a small CSV built in the browser: header + 3 example rows, no server call), the same report card (rows, valid, rejected, created, updated), the rejected-rows table (row, code, name, parent code, problems), confirm / cancel, and polling while APPLYING. In Employees mode, when the problems include "Unknown department", show a hint with a button "Import the departments first" that switches the tab; when they include "has no position ladder", show a hint "Give the departments a position ladder: use the ladder column of the department import, or the Org builder" with the same switch button. In Departments mode show the `withoutLadder` note on the report. i18n (7 languages, namespace of the existing import screen + `.departments.*`), constants in their own file, no `any`, specs at the project bar. No new route (so no new screen test case); add a line to the realboom-qa README only if something about the catalog changes.

## Everything by CSV (added 2026-10-26: ladders, job titles and heads)
The user wants the whole organization loaded from CSV files only, no manual Org builder steps. Three imports in this order, each with the same preview / confirm / cancel flow and the same
screen (tabs): **1. Ladders & positions, 2. Departments, 3. Employees**. Existing migrations are NEVER edited (V19/V20 are applied in production): new columns and tables go in V21 and later.

### 1. Ladders & positions import (new, third kind) - `/api/v1/uam/org-structure/ladder-imports`
CSV header `ladder,position,rank,managerial` (sample `docs/samples/org-ladders-import-sample.csv`). One row = one job title of one ladder.
- `ladder` required (name, at most 200; matched to an existing ladder of the organization ignoring case and surrounding spaces, otherwise a NEW ladder with that name is created), `position` required (job title, at most 200; matched inside the ladder ignoring case: update, else create), `rank` required integer 1..99 (higher = more senior), `managerial` optional yes/no/true/false/1/0 (default no).
- Rejected rows: `LADDER_REQUIRED`, `LADDER_TOO_LONG`, `POSITION_REQUIRED`, `POSITION_TOO_LONG`, `RANK_INVALID`, `MANAGERIAL_INVALID`, `DUPLICATE_ROW:<firstRow>` (same ladder + position twice in the file).
- Apply through the same operations the org builder publish uses (`LADDER_CREATE`, `POSITION_UPSERT`; ids generated by the server). Counts: `createdCount` (positions created), `updatedCount` (changed), `laddersCreated`.
- Endpoints/privileges mirror the department import: `POST/GET /ladder-imports`, `GET /{id}`, `GET /{id}/errors`, `POST /{id}/confirm`, `POST /{id}/cancel`; privileges `ORG_LADDER_IMPORT_CREATE`, `_LIST`, `_READ`, `_ERROR_LIST`, `_CONFIRM`, `_CANCEL` (next free ids; granted to nobody but SUPER_ADMIN). Own tables `org_ladder_import` / `org_ladder_import_row` in V21.

### 2. Departments import: unchanged (the `ladder` column must name a ladder that now can be created by import 1).

### 3. Employees import: new optional column `is_head`
`is_head` = yes/no/true/false/1/0 (blank = no): the person is the HEAD of the department named in `department_code` (the "department head" shown in the org chart; `manager_employee_code` stays the reporting manager, "reports to").
- Rejected rows: `IS_HEAD_INVALID`, `HEAD_DUPLICATE:<dept>:<firstRow>` (a second `yes` for the same department in the file).
- When applied, after the person is placed in the department, set them as its head through the same operation as `UNIT_SET_HEAD` (replacing a different existing head; report how many in `headsSet` on the batch). Rows without `is_head` behave exactly as today. V21 adds `is_head` to `org_import_row` and `heads_set` to `org_import`.
- Sample: `docs/samples/org-import-test-1000.csv` now has the `is_head` column (`yes` for the six department heads T0001..T0006).

### Screen
Tabs become **Ladders & positions | Departments | Employees**; each tab as the departments tab today (upload, sample download built in the browser, report, rejected rows, confirm, cancel, polling). Employees tab: add `is_head` to the sample download; show `headsSet` in the report. Hints: employee rejections "Unknown position" / "Position X is not in the ladder" suggest the Ladders tab; departments "Unknown position ladder X" suggests the Ladders tab. All texts in the 7 languages.

### As built (backend): ladders import and is_head
- Ladders import `/api/v1/uam/org-structure/ladder-imports` (privileges `ORG_LADDER_IMPORT_*`, ids 1040-1045). Batch: `{ id, status, fileName, totalRows, validRows, errorRows, createdCount (positions created), updatedCount, laddersCreated, message, createdAt, appliedAt }`; rejected row: `{ rowNo, ladder, position, rank, managerial, errors }`.
- Row errors (`CODE` or `CODE:detail`): `LADDER_REQUIRED`, `LADDER_TOO_LONG`, `POSITION_REQUIRED`, `POSITION_TOO_LONG`, `RANK_INVALID`, `MANAGERIAL_INVALID`, `DUPLICATE_ROW:<firstRow>`, plus two the database forces (a rank is unique inside a ladder): `RANK_DUPLICATE:<firstRow>` (another position of the same ladder in the file has that rank) and `RANK_TAKEN:<position>` (an existing position of that ladder holds that rank). A rank swap between two existing positions therefore needs two imports.
- Employee import: new optional `is_head` column; errors `IS_HEAD_INVALID`, `HEAD_DUPLICATE:<dept>:<firstRow>`; the batch has `headsSet`. A different existing head is replaced (clear, then set).
- Migration V21 holds everything new (V19 and V20 untouched).

## Roles and logins (added 2026-10-26): steps 4 and 5
Decisions of the user: (a) employees get access by an INVITATION EMAIL with a one-time set-password link (no password is ever shown, stored in a file or sent); (b) the role rules are loaded from a CSV too. Final flow: **1 Ladders & positions, 2 Departments, 3 Employees, 4 Roles, 5 Logins**. Existing pieces to reuse (read them first): `OrgLoginUseCase/OrgLoginService/OrgLoginController` (`/role-rules`, `/logins/candidates`, `/logins`), `UamLoginAccounts.createLogin` (creates the OPS user with a random 28-character password nobody knows and adds the organization membership), the existing forgot/reset-password mechanism and NMS event/templates. Only 5 roles exist today (AGENT, CUSTOMER, DRIVER, RIDER_APP, SUPER_ADMIN): the Roles CSV maps onto EXISTING role codes; defining new roles with privileges stays in Access management > Roles (a roles-definition CSV is out of scope for now).

### Step 4: Roles import (new, kind 5) - `/api/v1/uam/org-structure/role-rule-imports`
CSV `department_code,ladder,position_name,role_code` (sample `docs/samples/org-roles-import-sample.csv`). One row = one role rule of the existing kind: give `role_code` to the employees in `department_code` and below, and/or in the position `position_name` of ladder `ladder` (at least one of department and position; `ladder` is required when `position_name` is given; both given = both must match, as the existing rule does).
Row errors: `ROLE_REQUIRED`, `ROLE_UNKNOWN:<code>` (must be an existing role the organization may grant: shared roles + its own; use the same check as `createRule`), `RULE_TARGET_REQUIRED` (neither department nor position), `DEPARTMENT_UNKNOWN:<code>`, `LADDER_UNKNOWN:<name>`, `POSITION_UNKNOWN:<name>` (not in that ladder), `LADDER_REQUIRED` (position without ladder), `DUPLICATE_ROW:<firstRow>`. A rule that already exists (same unit, position, role) is not duplicated and is counted as `unchangedCount`. Applying only ADDS rules (never deletes or changes existing ones). Same preview / confirm / cancel flow, tables `org_role_rule_import(+_row)`, privileges `ORG_ROLE_RULE_IMPORT_CREATE/_LIST/_READ/_ERROR_LIST/_CONFIRM/_CANCEL`.

### Step 5: Logins and invitations (extends the existing logins feature)
A panel (not a CSV): preview of the employees WITHOUT a login (the existing `/logins/candidates`: roles the rules would give, and issues `NO_EMAIL`, `NO_ROLE_RULE`, `UNKNOWN_ROLE`, `EMAIL_IN_USE`, ...) with counts ready / blocked by reason; a button **Create logins and send invitations** that works through the employees page by page in the background (existing paging `afterEmployeeId`/`limit`), then shows the result (created, skipped, failed with the reason per person) and a CSV download of that result WITHOUT any password or token.
- Invitation: after a login is created, send the person an invitation through NMS (event/template code e.g. `ORG_LOGIN_INVITATION`, origin: source service `uam`, template code, triggering user = the admin, entity id = the employee, correlation id; CLAUDE.md audit rules) containing a one-time, time-limited (default 72 h, a property) link to set their own password; built on the EXISTING reset-password mechanism if it has a link/token flow, else report back what exists before inventing one. The email must not contain a password. The account stays unusable until the link is used.
- New endpoint `POST /api/v1/uam/org-structure/logins/invitations` body `{ employeeIds | unitId, afterEmployeeId, limit }` (send or RESEND to employees that have a login and have not yet signed in), privilege `ORG_LOGIN_INVITATION_CREATE`; creating logins keeps its existing privilege. Track the last invitation per employee (`invited_at`, `invitation_status`) in a new migration V22 so a second run never double-sends and 'Resend invitation' is an explicit action; cap per call; rate-limit sending (bounded executor/queue, idempotent).
- Safety: never invite an address on an example/test domain (`example.com`, `example.org`, `example.net`, `test`, `invalid`, `localhost`) - report `EMAIL_NOT_DELIVERABLE` and skip, because the sample files use fake addresses and a bounce storm would hurt the sender reputation; the preview shows how many invitations will be sent and the confirm button states that number.
- Tenant rules as before (organization from the token, membership added, role rules per organization).
