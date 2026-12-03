/**
 * The sidebar groups its many sections into a few areas, and shows one area at a time (chosen with the area switcher), so
 * the menu stays short. Sections that no area lists, and the sections of NAV_ALWAYS_VISIBLE_SECTIONS, show in every area.
 * `label` is an i18n key (nav.areas.*).
 */

import type { NavSection } from './nav-items.constants';

export interface NavArea {
  key: string;
  /** i18n key of the area's name. */
  label: string;
  icon: string;
  sections: ReadonlyArray<NavSection>;
}

/** The choice that lists every area's sections at once. */
export const NAV_AREA_ALL = 'all';

export const NAV_AREAS: ReadonlyArray<NavArea> = [
  {
    key: 'admin',
    label: 'nav.areas.admin',
    icon: 'bi-shield-check',
    sections: [
      'nav.sections.adminStep1Access',
      'nav.sections.adminSetup',
      'nav.sections.adminStep2VehiclesFares',
      'nav.sections.adminStep3AppContent',
      'nav.sections.adminOperations',
      'nav.sections.adminPeopleFleet',
      'nav.sections.adminFinance',
    ],
  },
  {
    key: 'train',
    label: 'nav.areas.train',
    icon: 'bi-train-front',
    sections: ['nav.sections.trainSetup', 'nav.sections.trainOperations', 'nav.sections.trainReconciliation'],
  },
  { key: 'matrimony', label: 'nav.areas.matrimony', icon: 'bi-heart', sections: ['nav.sections.matrimonySetup', 'nav.sections.matrimonyOperations', 'nav.sections.matrimonyAgent', 'nav.sections.matrimonyInsights'] },
  { key: 'wallet', label: 'nav.areas.wallet', icon: 'bi-wallet2', sections: ['nav.sections.wallet', 'nav.sections.walletAgent', 'nav.sections.walletSetup', 'nav.sections.walletOperations'] },
  { key: 'reports', label: 'nav.areas.reports', icon: 'bi-bar-chart-line', sections: ['nav.sections.reports', 'nav.sections.reportsSetup', 'nav.sections.reportsRun'] },
  {
    key: 'access',
    label: 'nav.areas.access',
    icon: 'bi-people',
    sections: [
      'nav.sections.account',
      'nav.sections.accessStep1Organization',
      'nav.sections.accessStep2Organization',
      'nav.sections.accessStep2System',
      'nav.sections.accessStep3People',
      'nav.sections.accessStep4FranchiseSetup',
      'nav.sections.accessStep5FranchiseMoney',
      'nav.sections.accessStep6Franchises',
      'nav.sections.accessDaily',
      'nav.sections.accessMine',
    ],
  },
  { key: 'food', label: 'nav.areas.food', icon: 'bi-basket', sections: ['nav.sections.foodDelivery'] },
  { key: 'developer', label: 'nav.areas.developer', icon: 'bi-code-slash', sections: ['nav.sections.developerTools', 'nav.sections.qaAutomation'] },
];

/** Sections shown whichever area is chosen (the daily landing page and what is waiting for the user). */
export const NAV_ALWAYS_VISIBLE_SECTIONS: ReadonlyArray<NavSection> = ['nav.sections.main'];

/** localStorage keys: the chosen area, the starred pages and the recently opened ones. */
export const NAV_AREA_STATE_KEY = 'sidebar.area';
export const NAV_FAVOURITES_STATE_KEY = 'sidebar.favourites';
export const NAV_RECENTS_STATE_KEY = 'sidebar.recents';

export const NAV_FAVOURITES_MAX = 10;
export const NAV_RECENTS_MAX = 5;
/** How many of the recents the sidebar lists (the rest are kept for when pages drop out). */
export const NAV_RECENTS_SHOWN = 3;
