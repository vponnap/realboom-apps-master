import { Route } from '@angular/router';
import { permissionGuard } from './auth/permission-guard';
import { FRANCHISE_DRIVER_ONBOARD_PERMISSION } from './drivers/driver-onboarding/driver-onboarding.constants';

/**
 * Top-level routes of the train-operations / change-request / settings areas. Spread into BOTH
 * app-routing-module.ts (standalone dev server) and remote-entry/admin-remote-entry-module.ts (federated remote
 * loaded by Rider_Web under /admin/**), so a screen is registered in exactly one place and the two can never
 * drift. Per-screen routes, screen keys and permissions live in each area's own routing module. The sidebar
 * entries are in Rider_Web (layout/sidebar/sidebar.ts) with `nav.items.*` keys.
 */
export const ADMIN_FEATURE_ROUTES: Route[] = [
  {
    path: 'train-admin',
    canActivate: [permissionGuard],
    data: { permission: 'view_train_ops' },
    loadChildren: () => import('./train-admin/train-admin-module').then((m) => m.TrainAdminModule),
  },
  {
    path: 'change-requests',
    canActivate: [permissionGuard],
    data: { permission: 'review_changes' },
    loadChildren: () => import('./change-requests/change-requests-module').then((m) => m.ChangeRequestsModule),
  },
  {
    // Franchise money rules and ledger; each screen carries its own permission and screen key (franchise-admin-routing-module.ts).
    path: 'franchise-admin',
    loadChildren: () => import('./franchise-admin/franchise-admin-module').then((m) => m.FranchiseAdminModule),
  },
  {
    // A franchise owner onboarding a driver into their own franchise (franchise-drivers/onboard?franchiseId=...); owners do
    // not hold approve_drivers, so this lives outside drivers/. Opened from Rider_Web's franchise drivers list.
    path: 'franchise-drivers',
    canActivate: [permissionGuard],
    data: { permission: FRANCHISE_DRIVER_ONBOARD_PERMISSION },
    loadChildren: () => import('./drivers/franchise-drivers-module').then((m) => m.FranchiseDriversModule),
  },
  {
    // Driver payouts and offline sales cash; each screen carries its own permission and screen key (cash-ops-routing-module.ts).
    path: 'cash-ops',
    loadChildren: () => import('./cash-ops/cash-ops-module').then((m) => m.CashOpsModule),
  },
  {
    // Per-route permissions (system_config / manage_content) are set inside the area's routing module.
    path: 'config-settings',
    loadChildren: () => import('./config-settings/config-settings-module').then((m) => m.ConfigSettingsAreaModule),
  },
];
