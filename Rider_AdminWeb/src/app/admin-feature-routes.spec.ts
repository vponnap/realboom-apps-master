import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRouteSnapshot, Router, provideRouter } from '@angular/router';
import { ADMIN_FEATURE_ROUTES } from './admin-feature-routes';
import { ADMIN_SCREEN_KEYS, ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_MAX_LENGTH, SCREEN_KEY_ROUTE_DATA } from './shared/constants/screen-keys';
import { ROU_PERMISSION_PRIVILEGES, ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { AuthService } from './shared/services/auth-service';
import { PERMISSIONS_LIST } from './admin-users/admin-users.constants';
import { PERMISSION_LABEL_KEYS } from './profile/profile.constants';

const KEY_FORMAT = /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/;
const NEW_PERMISSIONS = ['view_train_ops', 'manage_train_refunds', 'manage_train_config', 'review_changes', 'manage_content'];

describe('screen keys', () => {
  const all = [...Object.values(ADMIN_SCREEN_KEYS), ...Object.values(ADMIN_SUB_SCREEN_KEYS)] as string[];

  it('are valid, within the length limit and unique', () => {
    for (const key of all) {
      expect(key).toMatch(KEY_FORMAT);
      expect(key.length).toBeLessThanOrEqual(SCREEN_KEY_MAX_LENGTH);
    }
    expect(new Set(all).size).toBe(all.length);
  });

  it('cover every planned screen', () => {
    expect(Object.keys(ADMIN_SUB_SCREEN_KEYS).sort()).toEqual(
      [
        'trainDashboard', 'trainBookings', 'trainRefunds', 'trainStuckPayments', 'trainTdr', 'trainAlerts', 'trainVikalp', 'trainPnr', 'trainReconciliation',
        'trainClassCommissions', 'trainReports', 'trainReportJobs', 'trainTravelUsers', 'trainIrctcAccounts',
        'changeRequestsList', 'changeRequestsDetail', 'ridesDetail', 'driversDetail', 'driversOnboard', 'franchiseDriversOnboard',
        'configSettingsList', 'configSettingsDetail', 'configSettingsHistory', 'configCities', 'configBanners', 'configFaqs', 'configAppVersions', 'configServiceability', 'configVehicleTypes',
        'notificationsInApp', 'financeTransactionDetail', 'financeTransactionInvoice',
        'franchiseFeeSchedule', 'franchiseCommissionPlans', 'franchiseReferralPlans', 'franchisePayoutRules', 'franchiseRuleResolver',
        'franchisePayoutApprovals', 'franchiseLedger', 'franchiseDriverSubscriptions',
        'franchiseFeeScheduleForm', 'franchiseCommissionPlansForm', 'franchiseReferralPlansForm', 'franchisePayoutRulesForm',
        'cashDriverPayouts', 'cashOfflineHandovers', 'cashLedgerCheck',
      ].sort(),
    );
  });
});

/** Every code behind the given permission keys: what a user is granted when their UAM roles hold exactly those screens. */
function privilegesFor(...keys: string[]): string[] {
  return keys.flatMap((key) => [...(ROU_PERMISSION_PRIVILEGES[key] ?? [])]);
}

const EVERY_PRIVILEGE = Object.values(ROU_PERMISSION_PRIVILEGES).flatMap((codes) => [...codes]);

/** Signs a user in with exactly these privileges saved, the way Rider_Web leaves them for a federated remote. */
function signIn(privileges: readonly string[]): void {
  localStorage.setItem('access_token', 't');
  localStorage.setItem('user_data', JSON.stringify({ id: '1', email: 'a@b.c', name: 'A', role: 'ANY_ROLE' }));
  localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
}

function signOut(): void {
  localStorage.removeItem('access_token');
  localStorage.removeItem('user_data');
  localStorage.removeItem(ROU_PRIVILEGES_STORAGE_KEY);
}

describe('new permission keys', () => {
  function authFor(privileges: readonly string[]): AuthService {
    signIn(privileges);
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    return TestBed.inject(AuthService);
  }

  afterEach(signOut);

  it('are unlocked by the privileges mapped to them, whatever the role is called', () => {
    for (const permission of NEW_PERMISSIONS) {
      TestBed.resetTestingModule();
      expect(authFor(privilegesFor(permission)).canAccess(permission), permission).toBe(true);
      TestBed.resetTestingModule();
      expect(authFor([]).canAccess(permission), `${permission} with no privileges`).toBe(false);
    }
  });

  it('are never decided by a fixed role name', () => {
    TestBed.resetTestingModule();
    signIn([]);
    localStorage.setItem('user_data', JSON.stringify({ id: '1', email: 'a@b.c', name: 'A', role: 'SUPER_ADMIN' }));
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    expect(TestBed.inject(AuthService).canAccess('view_train_ops')).toBe(false);
  });

  it('are listed for the admin-users dialog and the profile page', () => {
    for (const permission of NEW_PERMISSIONS) {
      expect(PERMISSIONS_LIST.some((p) => p.id === permission)).toBe(true);
      expect(PERMISSION_LABEL_KEYS[permission]).toBeTruthy();
    }
  });
});

describe('ADMIN_FEATURE_ROUTES', () => {
  async function navigate(privileges: readonly string[], url: string): Promise<{ finalUrl: string; keys: string[] }> {
    signIn(privileges);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([...ADMIN_FEATURE_ROUTES, { path: 'dashboard', children: [] }])],
    });
    const router = TestBed.inject(Router);
    await router.navigateByUrl(url);
    const keys: string[] = [];
    let route: ActivatedRouteSnapshot | null = router.routerState.snapshot.root;
    while (route) {
      const key = route.data[SCREEN_KEY_ROUTE_DATA];
      if (typeof key === 'string') keys.push(key);
      route = route.firstChild;
    }
    return { finalUrl: router.url, keys };
  }

  afterEach(signOut);

  const cases: [string, string][] = [
    ['/train-admin/dashboard', ADMIN_SUB_SCREEN_KEYS.trainDashboard],
    ['/train-admin/bookings', ADMIN_SUB_SCREEN_KEYS.trainBookings],
    ['/train-admin/refunds', ADMIN_SUB_SCREEN_KEYS.trainRefunds],
    ['/train-admin/refunds/stuck', ADMIN_SUB_SCREEN_KEYS.trainStuckPayments],
    ['/train-admin/tdr', ADMIN_SUB_SCREEN_KEYS.trainTdr],
    ['/train-admin/alerts', ADMIN_SUB_SCREEN_KEYS.trainAlerts],
    ['/train-admin/vikalp', ADMIN_SUB_SCREEN_KEYS.trainVikalp],
    ['/train-admin/pnr', ADMIN_SUB_SCREEN_KEYS.trainPnr],
    ['/train-admin/reconciliation', ADMIN_SUB_SCREEN_KEYS.trainReconciliation],
    ['/train-admin/class-commissions', ADMIN_SUB_SCREEN_KEYS.trainClassCommissions],
    ['/train-admin/reports', ADMIN_SUB_SCREEN_KEYS.trainReports],
    ['/train-admin/report-jobs', ADMIN_SUB_SCREEN_KEYS.trainReportJobs],
    ['/train-admin/travel-users', ADMIN_SUB_SCREEN_KEYS.trainTravelUsers],
    ['/train-admin/irctc-accounts', ADMIN_SUB_SCREEN_KEYS.trainIrctcAccounts],
    ['/change-requests', ADMIN_SUB_SCREEN_KEYS.changeRequestsList],
    ['/change-requests/abc-123', ADMIN_SUB_SCREEN_KEYS.changeRequestsDetail],
    ['/config-settings', ADMIN_SUB_SCREEN_KEYS.configSettingsList],
    ['/config-settings/cities', ADMIN_SUB_SCREEN_KEYS.configCities],
    ['/config-settings/banners', ADMIN_SUB_SCREEN_KEYS.configBanners],
    ['/config-settings/faqs', ADMIN_SUB_SCREEN_KEYS.configFaqs],
    ['/config-settings/app-versions', ADMIN_SUB_SCREEN_KEYS.configAppVersions],
    ['/config-settings/serviceability', ADMIN_SUB_SCREEN_KEYS.configServiceability],
    ['/config-settings/vehicle-types', ADMIN_SUB_SCREEN_KEYS.configVehicleTypes],
    ['/franchise-admin/fee-schedule', ADMIN_SUB_SCREEN_KEYS.franchiseFeeSchedule],
    ['/franchise-admin/commission-plans', ADMIN_SUB_SCREEN_KEYS.franchiseCommissionPlans],
    ['/franchise-admin/referral-plans', ADMIN_SUB_SCREEN_KEYS.franchiseReferralPlans],
    ['/franchise-admin/payout-rules', ADMIN_SUB_SCREEN_KEYS.franchisePayoutRules],
    ['/franchise-admin/rule-resolver', ADMIN_SUB_SCREEN_KEYS.franchiseRuleResolver],
    ['/franchise-admin/payout-approvals', ADMIN_SUB_SCREEN_KEYS.franchisePayoutApprovals],
    ['/franchise-admin/ledger', ADMIN_SUB_SCREEN_KEYS.franchiseLedger],
    ['/franchise-admin/driver-subscriptions', ADMIN_SUB_SCREEN_KEYS.franchiseDriverSubscriptions],
    ['/franchise-admin/fee-schedule/new', ADMIN_SUB_SCREEN_KEYS.franchiseFeeScheduleForm],
    ['/franchise-admin/commission-plans/new', ADMIN_SUB_SCREEN_KEYS.franchiseCommissionPlansForm],
    ['/franchise-admin/referral-plans/new', ADMIN_SUB_SCREEN_KEYS.franchiseReferralPlansForm],
    ['/franchise-admin/payout-rules/new', ADMIN_SUB_SCREEN_KEYS.franchisePayoutRulesForm],
  ];

  it.each(cases)('%s resolves to its screen key for a user holding every privilege', { timeout: 30000 }, async (url, key) => {
    const result = await navigate(EVERY_PRIVILEGE, url);
    expect(result.finalUrl).toBe(url);
    expect(result.keys.at(-1)).toBe(key);
  });

  it('redirects the train area root to the dashboard', { timeout: 30000 }, async () => {
    const result = await navigate(EVERY_PRIVILEGE, '/train-admin');
    expect(result.finalUrl).toBe('/train-admin/dashboard');
  });

  it('enforces the privileges and falls back to /dashboard', { timeout: 60000 }, async () => {
    const trainOnly = privilegesFor('view_train_ops');
    expect((await navigate(trainOnly, '/train-admin/dashboard')).finalUrl).toBe('/train-admin/dashboard');
    expect((await navigate(trainOnly, '/change-requests')).finalUrl).toBe('/dashboard');
    expect((await navigate(privilegesFor('review_changes'), '/change-requests')).finalUrl).toBe('/change-requests');
    expect((await navigate(privilegesFor('review_changes'), '/config-settings/banners')).finalUrl).toBe('/dashboard');
    expect((await navigate(privilegesFor('manage_content'), '/config-settings/banners')).finalUrl).toBe('/config-settings/banners');
    expect((await navigate([], '/train-admin/dashboard')).finalUrl).toBe('/dashboard');
    expect((await navigate(['CONFIG_SERVICEABILITY_READ'], '/config-settings/serviceability')).finalUrl).toBe('/config-settings/serviceability');
    expect((await navigate(privilegesFor('system_config'), '/config-settings/serviceability')).finalUrl).toBe('/dashboard');
    expect((await navigate(['CONFIG_VEHICLE_TYPE_LIST_READ'], '/config-settings/vehicle-types')).finalUrl).toBe('/config-settings/vehicle-types');
    expect((await navigate(privilegesFor('system_config'), '/config-settings/vehicle-types')).finalUrl).toBe('/dashboard');
  });

  it('opens the franchise owner driver onboarding with onboard_franchise_drivers only, in owner mode, with its own screen key', { timeout: 30000 }, async () => {
    // The screen-permission map entry lives in rou-shared-lib (added with the catalog); the guard is checked against a stub here.
    async function open(granted: string[]): Promise<{ finalUrl: string; data: Record<string, unknown> }> {
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({
        providers: [
          provideHttpClient(), provideHttpClientTesting(),
          provideRouter([...ADMIN_FEATURE_ROUTES, { path: 'dashboard', children: [] }]),
          { provide: AuthService, useValue: { canAccess: (permission: string) => granted.includes(permission) } },
        ],
      });
      const router = TestBed.inject(Router);
      await router.navigateByUrl('/franchise-drivers/onboard?franchiseId=f1&franchiseCode=HYD-01');
      let route: ActivatedRouteSnapshot = router.routerState.snapshot.root;
      while (route.firstChild) route = route.firstChild;
      return { finalUrl: router.url, data: route.data };
    }
    const opened = await open(['onboard_franchise_drivers']);
    expect(opened.finalUrl).toBe('/franchise-drivers/onboard?franchiseId=f1&franchiseCode=HYD-01');
    expect(opened.data[SCREEN_KEY_ROUTE_DATA]).toBe(ADMIN_SUB_SCREEN_KEYS.franchiseDriversOnboard);
    expect(opened.data['onboardingMode']).toBe('owner');
    expect((await open(['approve_drivers'])).finalUrl).toBe('/dashboard');
  });

  it('opens each franchise screen only with its own privileges', { timeout: 60000 }, async () => {
    expect((await navigate(privilegesFor('view_payout_approvals'), '/franchise-admin/payout-approvals')).finalUrl).toBe('/franchise-admin/payout-approvals');
    expect((await navigate(privilegesFor('view_payout_approvals'), '/franchise-admin/fee-schedule')).finalUrl).toBe('/dashboard');
    expect((await navigate(privilegesFor('view_franchise_fee_schedule'), '/franchise-admin/payout-approvals')).finalUrl).toBe('/dashboard');
    expect((await navigate(['COMMISSION_STATEMENT_READ'], '/franchise-admin/ledger')).finalUrl).toBe('/franchise-admin/ledger');
    expect((await navigate([], '/franchise-admin/fee-schedule')).finalUrl).toBe('/dashboard');
    expect((await navigate(['DRIVER_SUBSCRIPTION_LIST'], '/franchise-admin/driver-subscriptions')).finalUrl).toBe('/franchise-admin/driver-subscriptions');
    expect((await navigate(['DRIVER_SUBSCRIPTION_PLAN_CREATE'], '/franchise-admin/driver-subscriptions')).finalUrl).toBe('/dashboard');
  });
});
