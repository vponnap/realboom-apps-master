/**
 * What the Applications hub (the /home screen) shows. The applications themselves are NOT listed here: they are the sidebar's
 * areas (NAV_AREAS), and the screens inside each one are the menu entries (NAV_ITEMS), so a screen added to the menu appears on
 * the hub by itself and the hub can never disagree with the menu or with what the user may open.
 */

/**
 * The screen to open first for each application, in order of preference; the first one the user may open wins. When none of them is
 * allowed the first screen the user can open in that application is used instead.
 */
export const APP_LANDING_PATHS: Readonly<Record<string, ReadonlyArray<string>>> = {
  admin: ['/admin/dashboard', '/admin/rides', '/admin/customers'],
  train: ['/admin/train-admin/dashboard', '/admin/train-admin/bookings'],
  matrimony: ['/matrimony/dashboard', '/matrimony/agent', '/matrimony/profile-review'],
  wallet: ['/wallet/home', '/wallet/agent', '/wallet/admin'],
  reports: ['/reports/home'],
  access: ['/access-management/users', '/access-management/organizations'],
  food: ['/food'],
  developer: ['/api-docs', '/service-registry'],
};

/** How many screen names a card previews before "+N more". */
export const APP_PREVIEW_COUNT = 3;

/**
 * Capabilities every application shares (sign-in and access control, approvals, audit, organizations, documents, notifications ...).
 * `path` must be a screen in the menu: its permission decides whether the tile is a link or only information.
 * The title and description are i18n keys: home.platform.<key>.title and home.platform.<key>.desc.
 */
export interface PlatformCapability {
  key: string;
  icon: string;
  path: string;
}

export const PLATFORM_CAPABILITIES: ReadonlyArray<PlatformCapability> = [
  { key: 'access', icon: 'bi-shield-lock', path: '/access-management/roles' },
  { key: 'approvals', icon: 'bi-patch-check', path: '/admin/change-requests' },
  { key: 'audit', icon: 'bi-journal-text', path: '/admin/audit' },
  { key: 'organizations', icon: 'bi-building', path: '/access-management/organizations' },
  { key: 'workflow', icon: 'bi-diagram-3', path: '/workflow' },
  { key: 'documents', icon: 'bi-file-earmark-check', path: '/document-management/document-types' },
  { key: 'communications', icon: 'bi-chat-square-text', path: '/nms-templates' },
  { key: 'integration', icon: 'bi-hdd-network', path: '/service-registry' },
  { key: 'quality', icon: 'bi-clipboard-data', path: '/qa/overview' },
];

/** The filter chips above the application grid. */
export type AppFilter = 'all' | 'available' | 'locked';
export const APP_FILTERS: ReadonlyArray<AppFilter> = ['all', 'available', 'locked'];

/**
 * Which catalogue application (UAM's ApplicationCatalogue code) each hub application belongs to. An organization sees a hub
 * application only when it is subscribed to that code. Train is deliberately NOT listed: the catalogue has no Train
 * application and it is not required for now, so the Train area is hidden everywhere (hub, sidebar, header, quick navigate).
 */
export const APP_CODE_BY_SUITE_KEY: Readonly<Record<string, string>> = {
  admin: 'BESTRIDE_RIDER_APP',
  matrimony: 'PASUPU_KUMKUMA_MATRIMONY_APP',
  wallet: 'CENTRALISED_WALLET_APP',
  food: 'FOOD_DELIVER_APP',
};

/**
 * Hub areas that are platform tooling, not catalogue applications, so no subscription applies: they show whenever the user may
 * open at least one of their screens. Any area in neither list is hidden.
 */
export const CORE_SUITE_APP_KEYS: ReadonlyArray<string> = ['access', 'reports', 'developer', 'wallet'];

/** localStorage key of the access token (its `apps` claim lists the applications the user is granted). */
export const ACCESS_TOKEN_KEY = 'access_token';
