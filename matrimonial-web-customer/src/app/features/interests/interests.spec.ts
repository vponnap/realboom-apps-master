import { ComponentFixture } from '@angular/core/testing';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { of, Subject, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Interests } from './interests';
import { Interest } from './interests.models';
import { InterestsService } from './interests.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

function interest(id: string, status: Interest['status'], over: Partial<Interest> = {}): Interest {
  return {
    id, status, senderProfileId: `s-${id}`, senderFullName: `Sender ${id}`, receiverProfileId: `r-${id}`, receiverFullName: `Receiver ${id}`,
    createdAt: '2026-01-02T00:00:00Z', updatedAt: '2026-01-02T00:00:00Z', messagingAllowed: false, ...over,
  };
}
const page = (content: Interest[], last = true, totalElements = content.length) => ({ content, last, totalElements });

describe('Interests', () => {
  const service = { list: vi.fn(), accept: vi.fn(), decline: vi.fn(), withdraw: vi.fn() };
  const dialog = { confirm: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };
  let fixture: ComponentFixture<Interests>;
  let cmp: Interests;

  function open(): void {
    fixture = createComponent(Interests, {
      providers: [
        { provide: InterestsService, useValue: service },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(service), dialog.confirm, toast.success, toast.error]) m.mockReset();
    service.list.mockReturnValue(of(page([interest('1', 'PENDING'), interest('2', 'ACCEPTED', { messagingAllowed: true })])));
  });

  it('loads the received interests and shows each sender with accept and decline for pending ones', () => {
    open();
    expect(service.list).toHaveBeenCalledWith('received', '', 0, 12);
    const rows = host(fixture).querySelectorAll('.interest');
    expect(rows).toHaveLength(2);
    expect(textOf(rows[0].querySelector('.interest__name'))).toBe('Sender 1');
    expect(textOf(rows[0].querySelector('.interest__status'))).toBe('Pending');
    expect(Array.from(rows[0].querySelectorAll('button')).map(textOf)).toEqual(['Decline', 'Accept']);
    // The accepted one can be messaged and viewed, with no accept/decline.
    expect(rows[1].querySelectorAll('button')).toHaveLength(0);
    expect(rows[1].querySelectorAll('a.btn-primary, a.btn-secondary')).toHaveLength(2);
  });

  it('shows the receiver and a withdraw button on the sent tab', () => {
    open();
    cmp.setDirection('sent');
    refresh(fixture);
    expect(service.list).toHaveBeenLastCalledWith('sent', '', 0, 12);
    const first = host(fixture).querySelector('.interest') as HTMLElement;
    expect(textOf(first.querySelector('.interest__name'))).toBe('Receiver 1');
    expect(Array.from(first.querySelectorAll('button')).map(textOf)).toEqual(['Withdraw']);
  });

  it('does not reload when the same tab is chosen again', () => {
    open();
    cmp.setDirection('received');
    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('filters by status and goes back to the first page', () => {
    open();
    cmp.page = 3;
    cmp.setStatus('ACCEPTED');
    expect(service.list).toHaveBeenLastCalledWith('received', 'ACCEPTED', 0, 12);
  });

  it('shows an empty message per tab', () => {
    service.list.mockReturnValue(of(page([])));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    expect(host(fixture).querySelector('.interests-list')).toBeNull();
    const action = host(fixture).querySelector<HTMLAnchorElement>('[data-testid="empty-action"]');
    expect(textOf(action)).toContain('Browse matches');
    expect(action?.getAttribute('href')).toBe('/search');
  });

  it('shows a retryable error when loading fails', () => {
    service.list.mockReturnValueOnce(throwError(() => new Error('down')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    service.list.mockReturnValueOnce(of(page([interest('1', 'PENDING')])));
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).toBeNull();
    expect(host(fixture).querySelectorAll('.interest')).toHaveLength(1);
  });

  it('pages forwards and back', () => {
    service.list.mockReturnValue(of(page([interest('1', 'PENDING')], false, 30)));
    open();
    const pager = host(fixture).querySelector('.cu-pager') as HTMLElement;
    expect(pager).not.toBeNull();
    const [prev, next] = Array.from(pager.querySelectorAll('button'));
    expect(prev.disabled).toBe(true);
    expect(next.disabled).toBe(false);
    next.click();
    expect(service.list).toHaveBeenLastCalledWith('received', '', 1, 12);
    cmp.goTo(-5);
    expect(cmp.page).toBe(0);
  });

  it('accepts an interest, thanks the member and reloads', () => {
    service.accept.mockReturnValue(of(interest('1', 'ACCEPTED')));
    open();
    cmp.accept(cmp.items[0]);
    expect(service.accept).toHaveBeenCalledWith('1');
    expect(toast.success).toHaveBeenCalledWith('Interest accepted.');
    expect(service.list).toHaveBeenCalledTimes(2);
    expect(cmp.actingId).toBeNull();
  });

  it('declines an interest', () => {
    service.decline.mockReturnValue(of(interest('1', 'DECLINED')));
    open();
    cmp.decline(cmp.items[0]);
    expect(service.decline).toHaveBeenCalledWith('1');
    expect(toast.success).toHaveBeenCalled();
  });

  it('disables only the buttons of the interest being acted on', () => {
    const pending = new Subject<Interest>();
    service.accept.mockReturnValue(pending);
    service.list.mockReturnValue(of(page([interest('1', 'PENDING'), interest('3', 'PENDING')])));
    open();
    cmp.accept(cmp.items[0]);
    refresh(fixture);
    const rows = host(fixture).querySelectorAll('.interest');
    expect(Array.from(rows[0].querySelectorAll('button')).every((b) => b.disabled)).toBe(true);
    expect(Array.from(rows[1].querySelectorAll('button')).every((b) => !b.disabled)).toBe(true);
    pending.complete();
  });

  it('reports a failed action with an error toast and does not reload', () => {
    service.accept.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.accept(cmp.items[0]);
    expect(toast.error).toHaveBeenCalled();
    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('asks before withdrawing and withdraws on confirm', () => {
    dialog.confirm.mockReturnValue(of(true));
    service.withdraw.mockReturnValue(of(undefined));
    open();
    cmp.setDirection('sent');
    cmp.withdraw(cmp.items[0]);
    expect(dialog.confirm).toHaveBeenCalledWith(expect.objectContaining({ variant: 'danger' }));
    expect(dialog.confirm.mock.calls[0][0].message).toContain('Receiver 1');
    expect(service.withdraw).toHaveBeenCalledWith('1');
    expect(toast.success).toHaveBeenCalled();
  });

  it('does nothing when the withdraw is not confirmed', () => {
    dialog.confirm.mockReturnValue(of(false));
    open();
    cmp.withdraw(cmp.items[0]);
    expect(service.withdraw).not.toHaveBeenCalled();
  });
});
