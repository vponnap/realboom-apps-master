/** Translation-key prefix for the dashboard screen. */
export const DASHBOARD_I18N = 'matrimonyOps.dashboard.';

/** The moderation queues the "needs your decision" list watches: the summary field that counts each, its icon, screen and label key. */
export interface DashboardQueueDefinition {
  key: 'pendingReviewProfiles' | 'pendingReports' | 'pendingSuccessStories';
  icon: string;
  /** Link relative to the dashboard route (its siblings are the other ops screens). */
  link: string;
  /** Translation key suffix under `matrimonyOps.dashboard.home.queues`. */
  labelKey: string;
}

export const DASHBOARD_QUEUES: readonly DashboardQueueDefinition[] = [
  { key: 'pendingReviewProfiles', icon: 'bi-person-vcard', link: '../profile-review', labelKey: 'profiles' },
  { key: 'pendingReports', icon: 'bi-shield-exclamation', link: '../reports', labelKey: 'reports' },
  { key: 'pendingSuccessStories', icon: 'bi-stars', link: '../success-stories', labelKey: 'stories' },
];

/** The briefing banner shows this many notes (the money figures). */
export const DASHBOARD_BRIEFING_NOTES = 2;

/** Donut charts per row; the last row shares its width among the cards it holds. */
export const DASHBOARD_DONUTS_PER_ROW = 3;
