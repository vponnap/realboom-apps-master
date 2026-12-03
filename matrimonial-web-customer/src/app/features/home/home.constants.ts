import { ReviewStatus } from './home.models';

/** Translation key of each profile review state; an unknown state shows the raw code. */
export const REVIEW_STATUS_KEYS: Readonly<Record<string, string>> = {
  PENDING_REVIEW: 'customerApp.home.status.PENDING_REVIEW',
  APPROVED: 'customerApp.home.status.APPROVED',
  REJECTED: 'customerApp.home.status.REJECTED',
};

/** Tone of the review state's badge. */
export const REVIEW_STATUS_TONES: Readonly<Record<string, 'success' | 'warning' | 'danger'>> = {
  PENDING_REVIEW: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
};

/** HTTP status the API answers a member who has no profile yet. */
export const NO_PROFILE_STATUS = 404;

export function reviewStatusKey(status: ReviewStatus): string | undefined {
  return REVIEW_STATUS_KEYS[status];
}

/** Shortcuts on the home page, in the order shown (`labelKey` reuses the menu labels). */
export const QUICK_ACTIONS: readonly { path: string; icon: string; labelKey: string }[] = [
  { path: '/search', icon: 'bi-search-heart', labelKey: 'customerApp.nav.items.search' },
  { path: '/interests', icon: 'bi-heart', labelKey: 'customerApp.nav.items.interests' },
  { path: '/messages', icon: 'bi-chat-dots', labelKey: 'customerApp.nav.items.messages' },
  { path: '/viewers', icon: 'bi-eye', labelKey: 'customerApp.nav.items.viewers' },
  { path: '/settings/preferences', icon: 'bi-sliders', labelKey: 'customerApp.settings.more.preferences' },
  { path: '/plans', icon: 'bi-award', labelKey: 'customerApp.nav.items.plans' },
];

/** How many suggested members and success stories the home page shows. */
export const SUGGESTIONS_ON_HOME = 4;
export const STORIES_ON_HOME = 2;

/**
 * What the application offers, shown as cards on the home page. Each entry's texts are under
 * `customerApp.home.highlights.<key>.title|text`.
 */
export const HIGHLIGHTS: readonly { key: string; icon: string }[] = [
  { key: 'verified', icon: 'bi-patch-check' },
  { key: 'privacy', icon: 'bi-shield-lock' },
  { key: 'chat', icon: 'bi-chat-heart' },
  { key: 'matches', icon: 'bi-stars' },
  { key: 'languages', icon: 'bi-translate' },
  { key: 'stories', icon: 'bi-hearts' },
];
