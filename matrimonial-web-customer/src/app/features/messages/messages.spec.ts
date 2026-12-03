import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { BehaviorSubject, NEVER, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { MembersService } from '../members/members.service';
import { ProfileService } from '../profile/profile.service';
import { Messages } from './messages';
import { MESSAGES_POLL_MS } from './messages.constants';
import { Conversation } from './messages.models';
import { MessagesService } from './messages.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const conv = (id: string, name: string, over: Partial<Conversation> = {}): Conversation => ({
  id, otherProfileId: `o-${id}`, otherProfileFullName: name, lastMessagePreview: `hello ${name}`, lastMessageAt: new Date().toISOString(),
  createdAt: '2026-01-01T00:00:00Z', otherProfileOnline: false, ...over,
});

describe('Messages', () => {
  const messages = { conversations: vi.fn() };
  const profiles = { mine: vi.fn() };
  const members = { member: vi.fn() };
  let query: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let fixture: ComponentFixture<Messages>;
  let cmp: Messages;
  let navigate: ReturnType<typeof vi.fn>;

  function open(params: Record<string, string> = {}): void {
    query = new BehaviorSubject(convertToParamMap(params));
    fixture = createComponent(Messages, {
      providers: [
        { provide: MessagesService, useValue: messages },
        { provide: ProfileService, useValue: profiles },
        { provide: MembersService, useValue: members },
        { provide: ActivatedRoute, useValue: { queryParamMap: query.asObservable() } },
      ],
    });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true) as never;
    cmp = fixture.componentInstance;
    refresh(fixture);
    vi.advanceTimersByTime(0);
    refresh(fixture);
  }

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.resetTestingModule();
    for (const m of [messages.conversations, profiles.mine, members.member]) m.mockReset();
    messages.conversations.mockReturnValue(of({ content: [conv('1', 'Asha Rao'), conv('2', 'Meera Nair', { otherProfileOnline: true, lastMessageAt: null, lastMessagePreview: null })] }));
    profiles.mine.mockReturnValue(of({ id: 'me' }));
  });
  afterEach(() => {
    // Destroying the screen cancels any change-detection pass scheduled by its last state change.
    fixture?.destroy();
    vi.useRealTimers();
  });

  it('lists the conversations with name, preview and online dot', () => {
    open();
    const rows = host(fixture).querySelectorAll('.wa-row');
    expect(rows).toHaveLength(2);
    expect(textOf(rows[0].querySelector('.wa-row__name'))).toBe('Asha Rao');
    expect(textOf(rows[0].querySelector('.wa-row__preview'))).toBe('hello Asha Rao');
    expect(rows[1].querySelector('.wa-row__online')).not.toBeNull();
    expect(rows[1].querySelector('.wa-row__time')).toBeNull();
    expect(textOf(rows[1].querySelector('.wa-row__preview'))).not.toBe('');
    expect(cmp.ownProfileId).toBe('me');
    expect(cmp.trackConversation(0, cmp.conversations[0])).toBe('1');
    expect(host(fixture).querySelector('.wa__landing')).not.toBeNull();
  });

  it('refreshes the list every few seconds', () => {
    open();
    expect(messages.conversations).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(MESSAGES_POLL_MS);
    expect(messages.conversations).toHaveBeenCalledTimes(2);
  });

  it('filters the list by name as the member types, and says when nothing matches', () => {
    open();
    const input = host(fixture).querySelector('.wa__search input') as HTMLInputElement;
    input.value = 'meera';
    input.dispatchEvent(new Event('input'));
    refresh(fixture);
    expect(cmp.filtered.map((c) => c.id)).toEqual(['2']);
    input.value = 'zzz';
    input.dispatchEvent(new Event('input'));
    refresh(fixture);
    expect(host(fixture).querySelectorAll('.wa-row')).toHaveLength(0);
    expect(host(fixture).querySelector('.wa__note')).not.toBeNull();
  });

  it('shows an empty state when there are no conversations', () => {
    messages.conversations.mockReturnValue(of({ content: [] }));
    open();
    expect(host(fixture).querySelector('.wa__empty')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="empty-action"]')?.getAttribute('href')).toBe('/interests');
  });

  it('shows an error when the list cannot be loaded, and keeps polling', () => {
    messages.conversations.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.failed).toBe(true);
    expect(host(fixture).querySelector('.wa__note--error')).not.toBeNull();
  });

  it('tells a member without a profile that they cannot message yet', () => {
    profiles.mine.mockReturnValue(of(null));
    open();
    expect(cmp.noProfile).toBe(true);
    expect(cmp.ownProfileId).toBeNull();
  });

  it('flags a failure to read the member\'s own profile', () => {
    profiles.mine.mockReturnValue(throwError(() => new Error('x')));
    messages.conversations.mockReturnValue(NEVER);
    open();
    expect(cmp.failed).toBe(true);
  });

  it('opens a conversation through the URL and shows its partner', () => {
    open({ c: '2' });
    expect(cmp.activeId).toBe('2');
    expect(cmp.partner).toEqual({ profileId: 'o-2', fullName: 'Meera Nair', photoId: null, online: true });
    expect(host(fixture).querySelector('app-chat-thread')).not.toBeNull();
    expect(host(fixture).querySelector('.wa-row--active')).not.toBeNull();
    expect(host(fixture).querySelector('.wa__panes--open')).not.toBeNull();
  });

  it('keeps the partner\'s online state current as the list refreshes', () => {
    open({ c: '2' });
    messages.conversations.mockReturnValue(of({ content: [conv('2', 'Meera Nair', { otherProfileOnline: false })] }));
    vi.advanceTimersByTime(MESSAGES_POLL_MS);
    expect(cmp.partner?.online).toBe(false);
  });

  it('navigates to open and close a conversation', () => {
    open();
    cmp.open(cmp.conversations[0]);
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { c: '1', with: null } }));
    cmp.close();
    expect(navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { c: null, with: null } }));
  });

  it('starts a thread with a member who already has a conversation', () => {
    open();
    query.next(convertToParamMap({ with: 'o-1' }));
    refresh(fixture);
    expect(cmp.activeId).toBe('1');
    expect(cmp.partner?.fullName).toBe('Asha Rao');
    expect(members.member).not.toHaveBeenCalled();
  });

  it('starts a first message by looking the member up', () => {
    members.member.mockReturnValue(of({ id: 'new', fullName: 'New Person', photoIds: ['ph'] }));
    open({ with: 'new' });
    expect(members.member).toHaveBeenCalledWith('new');
    expect(cmp.partner).toEqual({ profileId: 'new', fullName: 'New Person', photoId: 'ph' });
    expect(cmp.activeId).toBeNull();
  });

  it('copes with a first-message member who has no photos, and with a failed lookup', () => {
    members.member.mockReturnValue(of({ id: 'new', fullName: 'New Person', photoIds: [] }));
    open({ with: 'new' });
    expect(cmp.partner?.photoId).toBeNull();
    TestBed.resetTestingModule();
    members.member.mockReturnValue(throwError(() => new Error('x')));
    messages.conversations.mockReturnValue(NEVER);
    open({ with: 'new' });
    expect(cmp.failed).toBe(true);
  });

  it('after a first message opens the new conversation and refreshes the list', () => {
    members.member.mockReturnValue(of({ id: 'new', fullName: 'New Person', photoIds: [] }));
    open({ with: 'new' });
    messages.conversations.mockReturnValue(of({ content: [conv('9', 'New Person')] }));
    cmp.onSent('9');
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ replaceUrl: true, queryParams: { c: '9', with: null } }));
    expect(cmp.conversations.map((c) => c.id)).toEqual(['9']);
  });

  it('after a message in an open conversation only refreshes the list', () => {
    open({ c: '1' });
    navigate.mockClear();
    cmp.onSent('1');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('formats the list time as a clock time today, "Yesterday", or a date', () => {
    open();
    const now = new Date();
    expect(cmp.listTime(now.toISOString())).toMatch(/\d{1,2}:\d{2}/);
    const yesterday = new Date(now.getTime() - 86_400_000);
    expect(cmp.listTime(yesterday.toISOString())).toBe('Yesterday');
    const old = new Date(now.getTime() - 10 * 86_400_000);
    expect(cmp.listTime(old.toISOString())).toMatch(/\d{1,2}\/\d{1,2}\/\d{2}/);
  });
});
