import { StoryTab, SuccessStory } from './stories.models';

export const STORIES_SCREEN_KEY = 'stories.wall';

export const STORY_TABS: readonly StoryTab[] = ['wall', 'mine'];

/** Stories per page. */
export const STORIES_PAGE_SIZE = 12;

/** Limits the API enforces on a submission. */
export const STORY_TITLE_MAX = 200;
export const STORY_TEXT_MAX = 5000;

/** Accepted interests read to offer the matched members a story can be about. */
export const PARTNER_LOOKUP_SIZE = 50;

/** Tone of a story's review badge (shown on the member's own stories). */
export const STORY_STATUS_TONES: Readonly<Record<SuccessStory['status'], 'success' | 'warning' | 'danger'>> = {
  PENDING_REVIEW: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
};
