# Workflow: go-live checklist

Everything here was built and tested locally. Nothing has run against a real environment yet, so treat the first
deployment as the end-to-end test and keep this list open while you do it.

## 1. What changes, and the deploy order

Deploy in this order (each depends on the one before it being up):

1. **Rider_UAM** and **Rider_ApiGateway**. Both carry the same updated `privilege.json` (578 entries; the two copies must stay identical).
2. **Rider_NMS**. It seeds default templates for the new events on start (see section 5).
3. **Rider_WorkflowService**. It creates two small tables on start (`workflow_definition_proposals`, `workflow_locks`).
4. **Rider_OnboardingService**. It runs Flyway migrations V3 (return reason) and V4 (ticket numbers) on start.
5. **Rider_Web**, then rebuild and publish the **Driver** and **Customer** apps.

## 2. Before you deploy

- [ ] **Back up** the Workflow and Onboarding databases.
- [ ] **Try migration V4 on a copy of the Onboarding data first.** It numbers every existing submission, in creation order, using a sequence. It has only been checked by reading, not run on Postgres.
- [ ] The Workflow database user can `CREATE TABLE` (it needs to once, on first start).
- [ ] Workflow's `JWT_SECRET` is **exactly** UAM's.
- [ ] Your front proxy forwards `X-Real-IP` / `X-Forwarded-For` (real client IP for Active devices) and allows request bodies of at least 10 MB (task attachments).
- [ ] `GATEWAY_FORWARD_KEY` is set on Workflow to the same value Rider_DMS uses (task attachments).

## 3. Configuration

### Rider_WorkflowService

| Variable | Default | What it does |
|---|---|---|
| `JWT_SECRET` | required | Must equal UAM's |
| `UAM_SERVICE_URL` | empty (find UAM by Eureka name `RIDER-UAM`) | Host, or host + `/api/v1/uam` |
| `NMS_SERVICE_URL` | empty (Eureka `RIDER-NMS`) | Notifications |
| `DMS_SERVICE_URL`, `GATEWAY_FORWARD_KEY` | empty (Eureka `RIDER-DMS`) | Task attachments |
| `WORKFLOW_WEB_BASE_URL` | `https://rider.thebridaldesire.com` | Link inside notification messages |
| `WORKFLOW_NOTIFICATIONS_ENABLED` | `true` | `false` switches all workflow notifications off |
| `WORKFLOW_NOTIFICATION_DEFAULT_CHANNELS` | `IN_APP,FCM_PUSH` | For steps that name none (`EMAIL`, `SMS`, `WHATSAPP`, `FCM_PUSH`, `IN_APP`) |
| `WORKFLOW_DEFAULT_REMIND_BEFORE` / `WORKFLOW_DEFAULT_REPEAT_EVERY` | empty | ISO durations, e.g. `PT2H`, `PT4H` |
| `WORKFLOW_NOTIFICATION_MAX_REPEATS` | `10` | Most overdue notices one task gets |
| `WORKFLOW_OVERDUE_SCAN_MS` | `300000` | How often deadlines are checked (one instance at a time) |
| `WORKFLOW_DEFINITION_DEPLOY_ROLES` | `SUPER_ADMIN` | Who may change flows |
| `WORKFLOW_DEFINITION_REQUIRE_NOTE` | `true` | A deploy needs a change note |
| `WORKFLOW_DEFINITION_REQUIRE_APPROVAL` | `false` | A second person must approve flow changes |
| `WORKFLOW_DEFINITION_ALLOW_SELF_APPROVAL` | `false` | Let the proposer approve their own change |
| `WORKFLOW_MAX_UPLOAD` | `10MB` | Attachment size (the document store's own limit is 10 MB) |

### Rider_OnboardingService

| Variable | Default | What it does |
|---|---|---|
| `ONBOARDING_NOTIFICATIONS_ENABLED` | `true` | Applicant notifications |
| `ONBOARDING_NOTIFICATION_CHANNELS` | `EMAIL,SMS` | `EMAIL`, `SMS`, `WHATSAPP` (from the form), `FCM_PUSH`, `IN_APP` (only after approval) |
| `NMS_SERVICE_URL` | empty (Eureka) | |
| `ONBOARDING_WORKFLOW_ANSWER_VARIABLES` | empty | Form field keys passed to the flow as `answer_<key>` (for routing). Empty means no personal data is copied |

## 4. Permissions

A **super admin** gets the new permissions automatically. Any other staff role needs them granted in
**Access Management → Roles**, or those actions answer 403:

`WORKFLOW_TASK_CLAIM`, `WORKFLOW_TASK_RELEASE`, `WORKFLOW_TASK_REASSIGN`, `WORKFLOW_TASK_COMMENT_CREATE`,
`WORKFLOW_TASK_COMMENT_LIST`, `WORKFLOW_TASK_ATTACHMENT_CREATE`, `WORKFLOW_TASK_ATTACHMENT_LIST`,
`WORKFLOW_ATTACHMENT_DOWNLOAD`, `WORKFLOW_INSTANCE_TIMELINE_READ`, `WORKFLOW_INSTANCE_BY_REFERENCE_READ`,
`WORKFLOW_INSTANCE_RETURN`, `WORKFLOW_REPORT_READ`, and the `WORKFLOW_DEFINITION_*` group (list, read, graph read,
validate, preview, deploy, settings read, migrate, and the proposal permissions).

Reviewers who use Onboarding Reviews also need whatever they already had for approve and reject. Note: the existing
approve/reject entries are declared with an operation that never matches a POST, so those two paths are in practice
protected by the broader onboarding admin permission, not by their own entries.

## 5. Notification templates (NMS)

NMS seeds default templates for these events, on five channels each (in-app, push, email, WhatsApp, SMS), the first
time it starts. Open **Communication Templates** and check they are there and **active**:

- Staff: `WORKFLOW_TASK_ASSIGNED`, `WORKFLOW_TASK_REASSIGNED`, `WORKFLOW_TASK_DUE_SOON`, `WORKFLOW_TASK_OVERDUE`
- Applicant: `ONBOARDING_RECEIVED`, `ONBOARDING_RETURNED`, `ONBOARDING_APPROVED`, `ONBOARDING_REJECTED`

WhatsApp and SMS providers normally require the wording of each template to be approved by them first (DLT for SMS,
Meta for WhatsApp). Until that is done, leave those channels out of the channel settings above, or the messages fail.
Email, push and in-app need no approval.

## 6. Smoke test (after deploying)

Run `scripts/workflow_smoke.py` for the Workflow API (see its header for the two values it needs), then do the rest by hand:

1. **Definitions:** Workflow → Definitions → open *Onboarding two-step review*. The "Step settings" panel, change history and diagram show. Set a deadline and a role on a step, click Check, Deploy (with a note). A new version appears in the change history.
2. **A real application:** submit a Driver application from the app. In Onboarding Reviews it appears with a reference (e.g. `DRV-2026-000001`). The applicant gets a "received" message.
3. **Return:** return it for correction with a reason. The app shows the reason on the form; fix it, resubmit. A second history entry appears (Onboarded Users → the user → Earlier review rounds).
4. **Approve through both steps:** the applicant gets an "approved" message and can log in.
5. **Roles:** sign in as a non-super-admin reviewer who has only some of the permissions; confirm what they can and cannot do matches what you granted.
6. **Reports:** Workflow → Reports shows the requests; Export CSV opens in a spreadsheet.
7. **Overdue:** set a step's deadline to 1 minute on a test flow, wait for the next check (`WORKFLOW_OVERDUE_SCAN_MS`), confirm the overdue notice arrives once, and that a repeat only arrives if you set one.
8. **Two instances (if you run them):** while both are up, confirm one overdue notice per task, not two.

## 7. Watch these log lines

| Line | Means |
|---|---|
| `workflow.notification.failed`, `onboarding.notification.failed` | NMS could not be reached or refused a message (the workflow itself is unaffected) |
| `workflow.lock.failed` | The database lease check failed; that round of the overdue check is skipped |
| `workflow.migration` | Running requests were moved to a newer flow version |
| `workflow.definition.deployed / proposed / approved / rejected` | Who changed a flow, and when |
| `workflow.task.auto-reassigned` | A task was handed on automatically because it went overdue |
| `Privilege denied` (gateway) | A role is missing a permission from section 4 |

## 8. Rolling back

- The Onboarding migrations only **add** a column / a sequence; leaving them in place under the old code is harmless.
- The two new Workflow tables are unused by older code and can stay.
- Flows are versioned: to undo a flow change, open the earlier version in the change history, copy its XML, and deploy it as a new version. Requests already running keep the version they started on unless you move them.
- Switch off notifications without a redeploy: `WORKFLOW_NOTIFICATIONS_ENABLED=false`, `ONBOARDING_NOTIFICATIONS_ENABLED=false`.

## 9. Known limits

- "Quorum" is built into the *three reviewers, any two* template (all three must decide before it resolves); there is no general "N of M, finish early".
- A flow can only use start/end events, user tasks, gateways and flows (no scripts or service calls), by design.
- Existing requests approved before this release show their steps but not always who decided.
- The six non-English translations of the new text have not been reviewed by a native speaker.
- There are no dashboards or alerts on Workflow yet; use the log lines above.
