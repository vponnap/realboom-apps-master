import { StatusTone } from '../shared/ui/ui.constants';
import { ChangeRequestStatus, ChangeRequestTab, DiffChange } from './change-requests.models';

export const CR_STATUS_FILTERS: readonly ChangeRequestStatus[] = [
  'PENDING',
  'APPROVED',
  'APPLIED',
  'REJECTED',
  'WITHDRAWN',
  'STALE',
  'APPLY_FAILED',
];

export const CR_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  PENDING: 'adminChangeRequests.status.PENDING',
  APPROVED: 'adminChangeRequests.status.APPROVED',
  REJECTED: 'adminChangeRequests.status.REJECTED',
  WITHDRAWN: 'adminChangeRequests.status.WITHDRAWN',
  APPLIED: 'adminChangeRequests.status.APPLIED',
  STALE: 'adminChangeRequests.status.STALE',
  APPLY_FAILED: 'adminChangeRequests.status.APPLY_FAILED',
};

export const CR_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  PENDING: 'warning',
  APPROVED: 'info',
  APPLIED: 'success',
  REJECTED: 'danger',
  STALE: 'warning',
  APPLY_FAILED: 'danger',
  WITHDRAWN: 'neutral',
};

export const CR_DIFF_LABEL_KEYS: Readonly<Record<DiffChange, string>> = {
  ADDED: 'adminChangeRequests.detail.diff.ADDED',
  REMOVED: 'adminChangeRequests.detail.diff.REMOVED',
  CHANGED: 'adminChangeRequests.detail.diff.CHANGED',
};

export const CR_DIFF_TONES: Readonly<Record<DiffChange, StatusTone>> = {
  ADDED: 'success',
  REMOVED: 'danger',
  CHANGED: 'warning',
};

export const CR_TIMELINE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  TASK_CREATED: 'adminChangeRequests.detail.timeline.types.TASK_CREATED',
  TASK_CLAIMED: 'adminChangeRequests.detail.timeline.types.TASK_CLAIMED',
  TASK_COMPLETED: 'adminChangeRequests.detail.timeline.types.TASK_COMPLETED',
  COMPLETED: 'adminChangeRequests.detail.timeline.types.TASK_COMPLETED',
  ENDED: 'adminChangeRequests.detail.timeline.types.ENDED',
  CHANGE_APPLIED: 'adminChangeRequests.detail.timeline.types.CHANGE_APPLIED',
  CHANGE_STALE: 'adminChangeRequests.detail.timeline.types.CHANGE_STALE',
  CHANGE_APPLY_FAILED: 'adminChangeRequests.detail.timeline.types.CHANGE_APPLY_FAILED',
};

export const CR_DECISION_TONES: Readonly<Record<string, StatusTone>> = {
  APPROVED: 'success',
  REJECTED: 'danger',
};

export const CR_TABS: readonly ChangeRequestTab[] = ['all', 'mine', 'pendingForMe'];

export const CR_TAB_LABEL_KEYS: Readonly<Record<ChangeRequestTab, string>> = {
  all: 'adminChangeRequests.tabs.all',
  mine: 'adminChangeRequests.tabs.mine',
  pendingForMe: 'adminChangeRequests.tabs.pendingForMe',
};

export const CR_EMPTY_KEYS: Readonly<Record<ChangeRequestTab, string>> = {
  all: 'adminChangeRequests.empty.all',
  mine: 'adminChangeRequests.empty.mine',
  pendingForMe: 'adminChangeRequests.empty.pendingForMe',
};

/** Suggestions for the free-text subject type filter. */
export const CR_SUBJECT_TYPE_SUGGESTIONS: readonly string[] = ['CONFIG_SETTING', 'PRICING_CONFIG'];

export const CR_CONFIG_SUBJECT_TYPE = 'CONFIG_SETTING';
export const CR_COMMENT_MAX = 4000;
export const CR_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
export const CR_DEFAULT_PAGE_SIZE = 20;
/** Cut-off (characters) above which a diff value is shown collapsed. */
export const CR_VALUE_PREVIEW_MAX = 120;
export const CR_PERMISSION_REVIEW = 'review_changes';
/** Statuses that show the apply panel. */
export const CR_APPLY_STATUSES: readonly ChangeRequestStatus[] = ['APPROVED', 'APPLIED', 'STALE', 'APPLY_FAILED'];

/** Columns of the change-request list (`rou-common-table`); `subjectType` also carries the subject id. */
export const CR_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'createdAt', labelKey: 'adminChangeRequests.cols.created' },
  { key: 'title', labelKey: 'adminChangeRequests.cols.title' },
  { key: 'subjectType', labelKey: 'adminChangeRequests.cols.subject' },
  { key: 'maker', labelKey: 'adminChangeRequests.cols.maker' },
  { key: 'status', labelKey: 'adminChangeRequests.cols.status' },
  { key: 'checker', labelKey: 'adminChangeRequests.cols.checker' },
  { key: 'decidedAt', labelKey: 'adminChangeRequests.cols.decided' },
];
