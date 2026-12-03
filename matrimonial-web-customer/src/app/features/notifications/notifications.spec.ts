import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouNotificationService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Notifications } from './notifications';
import { AppNotification } from './notifications.models';
import { NotificationsService } from './notifications.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const note = (id: string, read = false): AppNotification => ({
  id, title: `Title ${id}`, message: `Message ${id}`, read, createdAt: '2026-05-06T10:00:00Z',
});
const page = (content: AppNotification[], last = true) => ({ content, last, totalElements: content.length });

describe('Notifications', () => {
  const service = { page: vi.fn(), markRead: vi.fn(), markAllRead: vi.fn() };
  const toast = { error: vi.fn(), success: vi.fn() };
  let fixture: ComponentFixture<Notifications>;
  let cmp: Notifications;

  function open(): void {
    fixture = createComponent(Notifications, {
      providers: [
        { provide: NotificationsService, useValue: service },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [...Object.values(service), toast.error, toast.success]) m.mockReset();
    service.page.mockReturnValue(of(page([note('1'), note('2', true)])));
  });

  it('lists notifications with the unread one marked', () => {
    open();
    const rows = host(fixture).querySelectorAll('.note');
    expect(rows).toHaveLength(2);
    expect(rows[0].classList.contains('note--unread')).toBe(true);
    expect(rows[1].classList.contains('note--unread')).toBe(false);
    expect(textOf(rows[0].querySelector('.note__title'))).toBe('Title 1');
    expect(textOf(rows[0].querySelector('.note__message'))).toBe('Message 1');
    expect(cmp.anyUnread).toBe(true);
  });

  it('marks one read when opened, but not one that is already read', () => {
    service.markRead.mockReturnValue(of(undefined));
    open();
    cmp.open(cmp.items[1]);
    expect(service.markRead).not.toHaveBeenCalled();
    cmp.open(cmp.items[0]);
    expect(service.markRead).toHaveBeenCalledWith('1');
    expect(cmp.items[0].read).toBe(true);
    expect(cmp.anyUnread).toBe(false);
    expect(cmp.trackItem(0, cmp.items[0])).toBe('1');
  });

  it('leaves a notification unread when marking it fails', () => {
    service.markRead.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.open(cmp.items[0]);
    expect(cmp.items[0].read).toBe(false);
  });

  it('marks everything read, and disables the button when nothing is unread', () => {
    service.markAllRead.mockReturnValue(of(undefined));
    open();
    expect((host(fixture).querySelector('[actions] button') as HTMLButtonElement).disabled).toBe(false);
    cmp.markAllRead();
    refresh(fixture);
    expect(cmp.items.every((n) => n.read)).toBe(true);
    expect((host(fixture).querySelector('[actions] button') as HTMLButtonElement).disabled).toBe(true);
  });

  it('shows an error toast when marking all read fails', () => {
    service.markAllRead.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.markAllRead();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.anyUnread).toBe(true);
  });

  it('appends the next page', () => {
    service.page.mockReturnValueOnce(of(page([note('1')], false)));
    open();
    expect(host(fixture).querySelector('.notes__more')).not.toBeNull();
    service.page.mockReturnValueOnce(of(page([note('3')], true)));
    (host(fixture).querySelector('.notes__more') as HTMLButtonElement).click();
    refresh(fixture);
    expect(cmp.items.map((n) => n.id)).toEqual(['1', '3']);
    expect(service.page).toHaveBeenLastCalledWith(1);
    expect(host(fixture).querySelector('.notes__more')).toBeNull();
  });

  it('shows empty and error states, and retries from the first page', () => {
    service.page.mockReturnValueOnce(of(page([])));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    service.page.mockReturnValueOnce(throwError(() => new Error('x')));
    cmp.load(0);
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    service.page.mockReturnValueOnce(of(page([note('9')])));
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    expect(cmp.items.map((n) => n.id)).toEqual(['9']);
  });
});
