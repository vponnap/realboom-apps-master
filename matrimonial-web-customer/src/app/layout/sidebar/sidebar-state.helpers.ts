import {
  SIDEBAR_ANONYMOUS_ID,
  SIDEBAR_FOCUS_KEYS,
  SIDEBAR_SEARCH_INDEX,
  SIDEBAR_STATE_PREFIX,
  SidebarFocusKey,
} from './sidebar-state.constants';

/**
 * Pure helpers for the sidebar's remembered state (pinned pages, recent pages, folded sections) and for moving focus with the
 * arrow keys. No storage and no DOM here: the state service and the component do the I/O.
 */

/** The storage key of one kind of state for one member. */
export function sidebarStorageKey(kind: string, userId: string | null | undefined): string {
  return `${SIDEBAR_STATE_PREFIX}.${kind}.${userId || SIDEBAR_ANONYMOUS_ID}`;
}

/** The strings in a stored JSON array; anything else (nothing, broken JSON, another shape) is an empty list. */
export function parseStoredList(raw: string | null): string[] {
  if (!raw) return [];
  try {
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((v): v is string => typeof v === 'string') : [];
  } catch {
    return [];
  }
}

/** The page just opened goes first; an older entry of the same page is dropped; the list is cut to `max`. */
export function pushRecent(recents: readonly string[], path: string, max: number): string[] {
  return [path, ...recents.filter((p) => p !== path)].slice(0, max);
}

/** Pins the page, or unpins it when it is pinned already; a full list refuses a new pin (and is returned unchanged). */
export function togglePinned(pinned: readonly string[], path: string, max: number): string[] {
  if (pinned.includes(path)) return pinned.filter((p) => p !== path);
  return pinned.length >= max ? [...pinned] : [...pinned, path];
}

/** Adds the id to the list when it is missing, removes it when it is there. */
export function toggleListed(list: readonly string[], id: string): string[] {
  return list.includes(id) ? list.filter((v) => v !== id) : [...list, id];
}

/** Whether the key is one the arrow-key navigation handles. */
export function isFocusKey(key: string): key is SidebarFocusKey {
  return (SIDEBAR_FOCUS_KEYS as readonly string[]).includes(key);
}

/**
 * Where focus goes when `key` is pressed on the menu line at `current` (`-1` when focus is not on a line). The result is a line
 * index, or {@link SIDEBAR_SEARCH_INDEX} for "back to the search box" (up from the first line); it never leaves the list otherwise.
 */
export function nextFocusIndex(current: number, count: number, key: SidebarFocusKey): number {
  if (count <= 0) return SIDEBAR_SEARCH_INDEX;
  switch (key) {
    case 'Home':
      return 0;
    case 'End':
      return count - 1;
    case 'ArrowDown':
      return Math.min(current + 1, count - 1);
    case 'ArrowUp':
      return current <= 0 ? SIDEBAR_SEARCH_INDEX : Math.min(current - 1, count - 1);
  }
}
