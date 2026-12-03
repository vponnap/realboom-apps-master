import { describe, expect, it } from 'vitest';
import { SIDEBAR_SEARCH_INDEX } from './sidebar-state.constants';
import {
  isFocusKey,
  nextFocusIndex,
  parseStoredList,
  pushRecent,
  sidebarStorageKey,
  toggleListed,
  togglePinned,
} from './sidebar-state.helpers';

describe('sidebar state helpers', () => {
  it('builds one storage key per kind and member, with a neutral id before sign-in', () => {
    expect(sidebarStorageKey('pinned', 'u-1')).toBe('customerApp.sidebar.pinned.u-1');
    expect(sidebarStorageKey('pinned', 'u-2')).not.toBe(sidebarStorageKey('pinned', 'u-1'));
    expect(sidebarStorageKey('recents', null)).toBe('customerApp.sidebar.recents._');
    expect(sidebarStorageKey('recents', undefined)).toBe('customerApp.sidebar.recents._');
    expect(sidebarStorageKey('recents', '')).toBe('customerApp.sidebar.recents._');
  });

  it('reads a stored list and treats anything else as empty', () => {
    expect(parseStoredList('["/home","/search"]')).toEqual(['/home', '/search']);
    expect(parseStoredList('["/home",7,null,{"a":1},"/search"]')).toEqual(['/home', '/search']);
    expect(parseStoredList(null)).toEqual([]);
    expect(parseStoredList('')).toEqual([]);
    expect(parseStoredList('not json')).toEqual([]);
    expect(parseStoredList('{"a":1}')).toEqual([]);
    expect(parseStoredList('"/home"')).toEqual([]);
  });

  it('puts the newest page first, drops its older entry and cuts the list', () => {
    expect(pushRecent([], '/home', 5)).toEqual(['/home']);
    expect(pushRecent(['/a', '/b', '/c'], '/b', 5)).toEqual(['/b', '/a', '/c']);
    expect(pushRecent(['/a', '/b', '/c'], '/d', 3)).toEqual(['/d', '/a', '/b']);
    const before = ['/a'];
    pushRecent(before, '/b', 5);
    expect(before).toEqual(['/a']);
  });

  it('pins a page, unpins a pinned one, and refuses a new pin when the list is full', () => {
    expect(togglePinned([], '/a', 2)).toEqual(['/a']);
    expect(togglePinned(['/a'], '/b', 2)).toEqual(['/a', '/b']);
    expect(togglePinned(['/a', '/b'], '/a', 2)).toEqual(['/b']);
    const full = ['/a', '/b'];
    const result = togglePinned(full, '/c', 2);
    expect(result).toEqual(['/a', '/b']);
    expect(result).not.toBe(full);
  });

  it('adds an id to a list or removes it when it is there', () => {
    expect(toggleListed([], 'more')).toEqual(['more']);
    expect(toggleListed(['more'], 'main')).toEqual(['more', 'main']);
    expect(toggleListed(['more', 'main'], 'more')).toEqual(['main']);
  });

  it('knows which keys move focus', () => {
    for (const key of ['ArrowDown', 'ArrowUp', 'Home', 'End']) expect(isFocusKey(key)).toBe(true);
    for (const key of ['Enter', 'Tab', 'a', 'ArrowLeft', '']) expect(isFocusKey(key)).toBe(false);
  });

  it('moves focus down, up, to the first and to the last line without leaving the list', () => {
    expect(nextFocusIndex(0, 5, 'ArrowDown')).toBe(1);
    expect(nextFocusIndex(4, 5, 'ArrowDown')).toBe(4);
    expect(nextFocusIndex(3, 5, 'ArrowUp')).toBe(2);
    expect(nextFocusIndex(2, 5, 'Home')).toBe(0);
    expect(nextFocusIndex(2, 5, 'End')).toBe(4);
  });

  it('goes back to the search box from the first line, and also when the list is empty', () => {
    expect(nextFocusIndex(0, 5, 'ArrowUp')).toBe(SIDEBAR_SEARCH_INDEX);
    expect(nextFocusIndex(-1, 5, 'ArrowUp')).toBe(SIDEBAR_SEARCH_INDEX);
    expect(nextFocusIndex(0, 0, 'ArrowDown')).toBe(SIDEBAR_SEARCH_INDEX);
    expect(nextFocusIndex(0, 0, 'End')).toBe(SIDEBAR_SEARCH_INDEX);
  });

  it('clamps a stale index that is past the end after the list shrank', () => {
    expect(nextFocusIndex(9, 3, 'ArrowUp')).toBe(2);
    expect(nextFocusIndex(9, 3, 'ArrowDown')).toBe(2);
  });
});
