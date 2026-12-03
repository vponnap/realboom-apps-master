# Privilege catalog audit: endpoints the gateway does not protect

Generated 2026-10-06 by comparing every controller endpoint with `privilege.json` (the gateway and UAM copy).

**What this means.** The gateway decides the HTTP method from a privilege entry's `operation`: CREATE = POST, READ/LIST = GET, UPDATE = PUT or PATCH, DELETE = DELETE. If a path is in the catalog but the request's method matches none of its entries, the gateway lets the request through as "authenticated only" (no privilege needed). The lines below are endpoints in that situation, for example a POST registered as UPDATE.

**Why it was not bulk-fixed.** Correcting the operation makes the gateway start requiring the privilege on those calls. Roles that use them today but were never granted the privilege (for example the customer and driver mobile apps calling ride accept, cancel and start) would get 403 the moment this ships. The fix needs a rollout: grant the privileges to the right roles first, then correct the catalog, service by service. Webhook endpoints (`/webhook`, `/webhooks/...`) are public by design and should be left out of the catalog rather than corrected.

```
rider-payment: 20 catalog entries, 26 controller endpoints, 5 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/drivers/{}/incentives/calculate   catalog ops for that path: ['READ']
    POST /api/v1/payments/webhook   catalog ops for that path: ['UPDATE']
    POST /api/v1/payments/{}/refund   catalog ops for that path: ['UPDATE']
    POST /api/v1/split-fare/{}/participants/{}/pay   catalog ops for that path: ['UPDATE']
    POST /api/v1/wallet/topup/webhook   catalog ops for that path: ['UPDATE']
rider-ride: 32 catalog entries, 34 controller endpoints, 13 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/rides/scheduled/{}/cancel   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/accept   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/assign-driver   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/call/answer   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/call/decline   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/call/end   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/cancel   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/complete   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/driver-arrived   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/driver-arriving   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/location   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/payment-result   catalog ops for that path: ['UPDATE']
    POST /api/v1/rides/{}/start   catalog ops for that path: ['UPDATE']
rider-customer: 30 catalog entries, 34 controller endpoints, 0 endpoint(s) on a catalogued path whose HTTP method matches no entry
rider-pricing: 9 catalog entries, 15 controller endpoints, 3 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/pricing/estimate   catalog ops for that path: ['READ']
    POST /api/v1/pricing/promo/validate   catalog ops for that path: ['READ']
    POST /api/v1/pricing/quote/verify   catalog ops for that path: ['READ']
rider-dispatch: 13 catalog entries, 16 controller endpoints, 3 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/dispatch/offers/{}/accept   catalog ops for that path: ['UPDATE']
    POST /api/v1/dispatch/offers/{}/decline   catalog ops for that path: ['UPDATE']
    POST /api/v1/drivers/{}/status   catalog ops for that path: ['UPDATE']
rider-location: 10 catalog entries, 8 controller endpoints, 0 endpoint(s) on a catalogued path whose HTTP method matches no entry
rider-workflow: 38 catalog entries, 38 controller endpoints, 1 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/workflow/tasks/{}/complete   catalog ops for that path: ['UPDATE']
rider-onboarding: 18 catalog entries, 24 controller endpoints, 6 endpoint(s) on a catalogued path whose HTTP method matches no entry
    GET /api/v1/onboarding/{}/submissions/{}   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/onboarding-reviews/{}/approve   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/onboarding-reviews/{}/reject   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/onboarding-types/{}/schemas/{}/publish   catalog ops for that path: ['UPDATE']
    POST /api/v1/internal/workflow-callback   catalog ops for that path: ['UPDATE']
    POST /api/v1/onboarding/{}/submissions/{}/submit   catalog ops for that path: ['UPDATE']
rider-train: 61 catalog entries, 71 controller endpoints, 0 endpoint(s) on a catalogued path whose HTTP method matches no entry
uam: 75 catalog entries, 102 controller endpoints, 3 endpoint(s) on a catalogued path whose HTTP method matches no entry
    DELETE /api/v1/uam/principals/{}/refresh-tokens   catalog ops for that path: ['LIST']
    DELETE /api/v1/uam/users/{}/sessions   catalog ops for that path: ['LIST', 'READ']
    GET /api/v1/uam/user-preferences   catalog ops for that path: ['CREATE']
admin: 142 catalog entries, 103 controller endpoints, 29 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/admin/admin-users/{}/toggle-status   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/disputes/{}/resolve   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/onboarding/verify-otp   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/{}/approve   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/{}/bgv-clear   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/{}/reactivate   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/{}/reject   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/drivers/{}/suspend   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/fare/calculate   catalog ops for that path: ['READ']
    POST /api/v1/admin/rides/{}/cancel   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/rides/{}/force-complete   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/rides/{}/override-fare   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/rides/{}/reassign   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/reviews/{}/confirm   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/reviews/{}/reopen   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/tickets/{}/assign   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/tickets/{}/escalate   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/tickets/{}/request-resolution-review   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/support/tickets/{}/resolve   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/surge/zones/{}/override   catalog ops for that path: ['DELETE', 'UPDATE']
    POST /api/v1/admin/vehicles/{}/activate   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vehicles/{}/deactivate   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vehicles/{}/update-location   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vehicles/{}/verify   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vendors/{}/approve   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vendors/{}/reject   catalog ops for that path: ['UPDATE']
    POST /api/v1/admin/vendors/{}/suspend   catalog ops for that path: ['UPDATE']
    POST /api/v1/webhooks/notifications   catalog ops for that path: ['UPDATE']
    POST /api/v1/webhooks/razorpay   catalog ops for that path: ['UPDATE']
dms: 12 catalog entries, 10 controller endpoints, 3 endpoint(s) on a catalogued path whose HTTP method matches no entry
    GET /api/v1/documents/metadata/{}/rupload   catalog ops for that path: ['UPDATE']
    POST /api/v1/documents/metadata/search   catalog ops for that path: ['READ']
    POST /api/v1/documents/metadata/{}/download-url   catalog ops for that path: ['READ']
nms: 36 catalog entries, 32 controller endpoints, 1 endpoint(s) on a catalogued path whose HTTP method matches no entry
    POST /api/v1/nms/events/reset-defaults   catalog ops for that path: ['UPDATE']
TOTAL method/operation mismatches: 67
```


## Update 2026-10-09: admin actions are open because of the URL shape, not only the method

Checked by sending AdminWeb's real requests through the real gateway filter and the real `privilege.json` as a caller with no privileges (`Rider_ApiGateway/src/test/.../AdminWebClientCoverageTest.java`).

- **GET calls on admin screens** (`/api/v1/admin/rides`, `/drivers`, ...) are protected only by the catch-all `ADMIN_READ` entry.
- **The POST actions AdminWeb sends under `/api/v1/admin/...`** (suspend or approve a driver, cancel a ride, resolve a ticket, verify a vehicle, approve a vendor, ...) match **no** entry at all, so any signed-in user can call them. The filter drops the `admin` service prefix and projects `/api/v1/admin/drivers/x/approve` to `/api/v1/drivers/x/approve`, while the catalog stores `/api/v1/admin/drivers/{id}/approve`. The same request sent as `/api/admin/v1/admin/drivers/x/approve` is correctly protected by `ADMIN_DRIVER_APPROVE`, so the entries are right for that URL shape and AdminWeb sends a different one.
- **Done (option 1, writes only):** the `apipath` of 41 admin write entries (create, update, delete, approve, cancel, ...) was rewritten to the projected form (`/api/v1/admin/drivers/{id}/approve` became `/api/v1/drivers/{id}/approve`) and the `operation` of the ones that did not match their controller's HTTP method was corrected. Every AdminWeb build (production, development, both customer variants) sends `/api/v1/admin/...`, so these are now enforced; `AdminWebClientCoverageTest` proves 43 staff calls are denied for a caller with no privileges. GET entries were left alone, so reads stay under `ADMIN_READ` and no read screen can start returning 403.
- **Before deploying:** grant the affected privileges to the staff roles (staff roles are created by a SUPER_ADMIN, so their grants live in the database, not in code); until then only SUPER_ADMIN can perform these actions.
- Left unchanged on purpose: the two webhook entries (external callers, no roles), the driver and vendor sign-up entries, device-token, auth, in-app notification, workflow-callback and document entries (self-service or public), `ADMIN_FARE_CALCULATE` (covered by the `ADMIN_FARE_MANAGE` wildcard) and the reads.
- **Still to verify against a running stack:** the gateway forwards `/api/v1/admin/fare/config` to AdminAPI as `/api/v1/fare/config` (the `admin` service prefix is dropped), but AdminAPI's controllers declare `/api/v1/admin/fare`. One of the two is stale. Check one AdminWeb action in UAT (browser Network tab: the request URL and whether it succeeds). If AdminWeb is in fact reached through a double `admin` path, revert the path rewrite (the operation corrections can stay).

## Update 2026-11-09: DMS download link fixed

`POST /api/v1/dms/documents/metadata/{id}/download-url` was catalogued only as `READ`, so the gateway let the POST through
without a privilege check (DMS still checked owner/role itself). Privilege 394 `DMS_DOCUMENT_DOWNLOAD_URL` now has operation
`CREATE`, matching the method; its id and name are unchanged, so roles that hold it keep it. As a `CREATE` it counts as
**Manage** in the role builder: a role that should open documents but only has View on DMS needs it granted explicitly.
The other two DMS mismatches above (`GET .../rupload`, `POST .../metadata/search`) remain.
