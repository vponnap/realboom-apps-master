import { NgModule, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule, Routes } from '@angular/router';

import { Layout } from '../layout/layout';
import { SharedModule } from '../shared/shared-module';
import { authGuard } from '../auth/auth-guard';
import { withScreenKeys } from '../shared/constants/screen-keys';
import { permissionGuard } from '../auth/permission-guard';
import { ADMIN_FEATURE_ROUTES } from '../admin-feature-routes';
import { RemoteTranslationsService } from '../shared/services/remote-translations-service';

/**
 * Federated entry point loaded by Rider_Web (the native-federation host shell) via
 * `loadRemoteModule('railcab-admin', './AdminRoutes').then(m => m.AdminRemoteEntryModule)`
 * (see Rider_Web/src/app/app-routing-module.ts, path 'admin') — that call site already existed
 * before this module did, so its exposed key ('./AdminRoutes') and exported class name
 * (AdminRemoteEntryModule) are fixed by the host, not a free choice made here.
 *
 * Mirrors app-routing-module.ts's real Layout + feature-module children exactly, minus the
 * top-level 'auth'/'vendor' siblings (Rider_Web owns its own auth flow at the host level; the
 * `auth/login` redirect below is a URL relative to the host's router, e.g. yields
 * '/auth/login' if this module is mounted at '/admin').
 *
 * Layout/Header/Sidebar are declared in SharedModule, not here or in AppModule — ngtsc's
 * NG6007 check requires exactly one owning NgModule per component across the whole compiled
 * program, even though AppModule (standalone dev-server, :4201) and this module (federated,
 * loaded by Rider_Web) are never bootstrapped together at runtime; a first attempt at
 * re-declaring them independently in both modules compiled-and-failed on exactly this. The
 * guards below have no such constraint (functions, not components). AuthService (used by both
 * guards) is `providedIn: 'root'`,
 * so it resolves fine against whichever app's root injector ends up loading it -- Rider_Web's,
 * in the federated case. Rider_Web must itself provide HttpClient (`provideHttpClient()`) for
 * AuthService's HTTP calls to work when federated; it does not need to duplicate AdminWeb's own
 * `authInterceptorFn` here, though the federated admin routes' outbound calls will only carry
 * an auth header if Rider_Web's own HttpClient config adds one (see this module's own
 * AppModule for the interceptor AdminWeb uses when running standalone) -- verify this at the
 * first real functional test rather than assuming it silently works.
 */
const routes: Routes = [
  {
    path: '',
    component: Layout,
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: withScreenKeys([
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      {
        path: 'dashboard',
        canActivate: [permissionGuard],
        data: { permission: 'view_dashboard' },
        loadChildren: () => import('../dashboard/dashboard-module').then(m => m.DashboardModule),
      },
      {
        path: 'admin-users',
        canActivate: [permissionGuard],
        data: { permission: 'manage_roles' },
        loadChildren: () => import('../admin-users/admin-users-module').then(m => m.AdminUsersModule),
      },
      {
        path: 'drivers',
        canActivate: [permissionGuard],
        data: { permission: 'approve_drivers' },
        loadChildren: () => import('../drivers/drivers-module').then(m => m.DriversModule),
      },
      {
        path: 'vendors',
        canActivate: [permissionGuard],
        data: { permission: 'approve_vendors' },
        loadChildren: () => import('../vendors/vendors-module').then(m => m.VendorsModule),
      },
      {
        path: 'rides',
        canActivate: [permissionGuard],
        data: { permission: 'view_rides' },
        loadChildren: () => import('../rides/rides-module').then(m => m.RidesModule),
      },
      {
        path: 'sos',
        canActivate: [permissionGuard],
        data: { permission: 'view_sos' },
        loadChildren: () => import('../sos/sos-module').then(m => m.SosModule),
      },
      {
        path: 'ride-disputes',
        canActivate: [permissionGuard],
        data: { permission: 'view_ride_disputes' },
        loadChildren: () => import('../ride-disputes/ride-disputes-module').then(m => m.RideDisputesModule),
      },
      {
        path: 'customers',
        canActivate: [permissionGuard],
        data: { permission: 'view_customers' },
        loadChildren: () => import('../customers/customers-module').then(m => m.CustomersModule),
      },
      { path: 'train-bookings', loadChildren: () => import('../train-bookings/train-bookings-module').then(m => m.TrainBookingsModule) },
      { path: 'station-queue', loadChildren: () => import('../station-queue/station-queue-module').then(m => m.StationQueueModule) },
      { path: 'scheduled-cabs', loadChildren: () => import('../scheduled-cabs/scheduled-cabs-module').then(m => m.ScheduledCabsModule) },
      {
        path: 'finance',
        canActivate: [permissionGuard],
        data: { permission: 'view_financials' },
        loadChildren: () => import('../finance/finance-module').then(m => m.FinanceModule),
      },
      {
        path: 'support',
        canActivate: [permissionGuard],
        data: { permission: 'resolve_disputes' },
        loadChildren: () => import('../support/support-module').then(m => m.SupportModule),
      },
      {
        path: 'fare-engine',
        canActivate: [permissionGuard],
        data: { permission: 'manage_fares' },
        loadChildren: () => import('../fare-engine/fare-engine-module').then(m => m.FareEngineModule),
      },
      {
        path: 'fleet',
        canActivate: [permissionGuard],
        data: { permission: 'view_fleet' },
        loadChildren: () => import('../fleet/fleet-module').then(m => m.FleetModule),
      },
      {
        path: 'fleet-map',
        canActivate: [permissionGuard],
        data: { permission: 'view_fleet_map' },
        loadChildren: () => import('../fleet-map/fleet-map-module').then(m => m.FleetMapModule),
      },
      {
        path: 'analytics',
        canActivate: [permissionGuard],
        data: { permission: 'export_reports' },
        loadChildren: () => import('../analytics/analytics-module').then(m => m.AnalyticsModule),
      },
      {
        path: 'notifications',
        canActivate: [permissionGuard],
        data: { permission: 'send_notifications' },
        loadChildren: () => import('../notifications/notifications-module').then(m => m.NotificationsModule),
      },
      {
        path: 'audit',
        canActivate: [permissionGuard],
        data: { permission: 'audit_logs' },
        loadChildren: () => import('../audit/audit-module').then(m => m.AuditModule),
      },
      { path: 'audit-events', redirectTo: 'audit', pathMatch: 'full' },
      // The former Admin Settings screen (an in-memory form) is now the Settings screen backed by Rider_ConfigService.
      { path: 'settings', redirectTo: 'config-settings', pathMatch: 'full' },
      // Train operations, change requests, settings & content (stubs until each screen lands).
      ...ADMIN_FEATURE_ROUTES,
      { path: 'profile', loadChildren: () => import('../profile/profile-module').then(m => m.ProfileModule) },
    ]),
  },
];

@NgModule({
  // Layout/Header/Sidebar are declared in SharedModule (imported below), not here — see
  // SharedModule's own comment on why (NG6007 across the whole compiled program, since
  // AppModule also uses them for standalone dev-server use).
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    SharedModule,
    RouterModule.forChild(routes),
  ],
})
export class AdminRemoteEntryModule {
  constructor() {
    // The host's TranslateService only knows Rider_Web's keys; add AdminWeb's.
    inject(RemoteTranslationsService).start();
  }
}
