/** One sidebar link. `labelKey` is a translation key. */
export interface NavItem {
  path: string;
  labelKey: string;
  /** bootstrap-icons class, e.g. `bi-house-door`. */
  icon: string;
  /** Active only on this exact URL. */
  exact?: boolean;
  /** Needs a policy switch: hidden when the deployment's engagement policy turns it off (chat, or contact disclosure). */
  feature?: 'chat' | 'contact';
  /**
   * Who sees the item, by the engagement mode the server reports: `selfService` = members of a company-run (DIRECT)
   * organization, who act on their own; `agentLed` = members onboarded by a franchise agent, who browse and ask their
   * agent to make contact. Omitted: everyone.
   */
  audience?: NavAudience;
  /** Label for agent-led members when the same screen means something else to them (e.g. Interests = requests to the agent). */
  agentLedLabelKey?: string;
}

/** The two kinds of member a menu item can be limited to. */
export type NavAudience = 'selfService' | 'agentLed';

/** A titled group of sidebar links. */
export interface NavSection {
  id: string;
  labelKey: string;
  items: readonly NavItem[];
}

/**
 * The member's menu, in the order of the mobile app's tabs. Every screen is open to any signed-in member; what a
 * member may see of another profile is decided by the API (privacy settings), not here.
 *
 * Two journeys share it (see `audience`):
 * - self-service (company-run): the full menu, unchanged: interests, chat, plans, credits, payments, referrals.
 * - agent-led (onboarded by a franchise agent): profile, matches, partner preferences, favourites, requests to the agent
 *   (the agent calls or mails, sets up a meeting, then the proposal), the agent's page and success stories. No chat, plans,
 *   credits, payments, referrals or viewers: the agent handles contact and fees.
 */
export const NAV_SECTIONS: readonly NavSection[] = [
  {
    id: 'main',
    labelKey: 'customerApp.nav.sections.main',
    items: [
      { path: '/home', labelKey: 'customerApp.nav.items.home', icon: 'bi-house-heart' },
      { path: '/search', labelKey: 'customerApp.nav.items.search', icon: 'bi-search-heart' },
      { path: '/interests', labelKey: 'customerApp.nav.items.interests', icon: 'bi-heart', agentLedLabelKey: 'customerApp.nav.items.agentRequests' },
      { path: '/messages', labelKey: 'customerApp.nav.items.messages', icon: 'bi-chat-dots', feature: 'chat', audience: 'selfService' },
      { path: '/profile', labelKey: 'customerApp.nav.items.profile', icon: 'bi-person-circle' },
    ],
  },
  {
    id: 'more',
    labelKey: 'customerApp.nav.sections.more',
    items: [
      { path: '/favorites', labelKey: 'customerApp.nav.items.favorites', icon: 'bi-star' },
      { path: '/settings/preferences', labelKey: 'customerApp.nav.items.preferences', icon: 'bi-sliders', audience: 'agentLed' },
      { path: '/viewers', labelKey: 'customerApp.nav.items.viewers', icon: 'bi-eye', audience: 'selfService' },
      { path: '/referrals', labelKey: 'customerApp.nav.items.referrals', icon: 'bi-gift', audience: 'selfService' },
      { path: '/plans', labelKey: 'customerApp.nav.items.plans', icon: 'bi-award', audience: 'selfService' },
      { path: '/credits', labelKey: 'customerApp.nav.items.credits', icon: 'bi-coin', feature: 'contact', audience: 'selfService' },
      { path: '/payments', labelKey: 'customerApp.nav.items.payments', icon: 'bi-receipt', audience: 'selfService' },
      { path: '/stories', labelKey: 'customerApp.nav.items.stories', icon: 'bi-hearts' },
      { path: '/my-agent', labelKey: 'customerApp.nav.items.myAgent', icon: 'bi-person-badge', audience: 'agentLed' },
      { path: '/help', labelKey: 'customerApp.nav.items.help', icon: 'bi-question-circle' },
      { path: '/settings', labelKey: 'customerApp.nav.items.settings', icon: 'bi-gear' },
    ],
  },
];

/** The five main screens, in the mobile app's tab order: what the phone layout's bottom tab bar shows. */
export const BOTTOM_NAV_ITEMS: readonly NavItem[] = NAV_SECTIONS.find((section) => section.id === 'main')?.items ?? [];
