import { Injectable } from '@angular/core';
import {
  SIDEBAR_FOLDED_KIND,
  SIDEBAR_PINNED_KIND,
  SIDEBAR_PINNED_MAX,
  SIDEBAR_RECENTS_KIND,
  SIDEBAR_RECENTS_MAX,
} from './sidebar-state.constants';
import { parseStoredList, pushRecent, sidebarStorageKey, toggleListed, togglePinned } from './sidebar-state.helpers';

/**
 * What the sidebar remembers for the signed-in member: which sections are folded, which pages are pinned and which were opened
 * lately. It lives in the browser's local storage under a key that carries the member's id. Storage can be missing, full or
 * blocked (private windows, strict settings): every read and write is guarded, and the menu then simply works for the session.
 * Only menu paths and section ids are stored, never personal data.
 */
@Injectable({ providedIn: 'root' })
export class SidebarStateService {
  private userId: string | null = null;
  private folded: string[] = [];
  private pinned: string[] = [];
  private recents: string[] = [];

  /** Switches to a member (or to nobody) and loads what was remembered for them. */
  use(userId: string | null | undefined): void {
    this.userId = userId ?? null;
    this.folded = parseStoredList(this.read(SIDEBAR_FOLDED_KIND));
    this.pinned = parseStoredList(this.read(SIDEBAR_PINNED_KIND));
    this.recents = parseStoredList(this.read(SIDEBAR_RECENTS_KIND));
  }

  get pinnedPaths(): readonly string[] {
    return this.pinned;
  }

  get recentPaths(): readonly string[] {
    return this.recents;
  }

  isFolded(sectionId: string): boolean {
    return this.folded.includes(sectionId);
  }

  isPinned(path: string): boolean {
    return this.pinned.includes(path);
  }

  get pinnedFull(): boolean {
    return this.pinned.length >= SIDEBAR_PINNED_MAX;
  }

  toggleSection(sectionId: string): void {
    this.folded = toggleListed(this.folded, sectionId);
    this.write(SIDEBAR_FOLDED_KIND, this.folded);
  }

  /** Opens a section that is folded (a page inside it was opened); true when something changed. */
  unfold(sectionId: string): boolean {
    if (!this.isFolded(sectionId)) return false;
    this.folded = this.folded.filter((id) => id !== sectionId);
    this.write(SIDEBAR_FOLDED_KIND, this.folded);
    return true;
  }

  togglePinned(path: string): void {
    this.pinned = togglePinned(this.pinned, path, SIDEBAR_PINNED_MAX);
    this.write(SIDEBAR_PINNED_KIND, this.pinned);
  }

  recordVisit(path: string): void {
    this.recents = pushRecent(this.recents, path, SIDEBAR_RECENTS_MAX);
    this.write(SIDEBAR_RECENTS_KIND, this.recents);
  }

  private read(kind: string): string | null {
    try {
      return localStorage.getItem(sidebarStorageKey(kind, this.userId));
    } catch {
      return null;
    }
  }

  private write(kind: string, value: readonly string[]): void {
    try {
      localStorage.setItem(sidebarStorageKey(kind, this.userId), JSON.stringify(value));
    } catch {
      // storage unavailable or full: the choice lasts until the page is reloaded
    }
  }
}
