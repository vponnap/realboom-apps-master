/**
 * Fixed values of the sidebar's remembered state: where it is stored and how much of it is kept. Everything stored is a list of
 * menu paths or section ids (never a name, an email or any other personal data); the key carries the member's opaque id so two
 * members sharing a browser do not share a menu.
 */

/** Prefix of the storage keys; the kind and the member id follow. */
export const SIDEBAR_STATE_PREFIX = 'customerApp.sidebar';

export const SIDEBAR_FOLDED_KIND = 'folded';
export const SIDEBAR_PINNED_KIND = 'pinned';
export const SIDEBAR_RECENTS_KIND = 'recents';

/** The member id used before anyone has signed in. */
export const SIDEBAR_ANONYMOUS_ID = '_';

/** Most pages a member can pin (the whole menu has only a dozen or so links). */
export const SIDEBAR_PINNED_MAX = 5;
/** Recently opened pages remembered, and how many of them are listed. */
export const SIDEBAR_RECENTS_MAX = 5;
export const SIDEBAR_RECENTS_SHOWN = 3;

/** Keys the arrow keys move between inside the menu, and where focus lands. */
export const SIDEBAR_FOCUS_KEYS = ['ArrowDown', 'ArrowUp', 'Home', 'End'] as const;
export type SidebarFocusKey = (typeof SIDEBAR_FOCUS_KEYS)[number];

/** CSS selector of everything the arrow keys visit, in menu order. */
export const SIDEBAR_FOCUSABLE_SELECTOR = 'a.nav-quick__link, button.nav-section-label, a.nav-item';

/** Moving up from the first menu line goes to the search box: the index that stands for it. */
export const SIDEBAR_SEARCH_INDEX = -1;
