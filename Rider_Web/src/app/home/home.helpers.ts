import { NavArea } from '../layout/nav-areas.constants';
import type { NavItem } from '../layout/nav-items.constants';
import { APP_CODE_BY_SUITE_KEY, APP_LANDING_PATHS, APP_PREVIEW_COUNT, AppFilter, CORE_SUITE_APP_KEYS, PlatformCapability } from './home.constants';

/** One application of the suite as the hub shows it. */
export interface SuiteApp {
  key: string;
  icon: string;
  /** i18n key of the application's name (nav.areas.*). */
  labelKey: string;
  /** i18n key of the one-line description (home.apps.tagline.*). */
  taglineKey: string;
  /** The screens of this application that the user may open. */
  pages: NavItem[];
  /** How many screens the application has in all (including those the user may not open). */
  totalPages: number;
  /** Whether the user may open at least one screen. */
  enabled: boolean;
  /** Where "Open" goes; null when the user may open nothing here. */
  openPath: string | null;
  /** The first few screens, shown as chips. */
  preview: NavItem[];
  /** How many more screens there are than the preview shows. */
  more: number;
}

export interface SuiteStats {
  apps: number;
  available: number;
  locked: number;
  screens: number;
}

export interface CapabilityTile extends PlatformCapability {
  /** Whether the user may open the screen the tile points to. */
  open: boolean;
}

type CanOpen = (permission: string | null) => boolean;

/** Menu entries the user can see for real: not hidden, and allowed. */
function shownItems(items: ReadonlyArray<NavItem>): NavItem[] {
  return items.filter((item) => !item.hidden);
}

/** The applications of the suite (one per sidebar area, in menu order) with what the user may open in each. */
export function buildSuiteApps(items: ReadonlyArray<NavItem>, areas: ReadonlyArray<NavArea>, canOpen: CanOpen): SuiteApp[] {
  const menu = shownItems(items);
  return areas.map((area) => {
    const own = menu.filter((item) => area.sections.includes(item.section));
    const pages = own.filter((item) => canOpen(item.permission));
    const landing = (APP_LANDING_PATHS[area.key] ?? []).find((path) => pages.some((page) => page.path === path));
    const preview = pages.slice(0, APP_PREVIEW_COUNT);
    return {
      key: area.key,
      icon: area.icon,
      labelKey: area.label,
      taglineKey: `home.apps.tagline.${area.key}`,
      pages,
      totalPages: own.length,
      enabled: pages.length > 0,
      openPath: landing ?? pages[0]?.path ?? null,
      preview,
      more: Math.max(0, pages.length - preview.length),
    };
  });
}

/**
 * Whether the organization's subscriptions let an application (an area key) show at all: core tooling areas always do, the
 * others only when the catalogue code they belong to is subscribed. An area with no catalogue code (Train) never does.
 * The one subscription rule, shared by the hub, the sidebar, the header and the quick navigate.
 */
export function isAppSubscribed(areaKey: string, subscribedCodes: ReadonlyArray<string>): boolean {
  if (CORE_SUITE_APP_KEYS.includes(areaKey)) return true;
  const code = APP_CODE_BY_SUITE_KEY[areaKey];
  return !!code && subscribedCodes.some((subscribed) => subscribed.toUpperCase() === code);
}

/**
 * The applications the user should see: the organization must be subscribed to the application AND the user must be allowed in
 * (granted the application, or able to open at least one of its screens). Core tooling areas need only a screen. An application
 * with no catalogue mapping that is not a core area is hidden. A display rule only; the gateway still enforces access.
 */
export function visibleSuiteApps(
  apps: ReadonlyArray<SuiteApp>,
  subscribedCodes: ReadonlyArray<string>,
  grantedCodes: ReadonlyArray<string>,
): SuiteApp[] {
  const granted = new Set(grantedCodes.map((code) => code.toUpperCase()));
  return apps.filter((app) => {
    if (!isAppSubscribed(app.key, subscribedCodes)) return false;
    if (CORE_SUITE_APP_KEYS.includes(app.key)) return app.enabled;
    return app.enabled || granted.has(APP_CODE_BY_SUITE_KEY[app.key]);
  });
}

/** The counts shown in the hero strip. */
export function suiteStats(apps: ReadonlyArray<SuiteApp>): SuiteStats {
  const available = apps.filter((app) => app.enabled).length;
  return {
    apps: apps.length,
    available,
    locked: apps.length - available,
    screens: apps.reduce((sum, app) => sum + app.pages.length, 0),
  };
}

/**
 * The applications that match the chosen filter chip and the search text. The text is matched, ignoring case, against the
 * application's name, its description and the names of its screens (`translate` turns an i18n key into the shown text).
 */
export function filterSuiteApps(
  apps: ReadonlyArray<SuiteApp>,
  filter: AppFilter,
  query: string,
  translate: (key: string) => string,
): SuiteApp[] {
  const needle = query.trim().toLowerCase();
  return apps.filter((app) => {
    if (filter === 'available' && !app.enabled) return false;
    if (filter === 'locked' && app.enabled) return false;
    if (!needle) return true;
    const haystack = [translate(app.labelKey), translate(app.taglineKey), ...app.pages.map((page) => translate(page.label))];
    return haystack.some((text) => text.toLowerCase().includes(needle));
  });
}

/** The platform capability tiles, each marked open when the screen it points to is in the menu and the user may open it. */
export function resolveCapabilities(
  capabilities: ReadonlyArray<PlatformCapability>,
  items: ReadonlyArray<NavItem>,
  canOpen: CanOpen,
): CapabilityTile[] {
  const menu = shownItems(items);
  return capabilities.map((capability) => {
    const target = menu.find((item) => item.path === capability.path);
    return { ...capability, open: !!target && canOpen(target.permission) };
  });
}
