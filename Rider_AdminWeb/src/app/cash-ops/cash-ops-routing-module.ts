import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../auth/permission-guard';
import { SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { CASH_OPS_PERMISSIONS, CASH_OPS_SCREEN_KEYS } from './cash-ops.constants';
import { DriverPayoutsScreen } from './screens/driver-payouts';
import { OfflineHandoverScreen } from './screens/offline-handover';
import { LedgerCheckScreen } from './screens/ledger-check';

/** Routes of the cash operations (mounted at `cash-ops`); each screen carries its own permission and audit screen key. */
export const CASH_OPS_ROUTES: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'driver-payouts' },
  {
    path: 'driver-payouts', component: DriverPayoutsScreen, canActivate: [permissionGuard],
    data: { permission: CASH_OPS_PERMISSIONS.driverPayouts, [SCREEN_KEY_ROUTE_DATA]: CASH_OPS_SCREEN_KEYS.driverPayouts },
  },
  {
    path: 'offline-handovers', component: OfflineHandoverScreen, canActivate: [permissionGuard],
    data: { permission: CASH_OPS_PERMISSIONS.offlineHandovers, [SCREEN_KEY_ROUTE_DATA]: CASH_OPS_SCREEN_KEYS.offlineHandovers },
  },
  {
    path: 'ledger-check', component: LedgerCheckScreen, canActivate: [permissionGuard],
    data: { permission: CASH_OPS_PERMISSIONS.ledgerCheck, [SCREEN_KEY_ROUTE_DATA]: CASH_OPS_SCREEN_KEYS.ledgerCheck },
  },
];

@NgModule({
  imports: [RouterModule.forChild(CASH_OPS_ROUTES)],
  exports: [RouterModule],
})
export class CashOpsRoutingModule {}
