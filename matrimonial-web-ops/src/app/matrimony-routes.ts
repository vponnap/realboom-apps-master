import { Routes } from '@angular/router';

import { withScreenKeys } from './shared/constants/screen-keys';
import { MATRIMONY_ROUTE_PERMISSIONS as P, ROUTE_PERMISSION_DATA_KEY as PERM } from './shared/guards/access.constants';

/**
 * Every screen of the matrimony operations portal, as paths relative to wherever the portal is
 * mounted: under Rider_Web's '/matrimony' (see MatrimonyRemoteEntryModule) or at the root when run
 * standalone. Keep them relative - nothing here may assume the host prefix.
 * Each screen names its permission key (data.permission, checked by accessGuard against the user's privileges); the agent
 * area's screens carry theirs in AGENT_ROUTES, and 'settings' (the user's own) has none.
 */
export const MATRIMONY_CONTENT_ROUTES: Routes = withScreenKeys([
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  {
    path: 'dashboard',
    data: { [PERM]: P.dashboard },
    loadChildren: () => import('./dashboard/dashboard-module').then((m) => m.DashboardModule),
  },
  {
    path: 'insights',
    data: { [PERM]: P.insights },
    loadChildren: () => import('./insights/insights-module').then((m) => m.InsightsModule),
  },
  {
    path: 'profile-review',
    data: { [PERM]: P.profileReview },
    loadChildren: () =>
      import('./profile-review/profile-review-module').then((m) => m.ProfileReviewModule),
  },
  {
    path: 'reports',
    data: { [PERM]: P.reports },
    loadChildren: () => import('./reports/reports-module').then((m) => m.ReportsModule),
  },
  {
    path: 'photo-verification',
    data: { [PERM]: P.photoVerification },
    loadChildren: () =>
      import('./photo-verification/photo-verification-module').then((m) => m.PhotoVerificationModule),
  },
  {
    path: 'success-stories',
    data: { [PERM]: P.successStories },
    loadChildren: () =>
      import('./success-stories/success-stories-module').then((m) => m.SuccessStoriesModule),
  },
  {
    path: 'rm-cases',
    data: { [PERM]: P.rmCases },
    loadChildren: () => import('./rm-cases/rm-cases-module').then((m) => m.RmCasesModule),
  },
  {
    path: 'platform-config',
    data: { [PERM]: P.platformConfig },
    loadChildren: () =>
      import('./platform-config/platform-config-module').then((m) => m.PlatformConfigModule),
  },
  {
    path: 'agent',
    loadChildren: () => import('./agent/agent-module').then((m) => m.AgentModule),
  },
  {
    path: 'activations',
    data: { [PERM]: P.activations },
    loadChildren: () =>
      import('./activations/activations-module').then((m) => m.ActivationsModule),
  },
  {
    path: 'match-digest',
    data: { [PERM]: P.matchDigest },
    loadChildren: () =>
      import('./match-digest/match-digest-module').then((m) => m.MatchDigestModule),
  },
  {
    path: 'audit-log',
    data: { [PERM]: P.auditLog },
    loadChildren: () => import('./audit-log/audit-log-module').then((m) => m.AuditLogModule),
  },
  {
    path: 'blocks',
    data: { [PERM]: P.blocks },
    loadChildren: () => import('./blocks/blocks-module').then((m) => m.BlocksModule),
  },
  {
    path: 'payments',
    data: { [PERM]: P.payments },
    loadChildren: () => import('./payments/payments-module').then((m) => m.PaymentsModule),
  },
  {
    path: 'subscription-plans',
    data: { [PERM]: P.subscriptionPlans },
    loadChildren: () =>
      import('./subscription-plans/subscription-plans-module').then(
        (m) => m.SubscriptionPlansModule,
      ),
  },
  {
    path: 'settings',
    loadChildren: () => import('./settings/settings-module').then((m) => m.SettingsModule),
  },
  {
    path: 'operational-settings',
    data: { [PERM]: P.operationalSettings },
    loadChildren: () =>
      import('./operational-settings/operational-settings-module').then(
        (m) => m.OperationalSettingsModule,
      ),
  },
  { path: '**', redirectTo: 'dashboard' },
]);
