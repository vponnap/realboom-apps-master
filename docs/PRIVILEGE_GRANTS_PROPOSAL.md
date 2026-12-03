# Proposed role grants for privileges 698 to 722 and the newly enforced admin actions

**Proposal only.** Nothing here has been applied. Role grants live in the database; apply them in Rider_Web under Access Management > Roles (edit the role, tick the privileges) while signed in as SUPER_ADMIN. SUPER_ADMIN already holds everything. Adjust the role names to what UAT actually has, and have the owner of each area confirm before production.

Roles below are the built-in staff roles: MANAGER, ACCOUNTANT, SUPPORT, AUDITOR.

| Privileges | MANAGER | ACCOUNTANT | SUPPORT | AUDITOR |
|---|---|---|---|---|
| 698 `LOCATION_DRIVERS_LIVE_READ` (fleet map) | yes | no | yes | yes |
| 699 `CUSTOMER_ADMIN_LIST`, 700 `_READ`, 722 `_STATS` | yes | no | yes | yes (read only) |
| 701 `CUSTOMER_ADMIN_BLOCK`, 702 `_UNBLOCK` | yes | no | yes | no |
| 703 to 706 train report jobs (create, list, read, download) | yes | yes | no | yes (list, read, download only) |
| 707 `CLIENT_ROTATE_SECRET`, 708/709 device trust/block, 710 `USER_MFA_DISABLE`, 711 `REFRESH_TOKEN_PRINCIPAL_DELETE` | no | no | no | no (SUPER_ADMIN only; security-sensitive) |
| 712 to 714 pricing geo-zone create/update/delete | yes | no | no | no |
| 715 to 720 search re-index (UAM, NMS, DMS) | no | no | no | no (operator who runs the backfill; SUPER_ADMIN is enough) |
| 721 `ADMIN_PAYMENT_REFUND` | yes | yes | no | no |
| 697 `PLATFORM_ELEVATED_ACCESS` | yes | yes | no | no |

## Existing admin actions that are now enforced (section 3.2 of the deployment checklist)

| Area | Privileges | MANAGER | ACCOUNTANT | SUPPORT | AUDITOR |
|---|---|---|---|---|---|
| Admin users | `ADMIN_USER_CREATE/UPDATE/DELETE/TOGGLE_STATUS` | yes | no | no | no |
| Drivers | `ADMIN_DRIVER_APPROVE/REJECT/SUSPEND/REACTIVATE/BGV_CLEAR` | yes | no | no | no |
| Vendors | `ADMIN_VENDOR_APPROVE/REJECT/SUSPEND` | yes | no | no | no |
| Vehicles | `ADMIN_VEHICLE_CREATE/VERIFY/ACTIVATE/DEACTIVATE/UPDATE_LOCATION` | yes | no | no | no |
| Pricing and surge | `ADMIN_FARE_CONFIG_CREATE`, `ADMIN_SURGE_ZONE_OVERRIDE_SET/CLEAR` | yes | no | no | no |
| Money | `ADMIN_PAYOUT_INITIATE`, `ADMIN_DISPUTE_RESOLVE`, `ADMIN_INVOICE_GENERATE`, `ADMIN_PAYMENT_CREATE/CHECK_STATUS/SUBMIT/LIST` | yes | yes | no | no |
| Rides | `ADMIN_RIDE_OVERRIDE_FARE/FORCE_COMPLETE/REASSIGN/CANCEL/OVERRIDE_CANCELLATION_FEE` | yes | no | yes (reassign, cancel only) | no |
| Support | `ADMIN_SUPPORT_TICKET_*`, `ADMIN_SUPPORT_REVIEW_CONFIRM/REOPEN`, `ADMIN_SUPPORT_REFUND_INITIATE` | yes | refund only | yes (not refund) | no |
| Notifications | `ADMIN_NOTIFICATION_SEND/CANCEL/TEMPLATE_CREATE_ADMIN` | yes | no | send only | no |
| Settings | `ADMIN_SETTINGS_UPDATE` | no | no | no | no (SUPER_ADMIN only) |

Reads (`ADMIN_READ`) are unchanged.

## How to apply and check
1. Sign in as SUPER_ADMIN, open Access Management > Roles, edit each role and tick the rows above.
2. Sign in as a user in that role (privileges are read at sign-in, so sign out and in): the screens and buttons it may use appear, others are hidden, and a hidden action called directly returns 403.
3. Anything missing shows up as a 403 or a hidden button for that role; add it here and in the role.
