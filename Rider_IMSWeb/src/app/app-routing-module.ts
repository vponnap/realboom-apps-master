import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { inventoryRemoteRoutes } from './inventory-remote-routes';

// Standalone-run route table (this app's own dev-server, port 4202) -- identical children to
// inventory-remote-routes.ts, the federation-exposed table the host (RailCabWeb) loads instead
// when this app runs as the 'railcab-ims' remote under /inventory/**.
const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  ...inventoryRemoteRoutes,
  { path: '**', redirectTo: 'dashboard' },
];

@NgModule({
  imports: [RouterModule.forRoot(routes, { onSameUrlNavigation: 'reload' })],
  exports: [RouterModule],
})
export class AppRoutingModule {}
