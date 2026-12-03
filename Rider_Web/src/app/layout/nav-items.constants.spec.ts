import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { describe, expect, it } from 'vitest';
import { NAV_AREAS } from './nav-areas.constants';
import { EXTRA_QUICK_NAV, NAV_ITEMS, SIDEBAR_DEFAULT_COLLAPSED_SECTIONS, findNavItemForUrl } from './nav-items.constants';

const WALLET_SECTIONS: string[] = [
  'nav.sections.walletAgent',
  'nav.sections.walletSetup',
  'nav.sections.walletOperations',
];

describe('nav-items.constants', () => {
  it('keeps each section contiguous so the sidebar shows one heading per section', () => {
    const seen = new Set<string>();
    let previous = '';
    for (const item of NAV_ITEMS.filter(n => !n.hidden)) {
      if (item.section !== previous) {
        expect(seen.has(item.section), item.section).toBe(false);
        seen.add(item.section);
        previous = item.section;
      }
    }
  });

  it('hides Make payment and Roles & logins from the menu but keeps them routable, and lists the Applications hub', () => {
    expect(NAV_ITEMS.find(n => n.path === '/home')?.hidden).toBeFalsy();
    for (const path of ['/payments/make-payment', '/org-structure/logins']) {
      expect(NAV_ITEMS.find(n => n.path === path)?.hidden, path).toBe(true);
    }
  });

  it('only folds sections that exist', () => {
    const sections = new Set(NAV_ITEMS.map(n => n.section));
    for (const section of SIDEBAR_DEFAULT_COLLAPSED_SECTIONS) expect(sections.has(section), section).toBe(true);
  });

  it('resolves an exact menu path to its item', () => {
    expect(findNavItemForUrl('/admin/train-admin/bookings')?.label).toBe('nav.items.trainBookings');
  });

  it('prefers the longest matching path (stuck payments beats refunds)', () => {
    expect(findNavItemForUrl('/admin/train-admin/refunds/stuck')?.label).toBe('nav.items.trainStuckPayments');
    expect(findNavItemForUrl('/admin/train-admin/refunds')?.label).toBe('nav.items.trainRefunds');
  });

  it('resolves a sub-page to its parent screen (setting detail -> Settings)', () => {
    expect(findNavItemForUrl('/admin/config-settings/train.irctcOtpMax')?.label).toBe('nav.items.configSettings');
    expect(findNavItemForUrl('/admin/change-requests/abc-123')?.label).toBe('nav.items.changeRequests');
  });

  it('ignores the query string, fragment and a trailing slash', () => {
    expect(findNavItemForUrl('/admin/config-settings/cities?page=2#top')?.label).toBe('nav.items.cities');
    expect(findNavItemForUrl('/admin/config-settings/serviceability')?.permission).toBe('view_serviceability');
    expect(findNavItemForUrl('/admin/audit/')?.label).toBe('nav.items.auditLogs');
  });

  it('does not match a path that only shares a prefix of characters', () => {
    expect(findNavItemForUrl('/admin/auditing')).toBeUndefined();
  });

  it('returns undefined for an unknown route', () => {
    expect(findNavItemForUrl('/somewhere-else')).toBeUndefined();
  });

  it('lists every newly added admin screen in the menu (so quick-navigate and the title can find them)', () => {
    const paths = NAV_ITEMS.map(n => n.path);
    for (const expected of [
      '/admin/audit',
      '/admin/train-admin/dashboard',
      '/admin/train-admin/bookings',
      '/admin/train-admin/refunds',
      '/admin/train-admin/refunds/stuck',
      '/admin/train-admin/tdr',
      '/admin/train-admin/alerts',
      '/admin/train-admin/vikalp',
      '/admin/train-admin/pnr',
      '/admin/train-admin/reconciliation',
      '/admin/train-admin/class-commissions',
      '/admin/train-admin/reports',
      '/admin/train-admin/report-jobs',
      '/admin/train-admin/travel-users',
      '/admin/train-admin/irctc-accounts',
      '/admin/change-requests',
      '/admin/config-settings',
      '/admin/config-settings/cities',
      '/admin/config-settings/serviceability',
      '/admin/config-settings/banners',
      '/admin/config-settings/faqs',
      '/admin/config-settings/app-versions',
    ]) {
      expect(paths, expected).toContain(expected);
    }
  });

  it('has unique menu paths and keeps the legacy quick-nav shortcuts out of the menu', () => {
    const paths = NAV_ITEMS.map(n => n.path);
    expect(new Set(paths).size).toBe(paths.length);
    for (const extra of EXTRA_QUICK_NAV) {
      expect(paths).not.toContain(extra.path);
    }
  });

  it('lists the wallet portal screens (federation remote railcab-wallet) under /wallet with keys the shared lib knows', () => {
    const wallet = NAV_ITEMS.filter(n => WALLET_SECTIONS.includes(n.section));
    expect(wallet.length).toBeGreaterThan(0);
    for (const item of wallet) {
      expect(item.path.startsWith('/wallet/'), item.path).toBe(true);
      expect(ROU_PERMISSION_PRIVILEGES[item.permission as string]?.length, item.path).toBeGreaterThan(0);
    }
    expect(findNavItemForUrl('/wallet/admin/journals/abc')?.label).toBe('nav.items.walletJournals');
  });

  it('orders the wallet menu as steps: 1 access, 2 configuration, 3 daily operations (including control and close)', () => {
    const wallet = NAV_ITEMS.filter(n => n.path.startsWith('/wallet/'));
    const sections = [...new Set(wallet.map(n => n.section))];
    expect(sections).toEqual(['nav.sections.wallet', ...WALLET_SECTIONS]);

    const paths = (section: string) => wallet.filter(n => n.section === section).map(n => n.path);
    expect(paths('nav.sections.walletAgent')).toEqual([
      '/wallet/agent',
      '/wallet/agent/load',
      '/wallet/agent/customers',
      '/wallet/agent/cash',
      '/wallet/agent/team',
      '/wallet/agent/team/movement',
      '/wallet/agent/earnings',
    ]);
    expect(paths('nav.sections.walletSetup')).toEqual(['/wallet/admin/system-accounts']);
    expect(paths('nav.sections.walletOperations')[0]).toBe('/wallet/admin');
    expect(paths('nav.sections.walletOperations').at(-1)).toBe('/wallet/admin/period-close');
  });

  it('orders the reports menu as the setup has to be done: application, custom fields, template, configuration, then output', () => {
    const reports = NAV_ITEMS.filter(n => n.path.startsWith('/reports/') && !n.hidden);
    expect(reports.map(n => n.path)).toEqual([
      '/reports/home',
      '/reports/csearch/SYSTEM_CONFIGURATION',
      '/reports/csearch/REPORTS_CUSTOM_FIELDS',
      '/reports/csearch/REPORTS_TEMPLATE',
      '/reports/csearch/REPORTS_CONFIGURATION',
      '/reports/csearch/REPORTS',
      '/reports/csearch/AUDITLOG',
    ]);
    expect([...new Set(reports.map(n => n.section))]).toEqual([
      'nav.sections.reports',
      'nav.sections.reportsSetup',
      'nav.sections.reportsRun',
    ]);
    // The create / edit screens are shown under the setup group.
    for (const item of NAV_ITEMS.filter(n => n.path.startsWith('/reports/') && n.hidden)) {
      expect(item.section, item.path).toBe('nav.sections.reportsSetup');
    }
  });

  it('lists the matrimony menu in the order of Access & configuration: set-up step, daily queues, agent desk, insights', () => {
    const matrimony = NAV_ITEMS.filter(n => n.path.startsWith('/matrimony/'));
    expect([...new Set(matrimony.map(n => n.section))]).toEqual([
      'nav.sections.matrimonySetup',
      'nav.sections.matrimonyOperations',
      'nav.sections.matrimonyAgent',
      'nav.sections.matrimonyInsights',
    ]);
    const paths = (section: string) => matrimony.filter(n => n.section === section).map(n => n.path);
    expect(paths('nav.sections.matrimonySetup')).toEqual([
      '/matrimony/platform-config',
      '/matrimony/subscription-plans',
      '/matrimony/operational-settings',
    ]);
    expect(paths('nav.sections.matrimonyOperations')[0]).toBe('/matrimony/dashboard');
    expect(paths('nav.sections.matrimonyAgent')[0]).toBe('/matrimony/agent');
    expect(paths('nav.sections.matrimonyInsights')).toContain('/matrimony/insights');
  });

  it('lists the Rider app menu as three set-up steps, daily work, people and fleet, then finance; train keeps setup, operations, reconciliation', () => {
    const admin = NAV_ITEMS.filter(n => n.path.startsWith('/admin/') && !n.path.startsWith('/admin/franchise-admin/'));
    const visible = admin.filter(n => !n.hidden && n.path !== '/admin/change-requests');
    const sections = [...new Set(visible.map(n => n.section))];
    expect(sections).toEqual([
      'nav.sections.adminStep1Access',
      'nav.sections.adminSetup',
      'nav.sections.adminStep2VehiclesFares',
      'nav.sections.adminStep3AppContent',
      'nav.sections.adminOperations',
      'nav.sections.adminPeopleFleet',
      'nav.sections.adminFinance',
      'nav.sections.trainSetup',
      'nav.sections.trainOperations',
      'nav.sections.trainReconciliation',
    ]);
    const paths = (section: string) => visible.filter(n => n.section === section).map(n => n.path);
    expect(paths('nav.sections.adminStep1Access')).toEqual(['/admin/drivers', '/admin/vendors']);
    expect(paths('nav.sections.adminSetup')).toEqual(['/admin/config-settings', '/admin/config-settings/cities', '/admin/config-settings/serviceability']);
    expect(paths('nav.sections.adminStep2VehiclesFares')).toEqual(['/admin/config-settings/vehicle-types', '/admin/fare-engine']);
    expect(paths('nav.sections.adminStep3AppContent')).toEqual([
      '/admin/config-settings/banners', '/admin/config-settings/faqs', '/admin/config-settings/app-versions',
    ]);
    expect(paths('nav.sections.adminOperations')).toEqual(['/admin/dashboard', '/admin/sos', '/admin/rides', '/admin/ride-disputes', '/admin/support']);
    expect(paths('nav.sections.adminPeopleFleet')).toEqual([
      '/admin/customers', '/admin/fleet', '/admin/fleet-map',
    ]);
    expect(paths('nav.sections.adminFinance')).toEqual(['/admin/finance', '/admin/analytics', '/admin/audit',
      '/admin/cash-ops/driver-payouts', '/admin/cash-ops/offline-handovers', '/admin/cash-ops/ledger-check']);
    expect(paths('nav.sections.trainSetup')).toEqual([
      '/admin/train-admin/irctc-accounts',
      '/admin/train-admin/class-commissions',
      '/admin/train-admin/travel-users',
    ]);
    expect(paths('nav.sections.trainReconciliation')[0]).toBe('/admin/train-admin/reconciliation');
  });

  it('keeps Code coverage with the developer tools, not in the Rider app finance group', () => {
    const coverage = NAV_ITEMS.find(n => n.path === '/system/coverage')!;

    expect(coverage.section).toBe('nav.sections.developerTools');
    expect(coverage.permission).toBe('view_code_coverage');
    expect(NAV_ITEMS.filter(n => n.section === 'nav.sections.adminFinance').map(n => n.path)).not.toContain('/system/coverage');
    const developer = NAV_AREAS.find(a => a.key === 'developer')!;
    expect(developer.sections).toContain(coverage.section);
  });

  it('lists the access and franchise set-up as numbered steps, in the order it has to be done', () => {
    const inSection = (section: string) => NAV_ITEMS.filter(n => n.section === section).map(n => n.path);
    // The sidebar prints a heading each time the section changes, so the sections must be contiguous and in this order.
    const order = [...new Set(NAV_ITEMS.filter(n => n.section.startsWith('nav.sections.access')).map(n => n.section))];
    expect(order).toEqual([
      'nav.sections.accessStep1Organization',
      'nav.sections.accessStep3People',
      'nav.sections.accessStep2Organization',
      'nav.sections.accessStep2System',
      'nav.sections.accessStep4FranchiseSetup',
      'nav.sections.accessStep5FranchiseMoney',
      'nav.sections.accessStep6Franchises',
      'nav.sections.accessDaily',
      'nav.sections.accessMine',
    ]);
    const firstRow = (section: string) => NAV_ITEMS.findIndex(n => n.section === section);
    const lastRow = (section: string) => NAV_ITEMS.map(n => n.section).lastIndexOf(section as never);
    for (let i = 1; i < order.length; i++) {
      expect(lastRow(order[i - 1]), order[i]).toBeLessThan(firstRow(order[i]));
    }
    expect(inSection('nav.sections.accessStep1Organization')).toEqual([
      '/org-structure/builder',
      '/org-structure/chart',
      '/org-structure/import',
    ]);
    expect(inSection('nav.sections.accessStep2Organization')).toEqual([
      '/access-management/organizations',
      '/access-management/applications',
      '/access-management/clients',
      '/access-management/security-policies',
      '/access-management/setup-checklist',
    ]);
    expect(inSection('nav.sections.accessStep2System')).toEqual([
      '/onboarding-forms',
      '/nms-templates',
      '/nms-templates/events',
      '/document-management/document-types',
      '/document-management/lifecycle',
    ]);
    // Roles come before users: a user is created with a role that has to exist already.
    expect(inSection('nav.sections.accessStep3People')).toEqual([
      '/access-management/roles',
      '/access-management/users',
      '/org-structure/logins',
    ]);
    expect(inSection('nav.sections.accessStep4FranchiseSetup')).toEqual([
      '/access-management/franchise-locations',
      '/access-management/franchise-demand',
      '/access-management/franchise-plans',
      '/access-management/franchise-packages',
    ]);
    expect(inSection('nav.sections.accessStep5FranchiseMoney')).toEqual([
      '/admin/franchise-admin/fee-schedule',
      '/admin/franchise-admin/commission-plans',
      '/admin/franchise-admin/referral-plans',
      '/admin/franchise-admin/payout-rules',
      '/admin/franchise-admin/rule-resolver',
    ]);
    expect(inSection('nav.sections.accessStep6Franchises')).toEqual([
      '/access-management/franchises',
      '/access-management/franchise-members',
    ]);
    expect(inSection('nav.sections.accessDaily')).toEqual([
      '/onboarding-reviews',
      '/onboarded-users',
      '/admin/franchise-admin/payout-approvals',
      '/admin/franchise-admin/ledger',
      '/admin/franchise-admin/driver-subscriptions',
      '/access-management/partner-floats',
      '/access-management/account-statement',
    ]);
    expect(inSection('nav.sections.accessMine')).toEqual([
      '/access-management/my-franchises',
      '/access-management/my-earnings',
      '/access-management/my-payouts',
      '/access-management/my-statement',
      '/access-management/my-float',
    ]);
  });

  it('lists the matrimony portal screens (federation remote railcab-matrimony) behind per-screen view_matrimony_* permissions', () => {
    const matrimony = NAV_ITEMS.filter(n => n.path.startsWith('/matrimony/'));
    expect(matrimony.length).toBeGreaterThan(0);
    for (const item of matrimony) {
      expect(item.path.startsWith('/matrimony/'), item.path).toBe(true);
      // One key per screen (view_matrimony_<screen>), each mapped to that screen's read/list privilege in the shared lib.
      const screen = item.path.replace('/matrimony/', '').replace(/\//g, '_').replace(/-/g, '_');
      expect(item.permission, item.path).toBe(`view_matrimony_${screen}`);
      expect(ROU_PERMISSION_PRIVILEGES[item.permission as string]?.length, item.path).toBeGreaterThan(0);
    }
    expect(findNavItemForUrl('/matrimony/payments?page=2')?.label).toBe('nav.items.matrimonyPayments');
  });

  it('lists the reports portal screens (federation remote railcab-reports) under /reports with keys the shared lib knows', () => {
    const reports = NAV_ITEMS.filter(n => n.section === 'nav.sections.reports');
    expect(reports.length).toBeGreaterThan(0);
    for (const item of reports) {
      expect(item.path.startsWith('/reports/'), item.path).toBe(true);
      expect(item.permission, item.path).toMatch(/^view_reports_/);
      expect(ROU_PERMISSION_PRIVILEGES[item.permission as string]?.length, item.path).toBeGreaterThan(0);
    }
    expect(findNavItemForUrl('/reports/system-config/cre')?.label).toBe('nav.items.reportsSystemConfig');
    expect(findNavItemForUrl('/reports/csearch/REPORTS')?.label).toBe('nav.items.reportsGenerated');
  });

  it('resolves the reports create / edit screens (query string, /cre and /:id suffixes) to their setup menu item', () => {
    const cases: Array<[string, string]> = [
      ['/reports/reports-config/cre?productName=MATRIMONY', 'nav.items.reportsConfig'],
      ['/reports/reports-config/6650f1c2a9e4b1', 'nav.items.reportsConfig'],
      ['/reports/reports-config?productName=MATRIMONY', 'nav.items.reportsConfig'],
      ['/reports/report-template/cre', 'nav.items.reportsTemplates'],
      ['/reports/reports-custom-fields/cre', 'nav.items.reportsCustomFields'],
      ['/reports/system-config/cre', 'nav.items.reportsSystemConfig'],
    ];
    for (const [url, label] of cases) {
      const item = findNavItemForUrl(url);
      expect(item?.label, url).toBe(label);
      expect(item?.section, url).toBe('nav.sections.reportsSetup');
    }
  });
});
