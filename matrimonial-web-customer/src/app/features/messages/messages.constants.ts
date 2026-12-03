export const MESSAGES_SCREEN_KEY = 'messages.inbox';

/** Conversations loaded for the list, and messages per page of a thread. */
export const CONVERSATIONS_PAGE_SIZE = 50;
export const MESSAGES_PAGE_SIZE = 50;

/** How often the open thread and the list look for new messages while the screen is open. */
export const MESSAGES_POLL_MS = 8_000;

/** Longest message the box accepts. */
export const MESSAGE_MAX_LENGTH = 2000;

/** Biggest attachment offered (the API enforces its own limit and answers with an error). */
export const ATTACHMENT_MAX_BYTES = 10 * 1024 * 1024;

/** The reactions offered at once on a message (the "+" opens the whole emoji panel). */
export const QUICK_REACTIONS: readonly string[] = ['👍', '❤️', '😂', '😮', '😢', '🙏'];

/**
 * The animation each reaction plays when it is chosen (a class suffix: burst--tilt ...); any other emoji pops.
 * 👍 tilts up, ❤️ beats, 😂 shakes, 😮 zooms, 😢 falls, 🙏 rises.
 */
export const REACTION_EFFECTS: Readonly<Record<string, string>> = {
  '👍': 'tilt',
  '❤️': 'beat',
  '😂': 'shake',
  '😮': 'zoom',
  '😢': 'drop',
  '🙏': 'rise',
};
export const REACTION_EFFECT_DEFAULT = 'pop';

/** How long the chosen emoji's animation is kept in the page (the CSS runs about a second). */
export const REACTION_BURST_MS = 1300;

/** The emoji drawn in one burst and where each flies to (pixels from where it starts) and when it starts (seconds). */
export const REACTION_BURST_PARTICLES: readonly { dx: number; dy: number; delay: number }[] = [
  { dx: 0, dy: -46, delay: 0 },
  { dx: -26, dy: -38, delay: 0.06 },
  { dx: 26, dy: -40, delay: 0.1 },
  { dx: -14, dy: -62, delay: 0.16 },
  { dx: 16, dy: -58, delay: 0.2 },
];

/** Query parameter that opens a thread with a member who has no conversation yet. */
export const WITH_PROFILE_PARAM = 'with';

/** Query parameter that opens an existing conversation. */
export const CONVERSATION_PARAM = 'c';
