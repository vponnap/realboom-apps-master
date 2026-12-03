import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

// Exposed to the host app (RailCabWeb) as a federation remote entry point, mounted under
// /inventory/** the same way AdminWeb exposes AdminRoutes under /admin/**. The host owns
// authentication (login/JWT refresh) -- this remote assumes a valid session already exists by
// the time its routes are reached, matching AdminWeb's admin-remote-routes.ts pattern.
export const inventoryRemoteRoutes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  { path: 'dashboard', loadChildren: () => import('./dashboard/dashboard-module').then(m => m.DashboardModule) },
  { path: 'items', loadChildren: () => import('./items/items-module').then(m => m.ItemsModule) },
  { path: 'locations', loadChildren: () => import('./locations/locations-module').then(m => m.LocationsModule) },
  { path: 'ledger', loadChildren: () => import('./ledger/ledger-module').then(m => m.LedgerModule) },
  { path: 'receiving', loadChildren: () => import('./receiving/receiving-module').then(m => m.ReceivingModule) },
  { path: 'transfers', loadChildren: () => import('./transfers/transfers-module').then(m => m.TransfersModule) },
];

@NgModule({
  imports: [RouterModule.forChild(inventoryRemoteRoutes)],
  exports: [RouterModule],
})
export class InventoryRemoteEntryModule {}
