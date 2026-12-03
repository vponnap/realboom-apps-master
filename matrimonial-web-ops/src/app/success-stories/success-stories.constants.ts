import { RouCommonTableColumn } from 'rou-shared-lib';

import { OpsSuccessStory } from '../shared/models/models';
import { cellDate } from '../shared/utils/table-cells';

export const STORIES_I18N = 'matrimonyOps.successStories.';

/** A column whose heading is a translation key, resolved when the table is rendered. */
export type StoriesKeyedColumn = Omit<RouCommonTableColumn<OpsSuccessStory>, 'label'> & { labelKey: string };

/** Longest part of a story shown in the table; the rest is cut with an ellipsis. */
export const STORY_EXCERPT_LENGTH = 140;

export const STORIES_COLUMNS: StoriesKeyedColumn[] = [
  { key: 'title', labelKey: `${STORIES_I18N}columns.title` },
  {
    key: 'story',
    labelKey: `${STORIES_I18N}columns.story`,
    render: (story) =>
      story.story.length > STORY_EXCERPT_LENGTH ? `${story.story.slice(0, STORY_EXCERPT_LENGTH).trimEnd()}…` : story.story,
  },
  { key: 'status', labelKey: `${STORIES_I18N}columns.status` },
  { key: 'createdAt', labelKey: `${STORIES_I18N}columns.submitted`, render: (story) => cellDate(story.createdAt) },
];

/** Translation keys for story review status codes; an unknown code is shown as sent. */
export const STORY_STATUS_KEYS: Record<string, string> = {
  PENDING_REVIEW: 'matrimonyOps.successStories.statuses.PENDING_REVIEW',
  APPROVED: 'matrimonyOps.successStories.statuses.APPROVED',
  REJECTED: 'matrimonyOps.successStories.statuses.REJECTED',
};

/** Privilege codes (privilege.json) that unlock the actions on the success stories screen. */
export const SUCCESS_STORIES_PRIVILEGES = {
  approve: 'MATRIMONY_SUCCESS_STORY_APPROVE',
  reject: 'MATRIMONY_SUCCESS_STORY_REJECT',
} as const;
