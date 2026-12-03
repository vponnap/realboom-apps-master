import { Routes } from '@angular/router';
import { FINANCE_ROUTES } from './finance/finance-routing-module';
import { NOTIFICATIONS_ROUTES } from './notifications/notifications-routing-module';
import { ADMIN_SUB_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from './shared/constants/screen-keys';

/** The key a route reports to the audit trail: the one on its own data. */
function keyOf(routes: Routes, path: string): unknown {
  return routes.find((r) => r.path === path)?.data?.[SCREEN_KEY_ROUTE_DATA];
}

describe('screen keys of the screens below a top-level route', () => {
  it('gives the in-app notifications screen a key of its own, so it is not counted as the notification list', () => {
    expect(keyOf(NOTIFICATIONS_ROUTES, 'in-app')).toBe(ADMIN_SUB_SCREEN_KEYS.notificationsInApp);
    expect(keyOf(NOTIFICATIONS_ROUTES, '')).toBeUndefined(); // the list gets admin.notifications where it is mounted
  });

  it('gives each finance detail screen its own key', () => {
    expect(keyOf(FINANCE_ROUTES, 'transactions/:id')).toBe(ADMIN_SUB_SCREEN_KEYS.financeTransactionDetail);
    expect(keyOf(FINANCE_ROUTES, 'transactions/:id/invoice')).toBe(ADMIN_SUB_SCREEN_KEYS.financeTransactionInvoice);
    expect(keyOf(FINANCE_ROUTES, '')).toBeUndefined(); // the list gets admin.finance where it is mounted
  });

  it('never reuses the key of another screen', () => {
    const keys = [
      keyOf(NOTIFICATIONS_ROUTES, 'in-app'),
      keyOf(FINANCE_ROUTES, 'transactions/:id'),
      keyOf(FINANCE_ROUTES, 'transactions/:id/invoice'),
    ] as string[];
    expect(new Set(keys).size).toBe(keys.length);
    for (const key of keys) expect(Object.values(ADMIN_SUB_SCREEN_KEYS).filter((k) => k === key)).toHaveLength(1);
  });
});
