# UAM feature enhancements

What is left to build in the identity and organization service (Rider_UAM) and its admin screens. Current self-assessment: about **6.5 / 10** for enterprise use; the items below are what moves it toward 8. Size: S = days, M = 1-2 weeks, L = several weeks. No dates are committed.

## 1. Enterprise identity and governance

| # | Enhancement | Why | Size |
|---|---|---|---|
| 1.1 | Per-organization SSO (SAML 2.0 and OIDC) | Large customers require their own identity provider; only Google sign-in exists | L |
| 1.2 | SCIM 2.0 user provisioning and de-provisioning | Joiner/mover/leaver from HR or the identity provider without manual work | L |
| 1.3 | MFA policy per organization (required, by role, remember-device) | MFA records exist but enforcement is not configurable per organization | M |
| 1.4 | Attribute-based and field-level authorization | Access is role → privilege only; some rules need "own department", "own records", field masking | L |
| 1.5 | Approval workflow for sensitive changes (grant privilege, create admin role, assign SUPER_ADMIN) | Four-eyes control; today a privileged user can act alone | M |
| 1.6 | Periodic access review / recertification | Managers confirm who still needs which role; export for auditors | M |
| 1.7 | Role templates and a simplified privilege catalog | About 890 flat privileges are hard to reason about; the View/Manage picker helps but there are no reusable templates | M |
| 1.8 | Self-service data export and erasure (DPDP / GDPR) | Compliance; no per-user export or erasure flow exists | M |
| 1.9 | Key rotation for signing keys and service tokens | Rotation is manual today | S |
| 1.10 | Threat model and an external penetration test | None recorded | M |
| 1.11 | Session and device management for administrators (kill all sessions of a user, trusted-device policy) | Partly present; needs an admin-facing policy screen | S |
| 1.12 | Brute-force and credential-stuffing controls beyond OTP (IP reputation, CAPTCHA step-up) | Gateway rate limits only | M |

## 2. Organization and data scope

| # | Enhancement | Why | Size |
|---|---|---|---|
| 2.1 | **Server-side enforcement of department scope in search** | Department scoping of the Users list is a screen-side filter; the Search API only enforces organization. Needs the caller's allowed department ids forwarded (gateway header or a signed claim) and enforced in `TenantScopedSearch` | M |
| 2.2 | Department scope on more lists (roles, org login candidates, audit, wallet journals, matrimony customers/agents) | Only org structure, employees and Users list are covered | M |
| 2.3 | Users with several departments | The index stores the primary department only; a person in two departments is matched on one | S |
| 2.4 | More data-scope modes (department only, department and below, self, custom groups) | Today the choices are the whole organization or own department and below | M |
| 2.5 | Application access reviewed per organization subscription | Organization admin role opens every registered application; when subscription enforcement is switched on, filter by subscription at token time | S |
| 2.6 | Backfill job and screen for existing organization admins, with a result report | The startup refresh runs silently; admins have no screen to see it | S |
| 2.7 | Organization settings screen (data scope, support details, branding, default language, time zone) | Settings are scattered across the create form and Config | M |
| 2.8 | Bootstrap super admin: require a phone and re-place the account in the platform organization | Startup warns that `admin@rider.com` cannot be placed because it has no phone | S |
| 2.9 | Assign the platform `SUPER_ADMIN` role only through an approval (see 1.5) | Guarded by a rule today, but not audited as a distinct action | S |
| 2.10 | Per-organization custom domain and login branding | Single hostname today | M |

## 3. UAM platform and quality

| # | Enhancement | Why | Size |
|---|---|---|---|
| 3.1 | Single persistence mode | Mongo and Postgres dual support doubles tests and migrations | L |
| 3.2 | Fix `FlywayMigrationValidationTest` | Known failure in this environment hides real regressions | S |
| 3.3 | Faster start-up | About two minutes in current logs | M |
| 3.4 | Load tests for login, token refresh and search | None recorded | M |
| 3.5 | One helper for the organization admin role code | The rule is repeated in a few places | S |
| 3.6 | Native-speaker review of the new translations | Written by AI | M |
| 3.7 | Per-organization metrics and a support dashboard | Hard to see one organization's problems | M |

## 4. Deploy and verify (UAM)

1. Both `privilege.json` copies (UAM and Gateway) must stay identical. New id this period: 886 `ORGANIZATION_ADMIN_CREATE`.
2. Restart UAM so the organization admin refresh and membership backfill run, then run the search re-index once so users get their applications and departments.
3. Set `railcab.uam.organization-admin.login-url` so the administrator welcome email carries a sign-in link.
4. Organization admins must sign in again to pick up new application access in their token.
