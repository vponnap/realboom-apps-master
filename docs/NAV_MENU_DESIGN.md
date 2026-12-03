# Sidebar menu design: three steps

The Rider_Web sidebar (`Rider_Web/src/app/layout/nav-items.constants.ts`, areas in `nav-areas.constants.ts`) groups
every area into three steps. A section with no visible item is hidden, so each user sees only the steps and screens
their privileges unlock. Nothing here depends on role names: a "persona" below is only a typical set of privileges.

- **Step 1 Access**: who can sign in and what they may do (users, roles, organization structure, people).
- **Step 2 Configuration**: set-up done once and changed rarely (organization, operating model, franchises, places, plans, platform config).
- **Step 3 Daily operations**: the everyday work (customers, activations, proposals, payments, reports, audit).

## Personas (by privileges held)

| Persona | Typical privileges (screen keys) | Sees |
|---|---|---|
| Agent | `view_matrimony_agent*`, `view_agent_wallet`, `view_agent_earnings`, `view_my_*` | Step 3 only: own desk, own wallet, own earnings |
| Franchise owner | `view_my_franchises`, `view_franchise_members`, `view_franchise_demand`, `view_franchise_ledger`, `view_matrimony_agent_proposals` | Step 1 franchise people, Step 2 franchise set-up, Step 3 ledger and proposals |
| Organization admin | `manage_org_structure`, `view_users`, `view_roles`, `view_setup_checklist`, `view_matrimony_platform_config`, `view_reports_dashboard` | Own organization in all steps (no cross-organization or platform screens) |
| Platform super admin | Every privilege | Everything, plus system config, system accounts, audit and readiness |

## Menu by step

### Access area

| Step | Section id | Items (in order) | Permission keys |
|---|---|---|---|
| 1 Access | `accessStep1Organization` | Org builder, Org chart, Org import | `manage_org_structure`, `view_org_chart`, `import_org_employees` |
| 1 Access | `accessStep3People` | Roles, Users, Org logins (hidden) | `view_roles`, `view_users`, `manage_org_logins` |
| 2 Configuration | `accessStep2Organization` | Organizations, Applications, API clients, Security policies, Setup checklist | `view_organizations`, `view_applications`, `view_api_clients`, `view_security_policies`, `view_setup_checklist` |
| 2 Configuration | `accessStep2System` | Onboarding forms, Templates, Events, Document types, Document lifecycle | `manage_onboarding`, `view_nms_templates`, `view_nms_events`, `view_document_types`, `view_document_lifecycle` |
| 2 Configuration | `accessStep4FranchiseSetup` | Franchise locations, demand, plans, packages | `view_franchise_locations`, `view_franchise_demand`, `view_franchise_plans`, `view_franchise_package_templates` |
| 2 Configuration | `accessStep5FranchiseMoney` | Fee schedule, Commission plans, Referral plans, Payout rules, Rule resolver | `view_franchise_fee_schedule`, `view_commission_plans`, `view_referral_plans`, `view_payout_rules`, `view_franchise_rule_resolver` |
| 2 Configuration | `accessStep6Franchises` | Franchises, Franchise members | `view_franchises`, `view_franchise_members` |
| 3 Daily | `accessDaily` | Onboarding reviews, Onboarded users, Payout approvals, Franchise ledger, Partner floats, Account statement | `manage_onboarding`, `view_payout_approvals`, `view_franchise_ledger`, `view_partner_floats`, `view_account_statement` |
| 3 Daily | `accessMine` | My franchises, earnings, payouts, wallet statement, float | `view_my_franchises`, `view_my_earnings`, `view_my_payouts`, `view_my_statement`, `view_my_float` |

Typical viewers: organization admin sees all of Step 1 and the organization/system parts of Step 2; franchise owner sees
`accessStep6Franchises` members, `accessStep4FranchiseSetup`, `accessDaily` ledger and `accessMine`; platform super admin sees all.

### Rider app (admin) area

| Step | Section id | Items | Permission keys |
|---|---|---|---|
| 1 Access | `adminStep1Access` | Drivers, Vendors | `approve_drivers`, `approve_vendors` |
| 2 Configuration | `adminSetup` | Config settings, Cities, Serviceability | `system_config`, `view_serviceability` |
| 2 Configuration | `adminStep2VehiclesFares` | Vehicle types, Fare engine | `view_vehicle_types`, `manage_fares` |
| 2 Configuration | `adminStep3AppContent` | Banners, FAQs, App versions | `manage_content` |
| 3 Daily | `adminOperations` | Dashboard, SOS, Rides, Ride disputes, Support | `view_dashboard`, `view_sos`, `view_rides`, `view_ride_disputes`, `resolve_disputes` |
| 3 Daily | `adminPeopleFleet` | Customers, Fleet, Fleet map | `view_customers`, `view_fleet`, `view_fleet_map` |
| 3 Daily | `adminFinance` | Finance, Analytics, Audit, Driver payouts, Offline handovers, Ledger check | `view_financials`, `export_reports`, `audit_logs`, `view_driver_payouts`, `record_offline_handover`, `view_ledger_check` |

Train: `trainSetup` (Step 2), `trainOperations` and `trainReconciliation` (Step 3).

### Matrimony area (matrimonial-web-ops remote)

| Step | Section id | Items | Permission keys |
|---|---|---|---|
| 2 Configuration | `matrimonySetup` | Platform config, Subscription plans, Operational settings | `view_matrimony_platform_config`, `view_matrimony_subscription_plans`, `view_matrimony_operational_settings` |
| 3 Daily | `matrimonyOperations` | Dashboard, Profile review, Photo verification, Activations, RM cases, Blocks, Payments | `view_matrimony_dashboard`, `view_matrimony_profile_review`, `view_matrimony_photo_verification`, `view_matrimony_activations`, `view_matrimony_rm_cases`, `view_matrimony_blocks`, `view_matrimony_payments` |
| 3 Daily | `matrimonyAgent` (my desk) | Agent dashboard, Add customer, Biodata, Proposals | `view_matrimony_agent`, `view_matrimony_agent_add_customer`, `view_matrimony_agent_biodata`, `view_matrimony_agent_proposals` |
| 3 Daily | `matrimonyInsights` | Reports, Insights, Match digest, Success stories | `view_matrimony_reports`, `view_matrimony_insights`, `view_matrimony_match_digest`, `view_matrimony_success_stories` |

An agent holds only the `matrimonyAgent` keys, so sees just "Step 3 · My desk".

### Wallet and Reports

Wallet: `walletAgent` (Step 1 Access, own wallet), `walletSetup` (Step 2), `walletOperations` (Step 3).
Reports: `reportsSetup` (Step 2), `reportsRun` (Step 3).

## Rule for placing a new screen

1. Does it decide who can sign in or what they may do (users, roles, structure, approving people)? Step 1.
2. Is it set up once and changed rarely (settings, plans, places, rules, templates)? Step 2.
3. Is it used day to day (records, queues, money movement, reports, audit)? Step 3. A user's own pages go in the area's "my/desk" section, also Step 3.
4. Add it to the existing section of that step and area; add a new section only if none fits. A new section needs: its id in `NavSection`, its area in `nav-areas.constants.ts`, its label (`Area · Step N · Name`) in all 7 `Rider_Web/src/assets/i18n/*.json` files under `nav.sections.*`, and an update to `nav-items.constants.spec.ts`.
5. Give the item a screen permission key mapped in `ROU_PERMISSION_PRIVILEGES`, never a role name. Items sit in the file in step order, because the sidebar prints a heading each time the section changes.
6. Labels are best-effort AI translations and need native-speaker review before production.

The landing page is the first landing path of an area the user can open (`APP_LANDING_PATHS` in `home.constants.ts`), falling back to the first visible page; it is decided by privileges only.
