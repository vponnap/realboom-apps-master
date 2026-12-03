import { Route } from '@angular/router';

/**
 * Stable screen keys reported to Rider_AuditService (SCREEN_VIEW events) when a matrimony screen opens. Rider_Web's
 * ScreenViewService reads the deepest `data.screenKey` of the activated route chain and reports the first dotted
 * segment (`matrimony`) as the feature, so every screen shows up under the `matrimony` feature in the AdminWeb
 * audit screen's filters (its feature/screen-key lists are built from the recorded events, nothing to register).
 *
 * Format: lower-case dotted, `^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$`, max 100 characters, no ids. NEVER rename a key
 * once released and never translate it - audit history is queried by these values. A route without an entry here
 * would fall back to a path-derived key, which the spec in screen-keys.spec.ts forbids.
 */
export const MATRIMONY_SCREEN_KEYS = {
  dashboard: 'matrimony.dashboard',
  insights: 'matrimony.insights',
  'profile-review': 'matrimony.profile-review.queue',
  reports: 'matrimony.reports',
  'photo-verification': 'matrimony.photo-verification',
  'success-stories': 'matrimony.success-stories',
  'rm-cases': 'matrimony.rm-cases',
  'platform-config': 'matrimony.platform-config',
  activations: 'matrimony.activations',
  'match-digest': 'matrimony.match-digest',
  'audit-log': 'matrimony.audit-log',
  blocks: 'matrimony.blocks',
  payments: 'matrimony.payments',
  'subscription-plans': 'matrimony.subscription-plans',
  settings: 'matrimony.settings',
  'operational-settings': 'matrimony.operational-settings',
} as const satisfies Record<string, string>;

/** Keys of the agent area's own routes (the `agent` parent route has none; each leaf screen reports its own). */
export const MATRIMONY_AGENT_SCREEN_KEYS = {
  dashboard: 'matrimony.agent.dashboard',
  addCustomer: 'matrimony.agent.add-customer',
  proposals: 'matrimony.agent.proposals',
  proposalDetail: 'matrimony.agent.proposal-detail',
  biodata: 'matrimony.agent.biodata',
  customerConsent: 'matrimony.agent.customer-consent',
  reassign: 'matrimony.agent.reassign',
  complaints: 'matrimony.agent.complaints',
  ratings: 'matrimony.agent.ratings',
  funnel: 'matrimony.agent.funnel',
  customerMedia: 'matrimony.agent.customer-media',
} as const satisfies Record<string, string>;

/** The plan editor page (create, edit, duplicate); a child of the subscription plans route, so it reports its own key. */
export const MATRIMONY_SUBSCRIPTION_PLAN_EDITOR_SCREEN_KEY = 'matrimony.subscription-plans.editor';

/** Key under which a route's screen key lives in its `data` (read by Rider_Web's ScreenViewService). */
export const SCREEN_KEY_ROUTE_DATA = 'screenKey';

/** Matches Rider_AuditService's screen key pattern. */
export const SCREEN_KEY_PATTERN = /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/;
export const SCREEN_KEY_MAX_LENGTH = 100;

/** Adds `data.screenKey` to every route whose path has an entry in {@link MATRIMONY_SCREEN_KEYS}. */
export function withScreenKeys(routes: Route[]): Route[] {
  const keys = MATRIMONY_SCREEN_KEYS as Record<string, string>;
  return routes.map((route) => {
    const key = route.path !== undefined ? keys[route.path] : undefined;
    return key ? { ...route, data: { ...route.data, [SCREEN_KEY_ROUTE_DATA]: key } } : route;
  });
}
