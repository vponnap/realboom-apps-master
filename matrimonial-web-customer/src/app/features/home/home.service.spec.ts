import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../../core/services/api.service';
import { ConnectionsService } from '../connections/connections.service';
import { InterestsService } from '../interests/interests.service';
import { MembersService } from '../members/members.service';
import { MessagesService } from '../messages/messages.service';
import { StoriesService } from '../stories/stories.service';
import { HomeService } from './home.service';
import { STORIES_ON_HOME, SUGGESTIONS_ON_HOME } from './home.constants';

describe('HomeService', () => {
  const api = { get: vi.fn() };
  const interests = { list: vi.fn() };
  const connections = { list: vi.fn() };
  const messages = { conversations: vi.fn() };
  const members = { suggestions: vi.fn() };
  const stories = { list: vi.fn() };
  let service: HomeService;

  beforeEach(() => {
    for (const m of [api.get, interests.list, connections.list, messages.conversations, members.suggestions, stories.list]) m.mockReset();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: ApiService, useValue: api },
        { provide: InterestsService, useValue: interests },
        { provide: ConnectionsService, useValue: connections },
        { provide: MessagesService, useValue: messages },
        { provide: MembersService, useValue: members },
        { provide: StoriesService, useValue: stories },
      ],
    });
    service = TestBed.inject(HomeService);
  });

  function value<T>(source: { subscribe: (fn: (v: T) => void) => unknown }): T {
    let v!: T;
    source.subscribe((x) => (v = x));
    return v;
  }

  it('returns the profile, null on 404, and rethrows other errors', () => {
    api.get.mockReturnValueOnce(of({ id: 'p' }));
    expect(value(service.myProfile())).toEqual({ id: 'p' });
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 404 })));
    expect(value(service.myProfile())).toBeNull();
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    let status = 0;
    service.myProfile().subscribe({ error: (e) => (status = e.status) });
    expect(status).toBe(500);
    api.get.mockReturnValueOnce(throwError(() => new Error('x')));
    let msg = '';
    service.myProfile().subscribe({ error: (e) => (msg = e.message) });
    expect(msg).toBe('x');
  });

  it('reads the account state, and gives null when it cannot be read', () => {
    api.get.mockReturnValueOnce(of({ accountStatus: 'PENDING_ACTIVATION' }));
    expect(value(service.accountStatus())).toBe('PENDING_ACTIVATION');
    expect(api.get).toHaveBeenLastCalledWith('/account/me');
    api.get.mockReturnValueOnce(of({}));
    expect(value(service.accountStatus())).toBeNull();
    api.get.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    expect(value(service.accountStatus())).toBeNull();
  });

  it('builds the tile counts from single-row requests', () => {
    interests.list.mockReturnValue(of({ totalElements: 3 }));
    connections.list.mockImplementation((kind: string) => of({ totalElements: kind === 'viewers' ? 7 : 2 }));
    messages.conversations.mockReturnValue(of({ totalElements: 5 }));
    expect(value(service.stats())).toEqual({ pendingInterests: 3, viewers: 7, favorites: 2, conversations: 5 });
    expect(interests.list).toHaveBeenCalledWith('received', 'PENDING', 0, 1);
  });

  it('leaves only the failing tile empty', () => {
    interests.list.mockReturnValue(throwError(() => new Error('down')));
    connections.list.mockReturnValue(of({ totalElements: 1 }));
    messages.conversations.mockReturnValue(of({ totalElements: 4 }));
    expect(value(service.stats())).toEqual({ pendingInterests: null, viewers: 1, favorites: 1, conversations: 4 });
  });

  it('shows the first few suggestions as cards, or none on failure', () => {
    const matches = Array.from({ length: 9 }, (_, i) => ({ profileId: `p${i}`, fullName: `N${i}`, age: 30, city: 'Pune', state: 'MH', score: 1 }));
    members.suggestions.mockReturnValueOnce(of(matches));
    const cards = value(service.suggestions());
    expect(cards).toHaveLength(SUGGESTIONS_ON_HOME);
    expect(cards[0]).toMatchObject({ profileId: 'p0', place: 'Pune, MH' });
    members.suggestions.mockReturnValueOnce(throwError(() => new Error('x')));
    expect(value(service.suggestions())).toEqual([]);
  });

  it('shows the newest stories from the wall, or none on failure', () => {
    stories.list.mockReturnValueOnce(of({ content: [{ id: 1 }, { id: 2 }, { id: 3 }] }));
    expect(value(service.latestStories())).toHaveLength(STORIES_ON_HOME);
    expect(stories.list).toHaveBeenCalledWith('wall', 0);
    stories.list.mockReturnValueOnce(throwError(() => new Error('x')));
    expect(value(service.latestStories())).toEqual([]);
  });
});
