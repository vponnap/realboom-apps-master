import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../auth/permission-guard';
import { ADMIN_SUB_SCREEN_KEYS } from '../shared/constants/screen-keys';

/**
 * Routes of the train operations area (mounted at `train-admin`, guarded by `view_train_ops` in the app
 * routing modules). One lazy module per screen under its own folder so screens can be built in parallel.
 * 'refunds/stuck' is listed before 'refunds' on purpose (both prefix-match 'refunds').
 */
const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: 'dashboard', canActivate: [permissionGuard], data: { permission: 'view_train_dashboard', screenKey: ADMIN_SUB_SCREEN_KEYS.trainDashboard },
    loadChildren: () => import('./dashboard/dashboard-module').then((m) => m.TrainAdminDashboardModule) },
  { path: 'bookings', canActivate: [permissionGuard], data: { permission: 'view_train_bookings', screenKey: ADMIN_SUB_SCREEN_KEYS.trainBookings },
    loadChildren: () => import('./bookings/bookings-module').then((m) => m.TrainAdminBookingsModule) },
  { path: 'refunds/stuck', canActivate: [permissionGuard], data: { permission: 'view_train_stuck_payments', screenKey: ADMIN_SUB_SCREEN_KEYS.trainStuckPayments },
    loadChildren: () => import('./stuck-payments/stuck-payments-module').then((m) => m.TrainAdminStuckPaymentsModule) },
  { path: 'refunds', canActivate: [permissionGuard], data: { permission: 'view_train_refunds', screenKey: ADMIN_SUB_SCREEN_KEYS.trainRefunds },
    loadChildren: () => import('./refunds/refunds-module').then((m) => m.TrainAdminRefundsModule) },
  { path: 'tdr', canActivate: [permissionGuard], data: { permission: 'view_train_tdr', screenKey: ADMIN_SUB_SCREEN_KEYS.trainTdr },
    loadChildren: () => import('./tdr/tdr-module').then((m) => m.TrainAdminTdrModule) },
  { path: 'alerts', canActivate: [permissionGuard], data: { permission: 'view_train_alerts', screenKey: ADMIN_SUB_SCREEN_KEYS.trainAlerts },
    loadChildren: () => import('./alerts/alerts-module').then((m) => m.TrainAdminAlertsModule) },
  { path: 'vikalp', canActivate: [permissionGuard], data: { permission: 'view_train_vikalp', screenKey: ADMIN_SUB_SCREEN_KEYS.trainVikalp },
    loadChildren: () => import('./vikalp/vikalp-module').then((m) => m.TrainAdminVikalpModule) },
  { path: 'pnr', canActivate: [permissionGuard], data: { permission: 'view_train_pnr', screenKey: ADMIN_SUB_SCREEN_KEYS.trainPnr },
    loadChildren: () => import('./pnr/pnr-module').then((m) => m.TrainAdminPnrModule) },
  { path: 'reconciliation', canActivate: [permissionGuard], data: { permission: 'view_train_reconciliation', screenKey: ADMIN_SUB_SCREEN_KEYS.trainReconciliation },
    loadChildren: () => import('./reconciliation/reconciliation-module').then((m) => m.TrainAdminReconciliationModule) },
  { path: 'class-commissions', canActivate: [permissionGuard], data: { permission: 'manage_train_config', screenKey: ADMIN_SUB_SCREEN_KEYS.trainClassCommissions },
    loadChildren: () => import('./class-commissions/class-commissions-module').then((m) => m.TrainAdminClassCommissionsModule) },
  { path: 'reports', canActivate: [permissionGuard], data: { permission: 'view_train_reports', screenKey: ADMIN_SUB_SCREEN_KEYS.trainReports },
    loadChildren: () => import('./reports/reports-module').then((m) => m.TrainAdminReportsModule) },
  { path: 'report-jobs', canActivate: [permissionGuard], data: { permission: 'view_train_reports', screenKey: ADMIN_SUB_SCREEN_KEYS.trainReportJobs },
    loadChildren: () => import('./report-jobs/report-jobs-module').then((m) => m.TrainAdminReportJobsModule) },
  { path: 'travel-users', canActivate: [permissionGuard], data: { permission: 'view_train_travel_users', screenKey: ADMIN_SUB_SCREEN_KEYS.trainTravelUsers },
    loadChildren: () => import('./travel-users/travel-users-module').then((m) => m.TrainAdminTravelUsersModule) },
  { path: 'irctc-accounts', canActivate: [permissionGuard], data: { permission: 'view_train_irctc_accounts', screenKey: ADMIN_SUB_SCREEN_KEYS.trainIrctcAccounts },
    loadChildren: () => import('./irctc-accounts/irctc-accounts-module').then((m) => m.TrainAdminIrctcAccountsModule) },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminRoutingModule {}
