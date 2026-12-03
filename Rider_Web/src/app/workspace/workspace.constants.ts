import { WorkspaceKind, WorkspacePriority, WorkspaceScope } from './workspace.models';

/** Stable screen key for the audit trail (never rename or translate once released). */
export const WORKSPACE_SCREEN_KEY = 'workspace.board';

/** Screen permission key (mapped to privilege codes in rou-shared-lib's rou-privilege-map.ts). */
export const WORKSPACE_PERMISSION = 'view_workspace';

/** Route of the screen (shown in the Main group of the sidebar). */
export const WORKSPACE_ROUTE = '/workspace';

/** Privilege codes (exact names from privilege.json). */
export const WORKSPACE_PRIVILEGES = {
  list: 'WORKSPACE_ITEM_LIST',
  read: 'WORKSPACE_ITEM_READ',
  create: 'WORKSPACE_ITEM_CREATE',
  update: 'WORKSPACE_ITEM_UPDATE',
  status: 'WORKSPACE_ITEM_STATUS_UPDATE',
  remove: 'WORKSPACE_ITEM_DELETE',
  summary: 'WORKSPACE_SUMMARY_READ',
} as const;

/** Gateway paths (below environment.apiUrl) of the workspace API in Rider_ConfigService. */
export const WORKSPACE_ITEMS_PATH = '/v1/config/workspace/items';
export const WORKSPACE_SUMMARY_PATH = '/v1/config/workspace/summary';

/** The API caps a page at 50 items. */
export const WORKSPACE_PAGE_SIZE = 20;
export const WORKSPACE_MAX_PAGE_SIZE = 50;

/** Limits the API enforces (the form stops the user before the server does). */
export const WORKSPACE_MAX_TITLE = 200;
export const WORKSPACE_MAX_BODY = 4000;

/** One tab of the screen: what it lists and which fields its form offers. */
export interface WorkspaceTab {
  key: 'notes' | 'todos' | 'tasks' | 'handover';
  /** i18n key of the tab's name. */
  labelKey: string;
  icon: string;
  kind: WorkspaceKind;
  /** Which items the tab lists. */
  scope: WorkspaceScope;
  titled: boolean;
  due: boolean;
  priority: boolean;
  assignee: boolean;
  reminder: boolean;
  /** Items can be ticked off. */
  status: boolean;
}

export const WORKSPACE_TABS: readonly WorkspaceTab[] = [
  { key: 'notes', labelKey: 'workspace.tabs.notes', icon: 'bi-sticky', kind: 'NOTE', scope: 'MINE', titled: true, due: false, priority: false, assignee: false, reminder: true, status: false },
  { key: 'todos', labelKey: 'workspace.tabs.todos', icon: 'bi-check2-square', kind: 'TODO', scope: 'MINE', titled: true, due: true, priority: true, assignee: false, reminder: true, status: true },
  { key: 'tasks', labelKey: 'workspace.tabs.tasks', icon: 'bi-people', kind: 'TASK', scope: 'VISIBLE', titled: true, due: true, priority: true, assignee: true, reminder: true, status: true },
  { key: 'handover', labelKey: 'workspace.tabs.handover', icon: 'bi-arrow-left-right', kind: 'HANDOVER', scope: 'VISIBLE', titled: false, due: false, priority: false, assignee: false, reminder: false, status: false },
];

export const WORKSPACE_PRIORITIES: readonly WorkspacePriority[] = ['LOW', 'NORMAL', 'HIGH'];

/** i18n key of a priority's label (the codes themselves are not translated). */
export const WORKSPACE_PRIORITY_LABEL_KEYS: Readonly<Record<WorkspacePriority, string>> = {
  LOW: 'workspace.priority.low',
  NORMAL: 'workspace.priority.normal',
  HIGH: 'workspace.priority.high',
};

/** i18n keys of the toasts and dialogs. */
export const WORKSPACE_MESSAGE_KEYS = {
  saved: 'workspace.messages.saved',
  deleted: 'workspace.messages.deleted',
  loadFailed: 'workspace.messages.loadFailed',
  saveFailed: 'workspace.messages.saveFailed',
  deleteTitle: 'workspace.delete.title',
  deleteMessage: 'workspace.delete.message',
  deleteConfirm: 'workspace.delete.confirm',
} as const;

/** The record a note is attached to (record notes of a screen use their own type, for example ONBOARDED_USER). */
export const RECORD_TYPE_ONBOARDED_USER = 'ONBOARDED_USER';
