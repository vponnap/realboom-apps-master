/**
 * The signed-in navigation menu: the single source of truth for the sidebar, the header's quick-navigate
 * search and the page title/breadcrumb, so a screen added here shows up in all three.
 * `label` and `section` are i18n keys (nav.items.* / nav.sections.*), resolved with the translate pipe.
 */

import { PENDING_REVIEWS_BADGE } from '../shared/services/pending-reviews.constants';

/** i18n keys for the sidebar section headings (also used by the header's quick-navigate). */
export type NavSection =
  | 'nav.sections.main'
  | 'nav.sections.account'
  | 'nav.sections.wallet'
  | 'nav.sections.walletAgent'
  | 'nav.sections.walletSetup'
  | 'nav.sections.walletOperations'
  | 'nav.sections.reports'
  | 'nav.sections.reportsSetup'
  | 'nav.sections.reportsRun'
  | 'nav.sections.matrimonyAgent'
  | 'nav.sections.matrimonySetup'
  | 'nav.sections.matrimonyOperations'
  | 'nav.sections.matrimonyInsights'
  | 'nav.sections.adminStep1Access'
  | 'nav.sections.adminSetup'
  | 'nav.sections.adminStep2VehiclesFares'
  | 'nav.sections.adminStep3AppContent'
  | 'nav.sections.adminOperations'
  | 'nav.sections.adminPeopleFleet'
  | 'nav.sections.adminFinance'
  | 'nav.sections.trainSetup'
  | 'nav.sections.trainOperations'
  | 'nav.sections.trainReconciliation'
  | 'nav.sections.qaAutomation'
  | 'nav.sections.accessStep1Organization'
  | 'nav.sections.accessStep2Organization'
  | 'nav.sections.accessStep2System'
  | 'nav.sections.accessStep3People'
  | 'nav.sections.accessStep4FranchiseSetup'
  | 'nav.sections.accessStep5FranchiseMoney'
  | 'nav.sections.accessStep6Franchises'
  | 'nav.sections.accessDaily'
  | 'nav.sections.accessMine'
  | 'nav.sections.foodDelivery'
  | 'nav.sections.developerTools';

export interface NavItem {
  path: string;
  icon: string;
  /** i18n key (nav.items.*), rendered via the translate pipe. */
  label: string;
  section: NavSection;
  permission: string | null;
  /** Stay highlighted on sub-routes too (e.g. /api-docs/java-doc/uam), not only on the exact path. */
  matchPrefix?: boolean;
  /** Live count shown next to the label; only 'pendingReviews' (maker-checker requests waiting for this user) exists. */
  badge?: typeof PENDING_REVIEWS_BADGE;
  /** Kept for routing, page titles and highlighting, but not listed in the sidebar or the quick-navigate search. */
  hidden?: boolean;
}

export const NAV_ITEMS: NavItem[] = [
  // Daily summary of the applications the user works in; the landing page after sign-in.
  { path: '/today', icon: 'bi-speedometer2', label: 'nav.items.today', section: 'nav.sections.main', permission: null },

  // The Applications hub: every application of the suite and what the user may open in each.
  { path: '/home', icon: 'bi-grid-1x2', label: 'nav.items.home', section: 'nav.sections.main', permission: null },

  // Hidden from the menu, still routable.
  { path: '/payments/make-payment', icon: 'bi-credit-card', label: 'nav.items.makePayment', section: 'nav.sections.main', permission: null, hidden: true },

  // Notes, to-dos, team tasks and handover notes.
  { path: '/workspace', icon: 'bi-journal-check', label: 'nav.items.workspace', section: 'nav.sections.main', permission: 'view_workspace' },

  // Daily work: what is waiting for the signed-in user.
  { path: '/admin/change-requests', icon: 'bi-patch-check', label: 'nav.items.changeRequests', section: 'nav.sections.main', permission: 'review_changes', badge: PENDING_REVIEWS_BADGE },

  // Wallet portal (federation remote 'railcab-wallet', realboom-wallet-web) under /wallet/**. Each screen has its own permission key (agent or admin wallet).
  { path: '/wallet/home', icon: 'bi-house-heart', label: 'nav.items.walletHome', section: 'nav.sections.wallet', permission: 'wallet_home' },
  { path: '/wallet/agent', icon: 'bi-wallet2', label: 'nav.items.walletAgent', section: 'nav.sections.walletAgent', permission: 'view_agent_wallet' },
  { path: '/wallet/agent/load', icon: 'bi-plus-circle', label: 'nav.items.walletLoad', section: 'nav.sections.walletAgent', permission: 'load_agent_wallet' },
  { path: '/wallet/agent/customers', icon: 'bi-people', label: 'nav.items.walletCustomers', section: 'nav.sections.walletAgent', permission: 'view_agent_customers' },
  { path: '/wallet/agent/cash', icon: 'bi-cash-stack', label: 'nav.items.walletCash', section: 'nav.sections.walletAgent', permission: 'hand_over_cash' },
  { path: '/wallet/agent/earnings', icon: 'bi-graph-up-arrow', label: 'nav.items.walletEarnings', section: 'nav.sections.walletAgent', permission: 'view_agent_earnings' },
  { path: '/wallet/admin/system-accounts', icon: 'bi-bank', label: 'nav.items.walletSystemAccounts', section: 'nav.sections.walletSetup', permission: 'view_wallet_overview' },
  { path: '/wallet/admin', icon: 'bi-speedometer2', label: 'nav.items.walletOverview', section: 'nav.sections.walletOperations', permission: 'view_wallet_overview' },
  { path: '/wallet/admin/journals', icon: 'bi-journal-text', label: 'nav.items.walletJournals', section: 'nav.sections.walletOperations', permission: 'view_wallet_journals' },
  { path: '/wallet/admin/reconciliation', icon: 'bi-arrow-left-right', label: 'nav.items.walletReconciliation', section: 'nav.sections.walletOperations', permission: 'view_wallet_reconciliation' },
  { path: '/wallet/admin/alerts', icon: 'bi-bell', label: 'nav.items.walletAlerts', section: 'nav.sections.walletOperations', permission: 'view_wallet_alerts' },
  { path: '/wallet/admin/disputes', icon: 'bi-flag', label: 'nav.items.walletDisputes', section: 'nav.sections.walletOperations', permission: 'view_wallet_disputes' },
  { path: '/wallet/admin/reports', icon: 'bi-file-earmark-bar-graph', label: 'nav.items.walletReports', section: 'nav.sections.walletOperations', permission: 'view_wallet_reports' },
  { path: '/wallet/admin/period-close', icon: 'bi-lock', label: 'nav.items.walletPeriodClose', section: 'nav.sections.walletOperations', permission: 'view_wallet_period_close' },
  // Wallet · Money movement (own section): share with my team, team money movement, fund department heads, treasury,
  // admin team movement. Hidden for now - uncomment these lines, and add 'nav.sections.walletMoneyMovement' to the section
  // type above and to the i18n files, to show the section. The routes themselves still work.
  // { path: '/wallet/agent/team', icon: 'bi-diagram-3', label: 'nav.items.walletTeam', section: 'nav.sections.walletMoneyMovement', permission: 'distribute_team_wallet' },
  // { path: '/wallet/agent/team/movement', icon: 'bi-bar-chart-steps', label: 'nav.items.walletTeamMovement', section: 'nav.sections.walletMoneyMovement', permission: 'view_team_movement' },
  // { path: '/wallet/admin/department-funding', icon: 'bi-cash-coin', label: 'nav.items.walletDepartmentFunding', section: 'nav.sections.walletMoneyMovement', permission: 'view_wallet_department_funding' },
  // { path: '/wallet/admin/treasury', icon: 'bi-safe', label: 'nav.items.walletTreasury', section: 'nav.sections.walletMoneyMovement', permission: 'view_wallet_treasury' },
  // { path: '/wallet/admin/team-movement', icon: 'bi-bar-chart-steps', label: 'nav.items.walletAdminTeamMovement', section: 'nav.sections.walletMoneyMovement', permission: 'view_wallet_team_movement' },

  // Reports portal (federation remote 'railcab-reports', realboom-reports-web) under /reports/**. One permission key per screen.
  { path: '/reports/home', icon: 'bi-bar-chart-line', label: 'nav.items.reportsDashboard', section: 'nav.sections.reports', permission: 'view_reports_dashboard' },
  { path: '/reports/csearch/SYSTEM_CONFIGURATION', icon: 'bi-gear', label: 'nav.items.reportsSystemConfig', section: 'nav.sections.reportsSetup', permission: 'view_reports_system_config' },
  { path: '/reports/csearch/REPORTS_CUSTOM_FIELDS', icon: 'bi-input-cursor-text', label: 'nav.items.reportsCustomFields', section: 'nav.sections.reportsSetup', permission: 'view_reports_custom_fields' },
  { path: '/reports/csearch/REPORTS_TEMPLATE', icon: 'bi-layout-text-window', label: 'nav.items.reportsTemplates', section: 'nav.sections.reportsSetup', permission: 'view_reports_templates' },
  { path: '/reports/csearch/REPORTS_CONFIGURATION', icon: 'bi-sliders', label: 'nav.items.reportsConfig', section: 'nav.sections.reportsSetup', permission: 'view_reports_configs' },
  { path: '/reports/csearch/REPORTS', icon: 'bi-file-earmark-bar-graph', label: 'nav.items.reportsGenerated', section: 'nav.sections.reportsRun', permission: 'view_reports_generated' },
  { path: '/reports/csearch/AUDITLOG', icon: 'bi-shield-exclamation', label: 'nav.items.reportsAuditLogs', section: 'nav.sections.reportsRun', permission: 'view_reports_audit_logs' },
  // Create / edit screens of the portal: routable, resolved to their list's title, not listed in the menu.
  { path: '/reports/reports-config', icon: 'bi-sliders', label: 'nav.items.reportsConfig', section: 'nav.sections.reportsSetup', permission: 'view_reports_configs', hidden: true },
  { path: '/reports/report-template', icon: 'bi-layout-text-window', label: 'nav.items.reportsTemplates', section: 'nav.sections.reportsSetup', permission: 'view_reports_templates', hidden: true },
  { path: '/reports/reports-custom-fields', icon: 'bi-input-cursor-text', label: 'nav.items.reportsCustomFields', section: 'nav.sections.reportsSetup', permission: 'view_reports_custom_fields', hidden: true },
  { path: '/reports/system-config', icon: 'bi-gear', label: 'nav.items.reportsSystemConfig', section: 'nav.sections.reportsSetup', permission: 'view_reports_system_config', hidden: true },

  // Matrimony, in the order of Access & configuration: what is set up once (step 1), the daily queues, the agent's own desk, then insights.
  { path: '/matrimony/platform-config', icon: 'bi-sliders', label: 'nav.items.matrimonyPlatformConfig', section: 'nav.sections.matrimonySetup', permission: 'view_matrimony_platform_config' },
  { path: '/matrimony/subscription-plans', icon: 'bi-award', label: 'nav.items.matrimonySubscriptionPlans', section: 'nav.sections.matrimonySetup', permission: 'view_matrimony_subscription_plans' },
  { path: '/matrimony/operational-settings', icon: 'bi-gear-wide-connected', label: 'nav.items.matrimonyOperationalSettings', section: 'nav.sections.matrimonySetup', permission: 'view_matrimony_operational_settings' },
  { path: '/matrimony/dashboard', icon: 'bi-speedometer2', label: 'nav.items.matrimonyDashboard', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_dashboard' },
  { path: '/matrimony/profile-review', icon: 'bi-person-check', label: 'nav.items.matrimonyProfileReview', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_profile_review' },
  { path: '/matrimony/photo-verification', icon: 'bi-images', label: 'nav.items.matrimonyPhotoVerification', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_photo_verification' },
  { path: '/matrimony/activations', icon: 'bi-cash-coin', label: 'nav.items.matrimonyActivations', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_activations' },
  { path: '/matrimony/rm-cases', icon: 'bi-person-lines-fill', label: 'nav.items.matrimonyRmCases', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_rm_cases' },
  { path: '/matrimony/blocks', icon: 'bi-slash-circle', label: 'nav.items.matrimonyBlocks', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_blocks' },
  { path: '/matrimony/payments', icon: 'bi-receipt', label: 'nav.items.matrimonyPayments', section: 'nav.sections.matrimonyOperations', permission: 'view_matrimony_payments' },
  // The agent's desk, in the order of the work: onboard a customer (consent, biodata, photos/horoscope/preferences), then the
  // customer's requests become proposals (call or mail, meeting, marriage proposal), then quality and the franchise's own tools.
  { path: '/matrimony/agent', icon: 'bi-speedometer2', label: 'nav.items.matrimonyAgentDashboard', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent' },
  { path: '/matrimony/agent/add-customer', icon: 'bi-person-plus', label: 'nav.items.matrimonyAddCustomer', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_add_customer' },
  { path: '/matrimony/agent/consent', icon: 'bi-patch-check', label: 'nav.items.matrimonyCustomerConsent', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_consent' },
  { path: '/matrimony/agent/biodata', icon: 'bi-card-list', label: 'nav.items.matrimonyCustomerBiodata', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_biodata' },
  { path: '/matrimony/agent/profile-media', icon: 'bi-images', label: 'nav.items.matrimonyCustomerMedia', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_media' },
  { path: '/matrimony/agent/proposals', icon: 'bi-people', label: 'nav.items.matrimonyProposals', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_proposals' },
  { path: '/matrimony/agent/complaints', icon: 'bi-exclamation-octagon', label: 'nav.items.matrimonyComplaints', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_complaints' },
  { path: '/matrimony/agent/ratings', icon: 'bi-star', label: 'nav.items.matrimonyAgentRatings', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_ratings' },
  { path: '/matrimony/agent/funnel', icon: 'bi-funnel', label: 'nav.items.matrimonyFunnel', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_funnel' },
  { path: '/matrimony/agent/reassign', icon: 'bi-person-check', label: 'nav.items.matrimonyReassignCustomers', section: 'nav.sections.matrimonyAgent', permission: 'view_matrimony_agent_reassign' },
  { path: '/matrimony/reports', icon: 'bi-shield-exclamation', label: 'nav.items.matrimonyReports', section: 'nav.sections.matrimonyInsights', permission: 'view_matrimony_reports' },
  { path: '/matrimony/insights', icon: 'bi-graph-up-arrow', label: 'nav.items.matrimonyInsights', section: 'nav.sections.matrimonyInsights', permission: 'view_matrimony_insights' },
  { path: '/matrimony/match-digest', icon: 'bi-envelope-paper', label: 'nav.items.matrimonyMatchDigest', section: 'nav.sections.matrimonyInsights', permission: 'view_matrimony_match_digest' },
  { path: '/matrimony/success-stories', icon: 'bi-heart', label: 'nav.items.matrimonySuccessStories', section: 'nav.sections.matrimonyInsights', permission: 'view_matrimony_success_stories' },

  // Rider app admin (AdminWeb remote, loaded under /admin/**), in the order of Access & configuration: three set-up steps (cities and coverage, vehicles and fares, app content), then the daily work, people and fleet, then finance and insights. Gating is a UI hint; AdminWeb's permissionGuard and the gateway enforce.
  { path: '/admin/drivers', icon: 'bi-car-front', label: 'nav.items.drivers', section: 'nav.sections.adminStep1Access', permission: 'approve_drivers' },
  { path: '/admin/vendors', icon: 'bi-building', label: 'nav.items.vendors', section: 'nav.sections.adminStep1Access', permission: 'approve_vendors' },
  { path: '/admin/config-settings', icon: 'bi-sliders', label: 'nav.items.configSettings', section: 'nav.sections.adminSetup', permission: 'system_config' },
  { path: '/admin/config-settings/cities', icon: 'bi-geo-alt', label: 'nav.items.cities', section: 'nav.sections.adminSetup', permission: 'system_config' },
  { path: '/admin/config-settings/serviceability', icon: 'bi-pin-map', label: 'nav.items.serviceability', section: 'nav.sections.adminSetup', permission: 'view_serviceability' },
  { path: '/admin/config-settings/vehicle-types', icon: 'bi-truck-front', label: 'nav.items.vehicleTypes', section: 'nav.sections.adminStep2VehiclesFares', permission: 'view_vehicle_types' },
  { path: '/admin/fare-engine', icon: 'bi-lightning', label: 'nav.items.fareEngine', section: 'nav.sections.adminStep2VehiclesFares', permission: 'manage_fares' },
  { path: '/admin/config-settings/banners', icon: 'bi-image', label: 'nav.items.banners', section: 'nav.sections.adminStep3AppContent', permission: 'manage_content' },
  { path: '/admin/config-settings/faqs', icon: 'bi-question-circle', label: 'nav.items.faqs', section: 'nav.sections.adminStep3AppContent', permission: 'manage_content' },
  { path: '/admin/config-settings/app-versions', icon: 'bi-phone', label: 'nav.items.appVersions', section: 'nav.sections.adminStep3AppContent', permission: 'manage_content' },
  { path: '/admin/dashboard', icon: 'bi-speedometer2', label: 'nav.items.dashboard', section: 'nav.sections.adminOperations', permission: 'view_dashboard' },
  { path: '/admin/sos', icon: 'bi-exclamation-octagon', label: 'nav.items.sos', section: 'nav.sections.adminOperations', permission: 'view_sos' },
  { path: '/admin/rides', icon: 'bi-car-front-fill', label: 'nav.items.rides', section: 'nav.sections.adminOperations', permission: 'view_rides' },
  { path: '/admin/ride-disputes', icon: 'bi-flag', label: 'nav.items.rideDisputes', section: 'nav.sections.adminOperations', permission: 'view_ride_disputes' },
  { path: '/admin/support', icon: 'bi-headset', label: 'nav.items.support', section: 'nav.sections.adminOperations', permission: 'resolve_disputes' },
  { path: '/admin/customers', icon: 'bi-people', label: 'nav.items.customers', section: 'nav.sections.adminPeopleFleet', permission: 'view_customers' },
  { path: '/admin/fleet', icon: 'bi-truck', label: 'nav.items.fleet', section: 'nav.sections.adminPeopleFleet', permission: 'view_fleet' },
  { path: '/admin/fleet-map', icon: 'bi-geo-alt', label: 'nav.items.fleetMap', section: 'nav.sections.adminPeopleFleet', permission: 'view_fleet_map' },
  { path: '/admin/finance', icon: 'bi-credit-card', label: 'nav.items.finance', section: 'nav.sections.adminFinance', permission: 'view_financials' },
  { path: '/admin/analytics', icon: 'bi-bar-chart-line', label: 'nav.items.analytics', section: 'nav.sections.adminFinance', permission: 'export_reports' },
  { path: '/admin/audit', icon: 'bi-shield-exclamation', label: 'nav.items.auditLogs', section: 'nav.sections.adminFinance', permission: 'audit_logs' },
  { path: '/admin/cash-ops/driver-payouts', icon: 'bi-bank2', label: 'nav.items.cashDriverPayouts', section: 'nav.sections.adminFinance', permission: 'view_driver_payouts' },
  { path: '/admin/cash-ops/offline-handovers', icon: 'bi-cash-coin', label: 'nav.items.cashOfflineHandovers', section: 'nav.sections.adminFinance', permission: 'record_offline_handover' },
  { path: '/admin/cash-ops/ledger-check', icon: 'bi-clipboard2-check', label: 'nav.items.cashLedgerCheck', section: 'nav.sections.adminFinance', permission: 'view_ledger_check' },

  // QA automation: its own group. Dashboards first, then the test case tables, test sets, and the runs Jenkins published.
  { path: '/qa/overview', icon: 'bi-speedometer2', label: 'nav.items.qaOverview', section: 'nav.sections.qaAutomation', permission: 'view_qa_overview' },
  { path: '/qa/regression', icon: 'bi-list-check', label: 'nav.items.qaRegression', section: 'nav.sections.qaAutomation', permission: 'view_qa_suites' },
  { path: '/qa/smoke', icon: 'bi-lightning-charge', label: 'nav.items.qaSmoke', section: 'nav.sections.qaAutomation', permission: 'view_qa_suites' },
  { path: '/qa/failures', icon: 'bi-exclamation-triangle', label: 'nav.items.qaFailures', section: 'nav.sections.qaAutomation', permission: 'view_qa_failures' },
  { path: '/qa/executions/test-cases', icon: 'bi-journal-check', label: 'nav.items.qaExecutionsTestCases', section: 'nav.sections.qaAutomation', permission: 'view_qa_executions' },
  { path: '/qa/executions/test-sets', icon: 'bi-collection-play', label: 'nav.items.qaExecutionsTestSets', section: 'nav.sections.qaAutomation', permission: 'view_qa_test_set_executions' },
  { path: '/qa/executive-summary', icon: 'bi-file-earmark-bar-graph', label: 'nav.items.qaExecutiveSummary', section: 'nav.sections.qaAutomation', permission: 'view_qa_executive_summary' },
  { path: '/qa/test-cases', icon: 'bi-card-checklist', label: 'nav.items.qaTestCases', section: 'nav.sections.qaAutomation', permission: 'view_qa_test_cases' },
  { path: '/qa/test-sets', icon: 'bi-collection', label: 'nav.items.qaTestSets', section: 'nav.sections.qaAutomation', permission: 'view_qa_test_sets' },
  { path: '/qa/endpoint-inventory', icon: 'bi-diagram-3', label: 'nav.items.qaEndpointInventory', section: 'nav.sections.qaAutomation', permission: 'view_qa_endpoint_inventory' },
  { path: '/qa/test-case-studio', icon: 'bi-pencil-square', label: 'nav.items.qaTestCaseStudio', section: 'nav.sections.qaAutomation', permission: 'view_qa_test_case_studio' },
  { path: '/qa/api-documents', icon: 'bi-journal-text', label: 'nav.items.qaApiDocuments', section: 'nav.sections.qaAutomation', permission: 'view_qa_api_documents' },
  { path: '/system/qa', icon: 'bi-patch-check', label: 'nav.items.qaRuns', section: 'nav.sections.qaAutomation', permission: 'view_qa_runs' },

  // Train operations (AdminWeb remote, lazy module train-admin): setup, daily operations, then reconciliation and reports.
  { path: '/admin/train-admin/irctc-accounts', icon: 'bi-person-badge', label: 'nav.items.trainIrctcAccounts', section: 'nav.sections.trainSetup', permission: 'view_train_irctc_accounts' },
  { path: '/admin/train-admin/class-commissions', icon: 'bi-percent', label: 'nav.items.trainCommissions', section: 'nav.sections.trainSetup', permission: 'manage_train_config' },
  { path: '/admin/train-admin/travel-users', icon: 'bi-people', label: 'nav.items.trainTravelUsers', section: 'nav.sections.trainSetup', permission: 'view_train_travel_users' },
  { path: '/admin/train-admin/dashboard', icon: 'bi-speedometer2', label: 'nav.items.trainDashboard', section: 'nav.sections.trainOperations', permission: 'view_train_dashboard' },
  { path: '/admin/train-admin/bookings', icon: 'bi-ticket-perforated', label: 'nav.items.trainBookings', section: 'nav.sections.trainOperations', permission: 'view_train_bookings' },
  { path: '/admin/train-admin/pnr', icon: 'bi-search', label: 'nav.items.trainPnr', section: 'nav.sections.trainOperations', permission: 'view_train_pnr' },
  { path: '/admin/train-admin/refunds', icon: 'bi-receipt', label: 'nav.items.trainRefunds', section: 'nav.sections.trainOperations', permission: 'view_train_refunds' },
  { path: '/admin/train-admin/refunds/stuck', icon: 'bi-hourglass-split', label: 'nav.items.trainStuckPayments', section: 'nav.sections.trainOperations', permission: 'view_train_stuck_payments' },
  { path: '/admin/train-admin/tdr', icon: 'bi-file-earmark-text', label: 'nav.items.trainTdr', section: 'nav.sections.trainOperations', permission: 'view_train_tdr' },
  { path: '/admin/train-admin/alerts', icon: 'bi-exclamation-triangle', label: 'nav.items.trainAlerts', section: 'nav.sections.trainOperations', permission: 'view_train_alerts' },
  { path: '/admin/train-admin/vikalp', icon: 'bi-signpost-split', label: 'nav.items.trainVikalp', section: 'nav.sections.trainOperations', permission: 'view_train_vikalp' },
  { path: '/admin/train-admin/reconciliation', icon: 'bi-arrow-repeat', label: 'nav.items.trainReconciliation', section: 'nav.sections.trainReconciliation', permission: 'view_train_reconciliation' },
  { path: '/admin/train-admin/reports', icon: 'bi-bar-chart-line', label: 'nav.items.trainReports', section: 'nav.sections.trainReconciliation', permission: 'view_train_reports' },
  { path: '/admin/train-admin/report-jobs', icon: 'bi-file-earmark-arrow-down', label: 'nav.items.trainReportJobs', section: 'nav.sections.trainReconciliation', permission: 'view_train_reports' },
  // Access and franchise set-up, in the order it has to be done. Each step needs the ones before it:
  // 1 the organization and the applications it uses, 2 the forms, messages and documents those applications send and collect,
  // 3 the roles (what may be done) and then the users, 4 the franchise places and plans, 5 the franchise money rules,
  // 6 opening franchises (which needs 3 to 5). The daily work and the signed-in partner's own pages come last.
  { path: '/org-structure/builder', icon: 'bi-pencil-square', label: 'nav.items.orgBuilder', section: 'nav.sections.accessStep1Organization', permission: 'manage_org_structure' },
  { path: '/org-structure/chart', icon: 'bi-diagram-3-fill', label: 'nav.items.orgChart', section: 'nav.sections.accessStep1Organization', permission: 'view_org_chart' },
  { path: '/org-structure/import', icon: 'bi-file-earmark-arrow-up', label: 'nav.items.orgImport', section: 'nav.sections.accessStep1Organization', permission: 'import_org_employees' },
  { path: '/access-management/roles', icon: 'bi-person-badge', label: 'nav.items.roles', section: 'nav.sections.accessStep3People', permission: 'view_roles' },
  { path: '/access-management/users', icon: 'bi-people', label: 'nav.items.users', section: 'nav.sections.accessStep3People', permission: 'view_users' },
  { path: '/org-structure/logins', icon: 'bi-person-vcard', label: 'nav.items.orgLogins', section: 'nav.sections.accessStep3People', permission: 'manage_org_logins', hidden: true },
  { path: '/access-management/organizations', icon: 'bi-building', label: 'nav.items.organizations', section: 'nav.sections.accessStep2Organization', permission: 'view_organizations' },
  { path: '/access-management/applications', icon: 'bi-grid-3x3-gap', label: 'nav.items.applications', section: 'nav.sections.accessStep2Organization', permission: 'view_applications' },
  { path: '/access-management/clients', icon: 'bi-plug', label: 'nav.items.apiClients', section: 'nav.sections.accessStep2Organization', permission: 'view_api_clients' },
  { path: '/access-management/security-policies', icon: 'bi-shield-lock', label: 'nav.items.securityPolicies', section: 'nav.sections.accessStep2Organization', permission: 'view_security_policies' },
  { path: '/access-management/setup-checklist', icon: 'bi-list-check', label: 'nav.items.setupChecklist', section: 'nav.sections.accessStep2Organization', permission: 'view_setup_checklist' },
  { path: '/onboarding-forms', icon: 'bi-ui-checks-grid', label: 'nav.items.onboardingForms', section: 'nav.sections.accessStep2System', permission: 'manage_onboarding' },
  { path: '/nms-templates', icon: 'bi-chat-square-text', label: 'nav.items.communicationTemplates', section: 'nav.sections.accessStep2System', permission: 'view_nms_templates' },
  { path: '/nms-templates/events', icon: 'bi-calendar-event', label: 'nav.items.eventsAttributes', section: 'nav.sections.accessStep2System', permission: 'view_nms_events' },
  { path: '/document-management/document-types', icon: 'bi-file-earmark-check', label: 'nav.items.documentTypes', section: 'nav.sections.accessStep2System', permission: 'view_document_types', matchPrefix: true },
  { path: '/document-management/lifecycle', icon: 'bi-clock-history', label: 'nav.items.documentLifecycle', section: 'nav.sections.accessStep2System', permission: 'view_document_lifecycle', matchPrefix: true },
  { path: '/access-management/franchise-locations', icon: 'bi-geo-alt', label: 'nav.items.franchiseLocations', section: 'nav.sections.accessStep4FranchiseSetup', permission: 'view_franchise_locations' },
  { path: '/access-management/franchise-demand', icon: 'bi-megaphone', label: 'nav.items.franchiseDemand', section: 'nav.sections.accessStep4FranchiseSetup', permission: 'view_franchise_demand' },
  { path: '/access-management/franchise-plans', icon: 'bi-tags', label: 'nav.items.franchisePlans', section: 'nav.sections.accessStep4FranchiseSetup', permission: 'view_franchise_plans' },
  { path: '/access-management/franchise-packages', icon: 'bi-box-seam', label: 'nav.items.franchisePackages', section: 'nav.sections.accessStep4FranchiseSetup', permission: 'view_franchise_package_templates' },
  { path: '/admin/franchise-admin/fee-schedule', icon: 'bi-cash-stack', label: 'nav.items.franchiseFeeSchedule', section: 'nav.sections.accessStep5FranchiseMoney', permission: 'view_franchise_fee_schedule' },
  { path: '/admin/franchise-admin/commission-plans', icon: 'bi-percent', label: 'nav.items.franchiseCommissionPlans', section: 'nav.sections.accessStep5FranchiseMoney', permission: 'view_commission_plans' },
  { path: '/admin/franchise-admin/referral-plans', icon: 'bi-people', label: 'nav.items.franchiseReferralPlans', section: 'nav.sections.accessStep5FranchiseMoney', permission: 'view_referral_plans' },
  { path: '/admin/franchise-admin/payout-rules', icon: 'bi-wallet2', label: 'nav.items.franchisePayoutRules', section: 'nav.sections.accessStep5FranchiseMoney', permission: 'view_payout_rules' },
  { path: '/admin/franchise-admin/rule-resolver', icon: 'bi-search', label: 'nav.items.franchiseRuleResolver', section: 'nav.sections.accessStep5FranchiseMoney', permission: 'view_franchise_rule_resolver' },
  { path: '/access-management/franchises', icon: 'bi-shop', label: 'nav.items.franchises', section: 'nav.sections.accessStep6Franchises', permission: 'view_franchises' },
  { path: '/access-management/franchise-members', icon: 'bi-people-fill', label: 'nav.items.franchiseMembers', section: 'nav.sections.accessStep6Franchises', permission: 'view_franchise_members' },
  { path: '/onboarding-reviews', icon: 'bi-clipboard-check', label: 'nav.items.onboardingReviews', section: 'nav.sections.accessDaily', permission: 'manage_onboarding' },
  { path: '/onboarded-users', icon: 'bi-people', label: 'nav.items.onboardedUsers', section: 'nav.sections.accessDaily', permission: 'manage_onboarding' },
  { path: '/admin/franchise-admin/payout-approvals', icon: 'bi-check2-square', label: 'nav.items.franchisePayoutApprovals', section: 'nav.sections.accessDaily', permission: 'view_payout_approvals' },
  { path: '/admin/franchise-admin/ledger', icon: 'bi-journal-text', label: 'nav.items.franchiseLedger', section: 'nav.sections.accessDaily', permission: 'view_franchise_ledger' },
  { path: '/admin/franchise-admin/driver-subscriptions', icon: 'bi-calendar-check', label: 'nav.items.franchiseDriverSubscriptions', section: 'nav.sections.accessDaily', permission: 'view_driver_subscriptions' },
  { path: '/access-management/partner-floats', icon: 'bi-wallet2', label: 'nav.items.partnerFloats', section: 'nav.sections.accessDaily', permission: 'view_partner_floats' },
  { path: '/access-management/account-statement', icon: 'bi-journal-text', label: 'nav.items.accountStatement', section: 'nav.sections.accessDaily', permission: 'view_account_statement' },
  { path: '/access-management/my-franchises', icon: 'bi-person-workspace', label: 'nav.items.myFranchises', section: 'nav.sections.accessMine', permission: 'view_my_franchises' },
  { path: '/access-management/my-earnings', icon: 'bi-cash-coin', label: 'nav.items.myEarnings', section: 'nav.sections.accessMine', permission: 'view_my_earnings' },
  { path: '/access-management/my-payouts', icon: 'bi-wallet2', label: 'nav.items.myPayouts', section: 'nav.sections.accessMine', permission: 'view_my_payouts' },
  { path: '/access-management/my-statement', icon: 'bi-receipt', label: 'nav.items.myWalletStatement', section: 'nav.sections.accessMine', permission: 'view_my_statement' },
  { path: '/access-management/my-float', icon: 'bi-cash-stack', label: 'nav.items.myFloat', section: 'nav.sections.accessMine', permission: 'view_my_float' },

  // Developer reference (API docs, generated Java docs, live service registry, workflow).
  // Food delivery admin: one entry; the portal has its own menu inside.
  { path: '/food', icon: 'bi-basket', label: 'nav.items.foodAdmin', section: 'nav.sections.foodDelivery', permission: 'view_food_admin', matchPrefix: true },
  { path: '/api-docs', icon: 'bi-code-slash', label: 'nav.items.apiDocs', section: 'nav.sections.developerTools', permission: null },
  { path: '/api-docs/java-doc', icon: 'bi-code-slash', label: 'nav.items.javaDocs', section: 'nav.sections.developerTools', permission: null, matchPrefix: true },
  { path: '/service-registry', icon: 'bi-hdd-network', label: 'nav.items.serviceRegistry', section: 'nav.sections.developerTools', permission: null },
  { path: '/workflow', icon: 'bi-diagram-3', label: 'nav.items.workflow', section: 'nav.sections.developerTools', permission: null, matchPrefix: true },
  // Test coverage of every service and web app: a developer view, so it lives with the other developer tools.
  { path: '/system/coverage', icon: 'bi-clipboard-data', label: 'nav.items.codeCoverage', section: 'nav.sections.developerTools', permission: 'view_code_coverage' },

  // Account.
  { path: '/profile', icon: 'bi-person-circle', label: 'nav.items.myProfile', section: 'nav.sections.account', permission: null },
];

/** Sections that start folded in the sidebar (rarely used); the section of the open page is always shown. */
export const SIDEBAR_DEFAULT_COLLAPSED_SECTIONS: ReadonlyArray<NavSection> = [
  'nav.sections.adminSetup',
  'nav.sections.adminStep2VehiclesFares',
  'nav.sections.adminStep3AppContent',
  'nav.sections.developerTools',
];

/** localStorage key remembering which sidebar sections the user folded or opened. */
export const SIDEBAR_SECTION_STATE_KEY = 'sidebar.sections.collapsed';

/** Quick-navigate shortcuts that have no sidebar entry (kept so the search doesn't lose them). */
export const EXTRA_QUICK_NAV: ReadonlyArray<Pick<NavItem, 'label' | 'path' | 'icon' | 'section'>> = [
  { label: 'nav.items.myBookings', path: '/my-bookings', icon: 'bi-ticket-perforated', section: 'nav.sections.main' },
  { label: 'nav.items.notifications', path: '/notifications', icon: 'bi-bell', section: 'nav.sections.main' },
  { label: 'nav.items.changePassword', path: '/change-password', icon: 'bi-key-fill', section: 'nav.sections.account' },
];

/**
 * The menu entry that owns {@code url}: the one with the longest path that is the url or a parent of it, so
 * /admin/config-settings/cities beats /admin/config-settings and a sub-page such as
 * /admin/config-settings/train.irctcOtpMax still resolves to Settings. Query string and fragment are ignored.
 */
export function findNavItemForUrl(url: string): NavItem | undefined {
  const path = url.split(/[?#]/)[0].replace(/\/+$/, '') || '/';
  let best: NavItem | undefined;
  for (const item of NAV_ITEMS) {
    const matches = path === item.path || path.startsWith(item.path + '/');
    if (matches && (!best || item.path.length > best.path.length)) {
      best = item;
    }
  }
  return best;
}
