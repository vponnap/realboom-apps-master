/** What a workspace item is (the API's enum, never translated). */
export type WorkspaceKind = 'NOTE' | 'TODO' | 'TASK' | 'RECORD_NOTE' | 'HANDOVER';

export type WorkspaceStatus = 'OPEN' | 'DONE';

export type WorkspacePriority = 'LOW' | 'NORMAL' | 'HIGH';

export type WorkspaceVisibility = 'PRIVATE' | 'SHARED';

/** Which of the items the caller may see a list narrows to. */
export type WorkspaceScope = 'VISIBLE' | 'MINE' | 'ASSIGNED' | 'INVOLVED' | 'SHARED';

/** One item as the API returns it. */
export interface WorkspaceItem {
  id: string;
  kind: WorkspaceKind;
  title: string | null;
  body: string | null;
  ownerId: string;
  assigneeId: string | null;
  visibility: WorkspaceVisibility;
  status: WorkspaceStatus;
  priority: WorkspacePriority;
  dueAt: string | null;
  remindAt: string | null;
  refType: string | null;
  refId: string | null;
  createdAt: string;
  updatedAt: string;
  completedAt: string | null;
}

/** What the screen sends to create or edit an item (the kind is ignored by an edit). */
export interface WorkspaceDraft {
  kind?: WorkspaceKind;
  title?: string | null;
  body?: string | null;
  assigneeId?: string | null;
  priority?: WorkspacePriority | null;
  dueAt?: string | null;
  remindAt?: string | null;
  refType?: string | null;
  refId?: string | null;
}

/** One page of items. */
export interface WorkspacePage {
  content: WorkspaceItem[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

/** The counters of the Today page. */
export interface WorkspaceSummary {
  openTodos: number;
  openAssigned: number;
  overdue: number;
  remindersDue: number;
}

/** What a list request narrows by; every field is optional. */
export interface WorkspaceListFilter {
  kinds?: readonly WorkspaceKind[];
  status?: WorkspaceStatus;
  priority?: WorkspacePriority;
  scope?: WorkspaceScope;
  refType?: string;
  refId?: string;
}

/** How soon an open item is due. */
export type DueState = 'none' | 'overdue' | 'today' | 'upcoming';
