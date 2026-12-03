import { DueState, WorkspaceItem } from './workspace.models';

/** How soon an open item is due: a finished item or one without a due date has no state. */
export function dueState(item: Pick<WorkspaceItem, 'dueAt' | 'status'>, now: Date): DueState {
  if (item.status === 'DONE' || !item.dueAt) return 'none';
  const due = new Date(item.dueAt);
  if (Number.isNaN(due.getTime())) return 'none';
  if (due.getTime() < now.getTime()) return 'overdue';
  const sameDay = due.getFullYear() === now.getFullYear() && due.getMonth() === now.getMonth() && due.getDate() === now.getDate();
  return sameDay ? 'today' : 'upcoming';
}

/** The owner edits and deletes an item. */
export function canEditItem(item: Pick<WorkspaceItem, 'ownerId'>, userId: string | null | undefined): boolean {
  return !!userId && item.ownerId === userId;
}

/** The owner or the assignee ticks off a to-do or task. */
export function canTickItem(item: Pick<WorkspaceItem, 'kind' | 'ownerId' | 'assigneeId'>, userId: string | null | undefined): boolean {
  if (!userId || (item.kind !== 'TODO' && item.kind !== 'TASK')) return false;
  return item.ownerId === userId || item.assigneeId === userId;
}

/** Open items first, finished ones after, each group keeping the order it came in. */
export function openFirst<T extends Pick<WorkspaceItem, 'status'>>(items: readonly T[]): T[] {
  return [...items.filter((i) => i.status !== 'DONE'), ...items.filter((i) => i.status === 'DONE')];
}

/** The value of an `<input type="datetime-local">` (local time, no zone) for an ISO instant; empty for none or invalid. */
export function toLocalInput(iso: string | null | undefined): string {
  if (!iso) return '';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '';
  const pad = (n: number): string => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** The ISO instant of a datetime-local value (read as local time); null for empty or invalid. */
export function fromLocalInput(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}
