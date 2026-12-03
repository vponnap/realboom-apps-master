import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { partial } from '../../../testing/component-test.helpers';
import { InAppNotification, InAppNotificationPage, InAppNotificationType } from '../../shared/models/models';
import { InAppNotificationService } from '../../shared/services/in-app-notification-service';
import { InApp } from './in-app';

const note = (id: string, over: Partial<InAppNotification> = {}): InAppNotification =>
  partial<InAppNotification>({
    id,
    title: `N${id}`,
    message: `M${id}`,
    type: 'DRIVER_APPROVED' as InAppNotificationType,
    read: false,
    createdAt: '2026-03-04T10:00:00Z',
    ...over,
  });

const pageOfNotes = (content: InAppNotification[], last = true): InAppNotificationPage =>
  partial<InAppNotificationPage>({ content, last });

describe('InApp notifications', () => {
  const unread$ = new BehaviorSubject(2);
  const svc = { getNotifications: vi.fn(), markAsRead: vi.fn(), markAllAsRead: vi.fn(), unreadCount$: unread$.asObservable() };
  const router = { navigate: vi.fn(() => Promise.resolve(true)) };
  let fixture: ComponentFixture<InApp>;
  let c: InApp;

  beforeEach(async () => {
    svc.getNotifications.mockReset().mockReturnValue(of(pageOfNotes([note('1'), note('2', { read: true })], false)));
    svc.markAsRead.mockReset();
    svc.markAllAsRead.mockReset();
    router.navigate.mockClear();
    await TestBed.configureTestingModule({
      declarations: [InApp],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: InAppNotificationService, useValue: svc },
        { provide: Router, useValue: router },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(InApp);
    c = fixture.componentInstance;
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads the first page, tracks the unread count and offers more', () => {
    fixture.detectChanges();
    expect(svc.getNotifications).toHaveBeenCalledWith(0, 20);
    expect(c.notifications).toHaveLength(2);
    expect(c.unreadCount).toBe(2);
    expect(c.hasMore).toBe(true);
    expect(c.isLoading).toBe(false);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelectorAll('.inapp-card')).toHaveLength(2);
    expect(el.textContent).toContain('N1');
    svc.getNotifications.mockReturnValue(of(pageOfNotes([note('3')], true)));
    c.loadMore();
    expect(c.page).toBe(1);
    expect(svc.getNotifications).toHaveBeenLastCalledWith(1, 20);
    expect(c.notifications.map((n) => n.id)).toEqual(['1', '2', '3']);
    expect(c.hasMore).toBe(false);
    c.load(true);
    expect(c.page).toBe(0);
    expect(c.notifications.map((n) => n.id)).toEqual(['3']);
  });

  it('stops loading when the request fails', () => {
    svc.getNotifications.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(c.isLoading).toBe(false);
    expect(c.notifications).toEqual([]);
    redraw();
    expect((fixture.nativeElement as HTMLElement).querySelector('.empty-state')).not.toBeNull();
  });

  it('switches between all and unread tabs', () => {
    fixture.detectChanges();
    c.setTab('unread');
    expect(c.filtered.map((n) => n.id)).toEqual(['1']);
    c.setTab('all');
    expect(c.filtered).toHaveLength(2);
  });

  it('marks an unread item read and navigates to its entity', () => {
    fixture.detectChanges();
    c.onItemClick(note('1', { referenceId: 'd1', referenceType: 'driver' }));
    expect(svc.markAsRead).toHaveBeenCalledWith('1');
    expect(c.notifications.find((n) => n.id === '1')?.read).toBe(true);
    expect(router.navigate).toHaveBeenCalledWith(['/drivers', 'd1']);
    c.onItemClick(note('2', { read: true, referenceId: 'v1', referenceType: 'VENDOR' }));
    expect(svc.markAsRead).toHaveBeenCalledTimes(1);
    expect(router.navigate).toHaveBeenLastCalledWith(['/vendors', 'v1']);
    c.onItemClick(note('2', { read: true, referenceId: 't1', referenceType: 'TICKET' }));
    expect(router.navigate).toHaveBeenLastCalledWith(['/support', 't1']);
    router.navigate.mockClear();
    c.onItemClick(note('2', { read: true, referenceId: 'x', referenceType: 'OTHER' }));
    c.onItemClick(note('2', { read: true, referenceId: 'x' }));
    c.onItemClick(note('2', { read: true }));
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('marks everything read', () => {
    fixture.detectChanges();
    c.markAllRead();
    expect(svc.markAllAsRead).toHaveBeenCalled();
    expect(c.notifications.every((n) => n.read)).toBe(true);
  });

  it('picks an icon and colour per notification type', () => {
    expect(c.notificationIcon('DRIVER_APPROVED' as InAppNotificationType)).toBe('bi-person-fill');
    expect(c.notificationIcon('VENDOR_X' as InAppNotificationType)).toBe('bi-shop');
    expect(c.notificationIcon('SUPPORT_X' as InAppNotificationType)).toBe('bi-headset');
    expect(c.notificationIcon('PAYOUT_X' as InAppNotificationType)).toBe('bi-cash-stack');
    expect(c.notificationIcon('REFUND_REQUESTED' as InAppNotificationType)).toBe('bi-arrow-return-left');
    expect(c.notificationIcon('OTHER' as InAppNotificationType)).toBe('bi-bell-fill');
    expect(c.notificationIconColor('X_APPROVED' as InAppNotificationType)).toBe('icon-green');
    expect(c.notificationIconColor('X_COMPLETED' as InAppNotificationType)).toBe('icon-green');
    expect(c.notificationIconColor('X_REJECTED' as InAppNotificationType)).toBe('icon-red');
    expect(c.notificationIconColor('X_SUSPENDED' as InAppNotificationType)).toBe('icon-red');
    expect(c.notificationIconColor('X_ALERT' as InAppNotificationType)).toBe('icon-amber');
    expect(c.notificationIconColor('X_REQUESTED' as InAppNotificationType)).toBe('icon-amber');
    expect(c.notificationIconColor('OTHER' as InAppNotificationType)).toBe('icon-blue');
  });

  it('labels types and reference types with translation or fallback', () => {
    expect(c.typeLabel('DRIVER_APPROVED' as InAppNotificationType)).toBe('Driver Approved');
    expect(c.referenceTypeLabel(undefined)).toBe('');
    expect(c.referenceTypeLabel('driver')).toBe('driver');
    const t = TestBed.inject(TranslateService);
    t.setTranslation('en', { adminNotifications: { inApp: { types: { DRIVER_APPROVED: 'Approved!' }, referenceTypes: { DRIVER: 'Driver' } } } });
    t.use('en');
    expect(c.typeLabel('DRIVER_APPROVED' as InAppNotificationType)).toBe('Approved!');
    expect(c.referenceTypeLabel('driver')).toBe('Driver');
    expect(c.formatDate('2026-03-04T10:00:00Z')).toMatch(/2026/);
  });

  it('stops following the unread count after destroy', () => {
    fixture.detectChanges();
    fixture.destroy();
    unread$.next(9);
    expect(c.unreadCount).toBe(2);
    unread$.next(2);
  });
});
