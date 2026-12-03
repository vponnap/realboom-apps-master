/** Audit screen key of the public opening page (never rename or translate once released). */
export const LANDING_SCREEN_KEY = 'landing.home';

/** Where the page's buttons lead. */
export const LANDING_PATHS = {
  login: '/login',
  register: '/register',
  terms: '/legal/terms',
  privacy: '/legal/privacy',
} as const;

/** Reference-list categories offered as "Browse by" groups (public-options categories of matrimonial-api). */
export const LANDING_BROWSE_CATEGORIES = ['MOTHER_TONGUE', 'RELIGION', 'COMMUNITY'] as const;
export type LandingBrowseCategory = (typeof LANDING_BROWSE_CATEGORIES)[number];

/** Most values shown per "Browse by" group (the lists can be long; the full choice is in the sign-up form). */
export const LANDING_BROWSE_LIMIT = 12;

/** Translation key of each "Browse by" group's heading. */
export const LANDING_BROWSE_TITLE_KEYS: Readonly<Record<LandingBrowseCategory, string>> = {
  MOTHER_TONGUE: 'customerApp.landing.browse.motherTongue',
  RELIGION: 'customerApp.landing.browse.religion',
  COMMUNITY: 'customerApp.landing.browse.community',
};

/** Icon of each "Browse by" group. */
export const LANDING_BROWSE_ICONS: Readonly<Record<LandingBrowseCategory, string>> = {
  MOTHER_TONGUE: 'bi-translate',
  RELIGION: 'bi-flower1',
  COMMUNITY: 'bi-people',
};

/** Sections reachable from the top bar, in page order (`id` is the element id, `key` its translated label). */
export const LANDING_SECTIONS = [
  { id: 'how-it-works', key: 'customerApp.landing.nav.howItWorks' },
  { id: 'why-us', key: 'customerApp.landing.nav.whyUs' },
  { id: 'browse', key: 'customerApp.landing.nav.browse' },
  { id: 'about', key: 'customerApp.landing.nav.about' },
] as const;

/** A card with an icon, a title and a line of text. */
export interface LandingCard {
  icon: string;
  titleKey: string;
  textKey: string;
}

/** "How it works": the three steps from sign-up to a conversation. */
export const LANDING_STEPS: readonly LandingCard[] = [
  { icon: 'bi-person-vcard', titleKey: 'customerApp.landing.steps.create.title', textKey: 'customerApp.landing.steps.create.text' },
  { icon: 'bi-shield-check', titleKey: 'customerApp.landing.steps.review.title', textKey: 'customerApp.landing.steps.review.text' },
  { icon: 'bi-chat-heart', titleKey: 'customerApp.landing.steps.connect.title', textKey: 'customerApp.landing.steps.connect.text' },
];

/** "Why families choose us": what the service does, in plain words (no figures we cannot back up). */
export const LANDING_FEATURES: readonly LandingCard[] = [
  { icon: 'bi-patch-check', titleKey: 'customerApp.landing.features.reviewed.title', textKey: 'customerApp.landing.features.reviewed.text' },
  { icon: 'bi-eye-slash', titleKey: 'customerApp.landing.features.privacy.title', textKey: 'customerApp.landing.features.privacy.text' },
  { icon: 'bi-hand-thumbs-up', titleKey: 'customerApp.landing.features.interest.title', textKey: 'customerApp.landing.features.interest.text' },
  { icon: 'bi-stars', titleKey: 'customerApp.landing.features.matches.title', textKey: 'customerApp.landing.features.matches.text' },
  { icon: 'bi-translate', titleKey: 'customerApp.landing.features.languages.title', textKey: 'customerApp.landing.features.languages.text' },
  { icon: 'bi-journal-richtext', titleKey: 'customerApp.landing.features.stories.title', textKey: 'customerApp.landing.features.stories.text' },
];

/** Short promises shown under the hero heading. */
export const LANDING_HERO_POINTS: readonly string[] = [
  'customerApp.landing.hero.points.reviewed',
  'customerApp.landing.hero.points.private',
  'customerApp.landing.hero.points.free',
];

/** The hero's animated illustration (original artwork: a wedding mandap, linked rings, diyas; no photos of real people). */
export const LANDING_HERO_ILLUSTRATION = 'assets/illustrations/wedding-mandap.svg';
