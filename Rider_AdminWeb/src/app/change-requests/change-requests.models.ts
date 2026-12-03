/**
 * DTOs of Rider_WorkflowService `changerequest/*` (ChangeRequestView, ChangeRequestDetail, JsonDiff.Result,
 * InstanceTimeline, TimelineEntry). Dates arrive as ISO strings or epoch millis (java.util.Date), so they are
 * typed `string | number`.
 */
export type ChangeRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN' | 'APPLIED' | 'STALE' | 'APPLY_FAILED';

export type DateValue = string | number;

export interface ChangeRequestView {
  id: string;
  subjectType: string;
  subjectId: string;
  title: string;
  summary: string | null;
  status: ChangeRequestStatus;
  maker: string;
  makerComment: string | null;
  checker: string | null;
  checkerComment: string | null;
  instanceId: string | null;
  flowKey: string;
  previousRequestId: string | null;
  beforeHash: string;
  createdAt: DateValue;
  decidedAt: DateValue | null;
  appliedAt: DateValue | null;
  applyAttempts: number;
  nextApplyAt: DateValue | null;
  applyError: string | null;
}

export type DiffChange = 'ADDED' | 'REMOVED' | 'CHANGED';

export interface DiffEntry {
  path: string;
  change: DiffChange;
  before: unknown;
  after: unknown;
}

export interface ChangeDiff {
  entries: DiffEntry[];
  added: number;
  removed: number;
  changed: number;
}

export interface ChangeRequestDetailView {
  request: ChangeRequestView;
  before: unknown;
  after: unknown;
  diff: ChangeDiff;
}

export interface TimelineEntry {
  at: DateValue;
  type: string;
  taskId: string | null;
  taskName: string | null;
  actor: string | null;
  decision: string | null;
  text: string | null;
  dueDate: DateValue | null;
  slaBreached: boolean | null;
  durationMillis: number | null;
  attachmentId: string | null;
}

export interface ChangeRequestTimeline {
  instanceId: string;
  processKey: string;
  processName: string;
  active: boolean;
  startedAt: DateValue;
  endedAt: DateValue | null;
  subjectType: string;
  subjectId: string;
  reference: string | null;
  outcome: string | null;
  entries: TimelineEntry[];
}

export interface ChangeRequestListParams {
  status?: ChangeRequestStatus | '';
  subjectType?: string;
  subjectId?: string;
  mine?: boolean;
  pendingForMe?: boolean;
}

/** Which tab of the list is active. */
export type ChangeRequestTab = 'all' | 'mine' | 'pendingForMe';

/** `CONFIG_SETTING` subject ids are `key|SCOPE|cityOrEmpty` (SettingChangeService). */
export interface ConfigSubject {
  key: string;
  scope: string;
  cityCode: string | null;
}

/** One printed line of a pretty-printed JSON snapshot, with the diff path it belongs to. */
export interface JsonLine {
  text: string;
  path: string;
}

export type LineHighlight = 'added' | 'removed' | 'changed' | '';
