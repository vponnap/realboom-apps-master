import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { permissionGuard } from '../auth/permission-guard';
import { ADMIN_FEATURE_ROUTES } from '../admin-feature-routes';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_MAX_LENGTH, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { FRANCHISE_ADMIN_ROUTES } from './franchise-admin-routing-module';
import {
  FRANCHISE_ADMIN_FORM_SCREEN_KEYS, FRANCHISE_ADMIN_PERMISSIONS, FRANCHISE_ADMIN_PRIVILEGES, FRANCHISE_ADMIN_SCREEN_KEYS, RULE_FORM_MODE_ROUTE_DATA,
  RULE_LIST_PATH_ROUTE_DATA,
} from './franchise-admin.constants';

/** The privileges each screen opens with, from docs/FRANCHISE_CORE_API.md section 11. */
const OPENS_WITH: Record<string, string[]> = {
  'fee-schedule': ['FRANCHISE_FEE_SCHEDULE_LIST'],
  'commission-plans': ['COMMISSION_PLAN_LIST', 'COMMISSION_PLAN_READ'],
  'referral-plans': ['REFERRAL_PLAN_LIST'],
  'payout-rules': ['PAYOUT_RULE_LIST'],
  'rule-resolver': ['FRANCHISE_RULE_RESOLVE_READ'],
  'payout-approvals': ['PAYOUT_REQUEST_LIST'],
  'ledger': ['LEDGER_ENTRY_LIST', 'COMMISSION_STATEMENT_READ'],
  'driver-subscriptions': ['DRIVER_SUBSCRIPTION_PLAN_LIST', 'DRIVER_SUBSCRIPTION_LIST'],
};

describe('franchise admin routes', () => {
  const screens = FRANCHISE_ADMIN_ROUTES.filter((r) => r.path && !r.data?.[RULE_FORM_MODE_ROUTE_DATA]);
  const formPages = FRANCHISE_ADMIN_ROUTES.filter((r) => r.data?.[RULE_FORM_MODE_ROUTE_DATA]);

  it('is mounted under franchise-admin in the admin feature routes', () => {
    const mounted = ADMIN_FEATURE_ROUTES.find((r) => r.path === 'franchise-admin');
    expect(mounted?.loadChildren).toBeTypeOf('function');
  });

  it('opens on the fee schedule', () => {
    expect(FRANCHISE_ADMIN_ROUTES.find((r) => r.path === '')).toMatchObject({ redirectTo: 'fee-schedule', pathMatch: 'full' });
  });

  it('guards every screen with its own permission and reports its screen key', () => {
    expect(screens.map((r) => r.path)).toEqual(Object.keys(OPENS_WITH));
    for (const route of screens) {
      expect(route.canActivate, route.path).toEqual([permissionGuard]);
      expect(route.data?.['permission'], route.path).toBeTruthy();
      const key = route.data?.[SCREEN_KEY_ROUTE_DATA] as string;
      expect(key).toMatch(/^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/);
      expect(key.length).toBeLessThanOrEqual(SCREEN_KEY_MAX_LENGTH);
    }
  });

  it('gives each rule screen its own add, change and new-version pages, opened with the list permission and their own screen key', () => {
    const lists = ['fee-schedule', 'commission-plans', 'referral-plans', 'payout-rules'];
    expect(formPages.map((r) => r.path)).toEqual(lists.flatMap((list) => [`${list}/new`, `${list}/:id/edit`, `${list}/:id/new-version`]));
    const formKeys = Object.values(FRANCHISE_ADMIN_FORM_SCREEN_KEYS);
    lists.forEach((list, index) => {
      const listRoute = screens.find((r) => r.path === list);
      expect(listRoute?.data?.[RULE_LIST_PATH_ROUTE_DATA]).toBe(list);
      const pages = formPages.filter((r) => r.data?.[RULE_LIST_PATH_ROUTE_DATA] === list);
      expect(pages.map((r) => r.data?.[RULE_FORM_MODE_ROUTE_DATA])).toEqual(['create', 'edit', 'version']);
      for (const page of pages) {
        expect(page.component).toBe(listRoute?.component);
        expect(page.canActivate).toEqual([permissionGuard]);
        expect(page.data?.['permission']).toBe(listRoute?.data?.['permission']);
        expect(page.data?.[SCREEN_KEY_ROUTE_DATA]).toBe(formKeys[index]);
      }
    });
    for (const key of formKeys) {
      expect(Object.values(ADMIN_SUB_SCREEN_KEYS).filter((k) => k === key)).toHaveLength(1);
    }
  });

  it('maps every permission key to the privileges the contract names', () => {
    for (const route of screens) {
      const permission = route.data?.['permission'] as string;
      expect(ROU_PERMISSION_PRIVILEGES[permission], route.path).toEqual(OPENS_WITH[route.path as string]);
    }
  });

  it('uses the screen keys of the contract, each once, registered with the other admin keys', () => {
    expect(Object.values(FRANCHISE_ADMIN_SCREEN_KEYS)).toEqual(screens.map((r) => r.data?.[SCREEN_KEY_ROUTE_DATA]));
    for (const key of Object.values(FRANCHISE_ADMIN_SCREEN_KEYS)) {
      expect(Object.values(ADMIN_SUB_SCREEN_KEYS).filter((k) => k === key)).toHaveLength(1);
    }
    expect(Object.values(FRANCHISE_ADMIN_PERMISSIONS)).toEqual(screens.map((r) => r.data?.['permission']));
  });

  it('names action privileges that are in the contract (exact catalogue names)', () => {
    expect(Object.values(FRANCHISE_ADMIN_PRIVILEGES).sort()).toEqual([
      'COMMISSION_PLAN_CREATE', 'COMMISSION_PLAN_READ', 'COMMISSION_PLAN_UPDATE', 'COMMISSION_STATEMENT_READ',
      'FRANCHISE_FEE_SCHEDULE_CREATE', 'FRANCHISE_FEE_SCHEDULE_READ', 'FRANCHISE_FEE_SCHEDULE_UPDATE', 'LEDGER_ENTRY_LIST', 'PAYOUT_APPROVE_UPDATE',
      'PAYOUT_RULE_CREATE', 'PAYOUT_RULE_READ', 'PAYOUT_RULE_UPDATE', 'REFERRAL_PLAN_CREATE', 'REFERRAL_PLAN_READ', 'REFERRAL_PLAN_UPDATE',
    ]);
  });
});
