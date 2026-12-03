import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { ProfileService } from '../profile/profile.service';
import { Connections } from './connections';
import { ConnectionItem, ConnectionKind } from './connections.models';
import { ConnectionsService } from './connections.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const item = (id: string, over: Partial<ConnectionItem> = {}): ConnectionItem => ({
  profileId: id, fullName: `Person ${id}`, photoId: null, when: '2026-03-04T00:00:00Z', rewardCredits: null, ...over,
});
const page = (content: ConnectionItem[], last = true, totalElements = content.length) => ({ content, last, totalElements });

describe('Connections', () => {
  const service = { list: vi.fn(), unfavorite: vi.fn(), unblock: vi.fn() };
  const profiles = { mine: vi.fn() };
  const dialog = { confirm: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };
  let data: BehaviorSubject<{ kind: ConnectionKind }>;
  let fixture: ComponentFixture<Connections>;
  let cmp: Connections;

  function open(kind: ConnectionKind): void {
    data = new BehaviorSubject({ kind });
    fixture = createComponent(Connections, {
      providers: [
        { provide: ConnectionsService, useValue: service },
        { provide: ProfileService, useValue: profiles },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouNotificationService, useValue: toast },
        { provide: ActivatedRoute, useValue: { data: data.asObservable() } },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(service), profiles.mine, dialog.confirm, toast.success, toast.error]) m.mockReset();
    service.list.mockReturnValue(of(page([item('a'), item('b')])));
    profiles.mine.mockReturnValue(of({ referralCode: 'ABC123' }));
  });

  it('lists favourites with a remove button for each', () => {
    open('favorites');
    expect(service.list).toHaveBeenCalledWith('favorites', 0);
    const rows = host(fixture).querySelectorAll('.person');
    expect(rows).toHaveLength(2);
    expect(textOf(rows[0].querySelector('.person__name'))).toBe('Person a');
    expect(rows[0].querySelector('button')).not.toBeNull();
    expect(profiles.mine).not.toHaveBeenCalled();
  });

  it('removes a favourite, then reloads', () => {
    service.unfavorite.mockReturnValue(of(undefined));
    open('favorites');
    cmp.act(cmp.items[0]);
    expect(service.unfavorite).toHaveBeenCalledWith('a');
    expect(toast.success).toHaveBeenCalled();
    expect(service.list).toHaveBeenCalledTimes(2);
    expect(cmp.actingId).toBeNull();
  });

  it('reports a failed removal', () => {
    service.unfavorite.mockReturnValue(throwError(() => new Error('x')));
    open('favorites');
    cmp.act(cmp.items[0]);
    expect(toast.error).toHaveBeenCalled();
    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('viewers have no action button', () => {
    open('viewers');
    expect(host(fixture).querySelector('.person__actions button')).toBeNull();
    cmp.act(cmp.items[0]);
    expect(service.unfavorite).not.toHaveBeenCalled();
    expect(service.unblock).not.toHaveBeenCalled();
  });

  it('asks before unblocking and unblocks on confirm; blocked names are not links', () => {
    dialog.confirm.mockReturnValue(of(true));
    service.unblock.mockReturnValue(of(undefined));
    open('blocked');
    expect(host(fixture).querySelector('a.person__name')).toBeNull();
    cmp.act(cmp.items[1]);
    expect(dialog.confirm.mock.calls[0][0].message).toContain('Person b');
    expect(service.unblock).toHaveBeenCalledWith('b');
    expect(toast.success).toHaveBeenCalled();
  });

  it('leaves a blocked member blocked when the dialog is cancelled', () => {
    dialog.confirm.mockReturnValue(of(false));
    open('blocked');
    cmp.act(cmp.items[0]);
    expect(service.unblock).not.toHaveBeenCalled();
  });

  it('shows the referral code and what each referral earned', () => {
    service.list.mockReturnValue(of(page([item('a', { rewardCredits: 50 }), item('b')])));
    open('referrals');
    expect(textOf(host(fixture).querySelector('.people__code strong'))).toBe('ABC123');
    const rewards = Array.from(host(fixture).querySelectorAll('.person__reward')).map(textOf);
    expect(rewards[0]).toContain('50');
    expect(rewards[1]).not.toContain('50');
    expect(rewards[1]).not.toBe(rewards[0]);
  });

  it('shows no code when the profile fails to load or has none', () => {
    profiles.mine.mockReturnValue(throwError(() => new Error('x')));
    open('referrals');
    expect(cmp.referralCode).toBeNull();
    expect(host(fixture).querySelector('.people__code')).toBeNull();
  });

  it('copies the referral code to the clipboard and confirms', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    open('referrals');
    cmp.copyCode();
    await vi.waitFor(() => expect(toast.success).toHaveBeenCalled());
    expect(writeText).toHaveBeenCalledWith('ABC123');
  });

  it('copying with no code does nothing', () => {
    profiles.mine.mockReturnValue(of(null));
    open('referrals');
    cmp.copyCode();
    expect(toast.success).not.toHaveBeenCalled();
  });

  it('shows an empty message, an error with retry, and a pager', () => {
    service.list.mockReturnValueOnce(of(page([])));
    open('viewers');
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="empty-action"]')?.getAttribute('href')).toBe('/search');

    service.list.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.load();
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();

    service.list.mockReturnValue(of(page([item('a')], false, 40)));
    cmp.load();
    refresh(fixture);
    expect(host(fixture).querySelector('.cu-pager')).not.toBeNull();
    cmp.goTo(1);
    expect(service.list).toHaveBeenLastCalledWith('viewers', 1);
    cmp.goTo(-3);
    expect(cmp.page).toBe(0);
  });

  it('reloads from the first page when the route switches to another list', () => {
    open('favorites');
    cmp.page = 2;
    data.next({ kind: 'blocked' });
    expect(cmp.kind).toBe('blocked');
    expect(service.list).toHaveBeenLastCalledWith('blocked', 0);
    expect(cmp.key('title')).toBe('customerApp.connections.blocked.title');
    expect(cmp.trackItem(0, item('z'))).toBe('z');
  });
});
