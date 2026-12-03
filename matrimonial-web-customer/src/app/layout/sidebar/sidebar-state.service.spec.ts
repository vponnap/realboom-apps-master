import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SIDEBAR_PINNED_MAX, SIDEBAR_RECENTS_MAX } from './sidebar-state.constants';
import { SidebarStateService } from './sidebar-state.service';

describe('SidebarStateService', () => {
  let service: SidebarStateService;

  beforeEach(() => {
    TestBed.resetTestingModule();
    localStorage.clear();
    service = TestBed.inject(SidebarStateService);
    service.use('u-1');
  });

  afterEach(() => vi.restoreAllMocks());

  it('starts empty for a new member', () => {
    expect(service.pinnedPaths).toEqual([]);
    expect(service.recentPaths).toEqual([]);
    expect(service.isFolded('more')).toBe(false);
    expect(service.pinnedFull).toBe(false);
  });

  it('remembers folded sections, pins and recent pages per member', () => {
    service.toggleSection('more');
    service.togglePinned('/viewers');
    service.recordVisit('/home');
    expect(service.isFolded('more')).toBe(true);
    expect(service.isPinned('/viewers')).toBe(true);

    service.use('u-2');
    expect(service.isFolded('more')).toBe(false);
    expect(service.pinnedPaths).toEqual([]);
    expect(service.recentPaths).toEqual([]);

    service.use('u-1');
    expect(service.isFolded('more')).toBe(true);
    expect(service.pinnedPaths).toEqual(['/viewers']);
    expect(service.recentPaths).toEqual(['/home']);
  });

  it('stores only paths and section ids, under keys that carry the member id', () => {
    service.toggleSection('more');
    service.togglePinned('/viewers');
    service.recordVisit('/home');
    expect(Object.keys(localStorage).sort()).toEqual([
      'customerApp.sidebar.folded.u-1',
      'customerApp.sidebar.pinned.u-1',
      'customerApp.sidebar.recents.u-1',
    ]);
    expect(JSON.parse(localStorage.getItem('customerApp.sidebar.pinned.u-1') ?? '')).toEqual(['/viewers']);
  });

  it('uses a neutral key before anyone has signed in', () => {
    service.use(null);
    service.togglePinned('/home');
    expect(localStorage.getItem('customerApp.sidebar.pinned._')).toBe('["/home"]');
    service.use(undefined);
    expect(service.pinnedPaths).toEqual(['/home']);
  });

  it('unfolds a folded section once and reports whether it changed anything', () => {
    service.toggleSection('more');
    expect(service.unfold('more')).toBe(true);
    expect(service.isFolded('more')).toBe(false);
    expect(service.unfold('more')).toBe(false);
    expect(JSON.parse(localStorage.getItem('customerApp.sidebar.folded.u-1') ?? '')).toEqual([]);
  });

  it('keeps the newest recent pages up to the cap, without duplicates', () => {
    for (let i = 0; i < SIDEBAR_RECENTS_MAX + 3; i++) service.recordVisit(`/p${i}`);
    expect(service.recentPaths).toHaveLength(SIDEBAR_RECENTS_MAX);
    expect(service.recentPaths[0]).toBe(`/p${SIDEBAR_RECENTS_MAX + 2}`);
    service.recordVisit(`/p${SIDEBAR_RECENTS_MAX + 1}`);
    expect(service.recentPaths[0]).toBe(`/p${SIDEBAR_RECENTS_MAX + 1}`);
    expect(new Set(service.recentPaths).size).toBe(SIDEBAR_RECENTS_MAX);
  });

  it('refuses a pin beyond the limit and takes one back with a second toggle', () => {
    for (let i = 0; i < SIDEBAR_PINNED_MAX; i++) service.togglePinned(`/p${i}`);
    expect(service.pinnedFull).toBe(true);
    service.togglePinned('/extra');
    expect(service.isPinned('/extra')).toBe(false);
    service.togglePinned('/p0');
    expect(service.isPinned('/p0')).toBe(false);
    expect(service.pinnedFull).toBe(false);
  });

  it('ignores broken stored data', () => {
    localStorage.setItem('customerApp.sidebar.pinned.u-9', '{oops');
    localStorage.setItem('customerApp.sidebar.recents.u-9', '[1,2,"/ok"]');
    service.use('u-9');
    expect(service.pinnedPaths).toEqual([]);
    expect(service.recentPaths).toEqual(['/ok']);
  });

  it('still works for the session when storage cannot be read or written', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('full');
    });
    expect(() => service.use('u-1')).not.toThrow();
    service.togglePinned('/home');
    service.toggleSection('more');
    service.recordVisit('/search');
    expect(service.pinnedPaths).toEqual(['/home']);
    expect(service.isFolded('more')).toBe(true);
    expect(service.recentPaths).toEqual(['/search']);
  });
});
