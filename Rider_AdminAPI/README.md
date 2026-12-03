# Rider Admin API

Spring Boot 3.3 + MongoDB backend for the rider Admin Panel.

## Tech Stack

| Layer       | Technology              |
|-------------|------------------------|
| Framework   | Spring Boot 3.3.4      |
| Language    | Java 21                |
| Database    | MongoDB                |
| Auth        | JWT (HS256) + TOTP 2FA |
| Build       | Gradle 8.8             |
| Storage     | AWS S3                 |
| Payments    | Razorpay               |
| Push        | Firebase FCM           |

## Project Structure

```
src/main/java/com/rider/admin/
├── auth/              # JWT login, 2FA, password change
├── adminuser/         # Admin user management + RBAC
├── driver/            # Driver lifecycle + KYC
├── vendor/            # Vendor approval + portal
├── vehicle/           # Fleet management
├── ride/              # Ride history + fare override
├── finance/           # Earnings, payouts, disputes, invoices
├── fare/              # Fare config + geo zones
├── support/           # Tickets, messages, refunds, customer/driver help desk
├── notification/      # Push/SMS/in-app broadcasts
├── analytics/         # KPI dashboards + reports
├── audit/             # Immutable admin action logs
├── surge/             # Surge pricing overrides
├── dashboard/         # Real-time summary
├── webhook/           # Razorpay + notification callbacks
└── shared/            # JWT, security, CORS, exceptions, base repo
```

## API Base URL

All endpoints are under `/api/v1/...`

## Roles & Permissions

| Role         | Access                                          |
|--------------|-------------------------------------------------|
| SUPER_ADMIN  | Full access                                     |
| MANAGER      | Driver/vendor approval, KYC, vehicles           |
| ACCOUNTANT   | Payouts, earnings, disputes, invoices           |
| SUPPORT      | Tickets, refunds                                |
| AUDITOR      | Read-only audit logs + analytics                |

## Getting Started

### Prerequisites
- Java 21+
- MongoDB running on `localhost:27017`
- Gradle 8.8 (or use `./gradlew`)

### Run (dev)

```bash
./gradlew bootRun --args='--spring.profiles.active=dev'
```

On first run, a super admin is bootstrapped:
- Email: `admin@rider.com`
- Password: `Admin@123456`

### Environment Variables (production)

There are no default secrets. `StartupSecretsValidator` refuses to start (naming the property, never the value) when `JWT_SECRET`, `RIDER_INTERNAL_SERVICE_TOKEN` or `GATEWAY_FORWARD_KEY` is blank, shorter than 32 bytes or a known placeholder, unless the `local`, `dev` or `test` profile is active (the dev profile supplies dev-only placeholders).

```
MONGO_URI=mongodb://...
JWT_SECRET=<64+ char secret>                  # required, >=32 bytes, shared platform secret (no default)
RIDER_INTERNAL_SERVICE_TOKEN=<32+ char token> # required, must equal the downstream services' token
GATEWAY_FORWARD_KEY=<32+ char key>            # required, must equal Rider_DMS's GATEWAY_FORWARD_KEY
RAZORPAY_WEBHOOK_SECRET=<secret>              # required for /api/v1/admin/webhooks/razorpay; without it the endpoint answers 503
AWS_ACCESS_KEY=...
AWS_SECRET_KEY=...
RAZORPAY_KEY_ID=...
RAZORPAY_KEY_SECRET=...
FCM_CREDENTIALS_PATH=firebase-service-account.json
MAIL_USERNAME=...
MAIL_PASSWORD=...
ONBOARDING_SERVICE_URL=http://onboarding:9112  # Rider_OnboardingService, asked which drivers finished onboarding (BGV column)
```

## Driver background verification (BGV)

A driver's BGV shows **completed** once Rider_OnboardingService approved them through every review step (documents, then
final approval). Onboarding owns that fact: the driver list and page ask its internal
`/api/v1/internal/submissions/approved-subjects` (a short-lived shared-secret JWT with role `SERVICE`, organization in
`X-Tenant-Id`) for the rows still pending, and keep no copy. **Cleared** is still an admin's manual Clear BGV. While
onboarding cannot answer, those rows say **unknown** rather than a pending that may be wrong. Onboarding never calls AdminAPI.

## Key Endpoints

| Method | Path                              | Description          |
|--------|-----------------------------------|----------------------|
| POST   | /api/v1/auth/login                | Admin login          |
| GET    | /api/v1/admin/drivers/pending     | Pending KYC drivers  |
| POST   | /api/v1/admin/drivers/{id}/approve| Approve driver       |
| GET    | /api/v1/admin/vendors             | List vendors         |
| GET    | /api/v1/admin/rides               | Ride history         |
| POST   | /api/v1/admin/payouts/initiate    | Bulk payout          |
| GET    | /api/v1/admin/analytics/summary   | Platform KPIs        |
| GET    | /api/v1/admin/audit-logs          | Admin action logs    |

## Support tickets and the help desk

AdminAPI owns support tickets (Mongo `support_tickets`, or the jsonb table in Postgres mode; Flyway V4 adds the
help-desk indexes). Staff work them through `/api/v1/admin/support/**` (privileges 220-228); customers and drivers use
the help desk below (privileges 1136-1140 `HELPDESK_TICKET_*`, routed by the gateway unchanged, granted to no role but
SUPER_ADMIN until an admin grants them to the customer and driver roles). Rider_CustomerService's old ticket API is
deprecated.

| Method | Path | Description |
|---|---|---|
| POST | /api/v1/helpdesk/tickets | Open a ticket `{subject, category (RIDE, PAYMENT, ACCOUNT, SAFETY, OTHER), message, rideId?}`, 201 |
| GET | /api/v1/helpdesk/tickets?page=&size= | My tickets, newest first, size max 50: `{items, page, size, total}` |
| GET | /api/v1/helpdesk/tickets/{ticketId} | One of my tickets (404 when not mine) |
| GET | /api/v1/helpdesk/tickets/{ticketId}/messages | Thread `[{id, sender (REQUESTER, SUPPORT), senderName, body, createdAt}]`, internal notes never included; clears `unreadForRequester` |
| POST | /api/v1/helpdesk/tickets/{ticketId}/messages | Reply `{body}` (1..2000), 201; closed ticket 409 `TICKET_CLOSED`; reopens a RESOLVED ticket |

- The requester is the token: subject = requester id, organization = `tenantId` claim, type DRIVER if the roles hold
  DRIVER, else CUSTOMER if they hold CUSTOMER. Anyone else, or a token without an organization, gets 403
  `HELPDESK_REQUESTER_NOT_ALLOWED`. A requester only reaches tickets with their own id in their own organization.
- Every answer uses the usual envelope `{status, data, message?, errorCode?, timestamp}`.
- Staff: the list and detail show app tickets too, limited to the session organization plus tickets stored before
  organizations. `POST /api/v1/admin/support/tickets/{id}/messages` takes `{messageText, internal?}`; a visible reply
  sets `unreadForRequester` and sends NMS event `SUPPORT_TICKET_REPLY` (origin `rider-admin`, entity `SUPPORT_TICKET`,
  correlation id, to the requester's user id; NMS needs active templates for that event). A failed notification is
  logged and never fails the reply. Escalation notes and `internal: true` messages are staff-only.
- One-off copy of the old Customer service tickets: `ops/migrate-support-tickets-from-customer-service.sh`
  (`export`, then `import-mongo` or `import-postgres`, then `verify-*`; safe to re-run, see the script header).

## Audit outbox

Admin actions (approve, payout, config change) are must-not-lose audit. `AuditService.log` redacts the event and
writes it to a durable outbox (`audit_outbox`; Mongo collection or Postgres table `V3__audit_outbox.sql`, chosen by
`rider.admin.persistence.type` like the other repositories). A scheduler (every `rider.admin.audit.publish-interval-ms`,
default 2000) drains due rows in batches to `POST /api/v1/audit/internal/events` through the resilient client; only
the instance holding the single-row DB lease (`audit_outbox_lease`) drains, and rows are deleted only after a 2xx
(the ingest is idempotent on `eventId`). Failed rows stay with exponential backoff. An outbox write failure never
fails the admin action (ERROR log + `rider.admin.audit.outbox.enqueue.failed`).

| Property (`rider.admin.audit.outbox.*`) | Default | Meaning |
|---|---|---|
| `max-rows` | 100000 | Cap on waiting rows; beyond it new events are refused with an ERROR log and `...outbox.overflow` metric |
| `retention` | 30d | Older undelivered rows are removed with an ERROR log and `...outbox.expired` metric |
| `batch-size` / `max-batches-per-run` | 100 / 20 | Ingest batch size (max 500) and batches per run |
| `backoff-base` / `backoff-max` | 5s / 15m | Retry delay doubles per attempt up to the cap |
| `lease-duration` | 60s | Drain lease; must exceed the longest run |

Alert on the `overflow`, `expired` and `delivery.failed` counters.
