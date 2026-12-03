import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Layout } from './layout/layout';
import { authGuard } from './auth/auth-guard';
import { withScreenKeys } from './shared/constants/screen-keys';
import { permissionGuard } from './auth/permission-guard';
import { ADMIN_FEATURE_ROUTES } from './admin-feature-routes';

const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  {
    path: 'auth',
    loadChildren: () => import('./auth/auth-module').then(m => m.AuthModule),
  },
  {
    path: 'vendor',
    loadChildren: () => import('./vendor-portal/vendor-portal-module').then(m => m.VendorPortalModule),
  },
  {
    path: '',
    component: Layout,
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: withScreenKeys([
      {
        path: 'dashboard',
        canActivate: [permissionGuard],
        data: { permission: 'view_dashboard' },
        loadChildren: () => import('./dashboard/dashboard-module').then(m => m.DashboardModule),
      },
      {
        path: 'admin-users',
        canActivate: [permissionGuard],
        data: { permission: 'manage_roles' },
        loadChildren: () => import('./admin-users/admin-users-module').then(m => m.AdminUsersModule),
      },
      {
        path: 'drivers',
        canActivate: [permissionGuard],
        data: { permission: 'approve_drivers' },
        loadChildren: () => import('./drivers/drivers-module').then(m => m.DriversModule),
      },
      {
        path: 'vendors',
        canActivate: [permissionGuard],
        data: { permission: 'approve_vendors' },
        loadChildren: () => import('./vendors/vendors-module').then(m => m.VendorsModule),
      },
      {
        path: 'rides',
        canActivate: [permissionGuard],
        data: { permission: 'view_rides' },
        loadChildren: () => import('./rides/rides-module').then(m => m.RidesModule),
      },
      {
        path: 'sos',
        canActivate: [permissionGuard],
        data: { permission: 'view_sos' },
        loadChildren: () => import('./sos/sos-module').then(m => m.SosModule),
      },
      {
        path: 'ride-disputes',
        canActivate: [permissionGuard],
        data: { permission: 'view_ride_disputes' },
        loadChildren: () => import('./ride-disputes/ride-disputes-module').then(m => m.RideDisputesModule),
      },
      {
        path: 'customers',
        canActivate: [permissionGuard],
        data: { permission: 'view_customers' },
        loadChildren: () => import('./customers/customers-module').then(m => m.CustomersModule),
      },
      { path: 'train-bookings', loadChildren: () => import('./train-bookings/train-bookings-module').then(m => m.TrainBookingsModule) },
      { path: 'station-queue', loadChildren: () => import('./station-queue/station-queue-module').then(m => m.StationQueueModule) },
      { path: 'scheduled-cabs', loadChildren: () => import('./scheduled-cabs/scheduled-cabs-module').then(m => m.ScheduledCabsModule) },
      {
        path: 'finance',
        canActivate: [permissionGuard],
        data: { permission: 'view_financials' },
        loadChildren: () => import('./finance/finance-module').then(m => m.FinanceModule),
      },
      {
        path: 'support',
        canActivate: [permissionGuard],
        data: { permission: 'resolve_disputes' },
        loadChildren: () => import('./support/support-module').then(m => m.SupportModule),
      },
      {
        path: 'fare-engine',
        canActivate: [permissionGuard],
        data: { permission: 'manage_fares' },
        loadChildren: () => import('./fare-engine/fare-engine-module').then(m => m.FareEngineModule),
      },
      {
        path: 'fleet',
        canActivate: [permissionGuard],
        data: { permission: 'view_fleet' },
        loadChildren: () => import('./fleet/fleet-module').then(m => m.FleetModule),
      },
      {
        path: 'fleet-map',
        canActivate: [permissionGuard],
        data: { permission: 'view_fleet_map' },
        loadChildren: () => import('./fleet-map/fleet-map-module').then(m => m.FleetMapModule),
      },
      {
        path: 'analytics',
        canActivate: [permissionGuard],
        data: { permission: 'export_reports' },
        loadChildren: () => import('./analytics/analytics-module').then(m => m.AnalyticsModule),
      },
      {
        path: 'notifications',
        canActivate: [permissionGuard],
        data: { permission: 'send_notifications' },
        loadChildren: () => import('./notifications/notifications-module').then(m => m.NotificationsModule),
      },
      {
        path: 'audit',
        canActivate: [permissionGuard],
        data: { permission: 'audit_logs' },
        loadChildren: () => import('./audit/audit-module').then(m => m.AuditModule),
      },
      { path: 'audit-events', redirectTo: 'audit', pathMatch: 'full' },
      // The former Admin Settings screen (an in-memory form) is now the Settings screen backed by Rider_ConfigService.
      { path: 'settings', redirectTo: 'config-settings', pathMatch: 'full' },
      // Train operations, change requests, settings & content (stubs until each screen lands).
      ...ADMIN_FEATURE_ROUTES,
      {
        path: 'profile',
        loadChildren: () => import('./profile/profile-module').then(m => m.ProfileModule),
      },
    ]),
  },
  { path: '**', redirectTo: 'dashboard' },
];

@NgModule({
  imports: [RouterModule.forRoot(routes, { onSameUrlNavigation: 'reload' })],
  exports: [RouterModule],
})
export class AppRoutingModule {}
