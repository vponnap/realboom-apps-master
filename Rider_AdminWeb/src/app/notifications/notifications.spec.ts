import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { BroadcastDialog } from './broadcast-dialog/broadcast-dialog';
import { BroadcastRecord, Notifications } from './notifications';

const ALL = ['ADMIN_NOTIFICATION_SEND', 'ADMIN_NOTIFICATION_CANCEL', 'ADMIN_NOTIFICATION_TEMPLATE_CREATE_ADMIN'];

const rec = (id: string, over: Partial<BroadcastRecord> = {}): BroadcastRecord =>
  partial<BroadcastRecord>({
    id,
    title: `Title ${id}`,
    message: `Message ${id}`,
    target_audience: 'DRIVERS',
    channels: ['PUSH', 'IN_APP'],
    status: 'SENT',
    created_at: '2026-01-02T10:00:00Z',
    ...over,
  });

describe('Notifications screen', () => {
  const api = { get: vi.fn(), post: vi.fn(), patch: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const closed = new Subject<unknown>();
  const matDialog = { open: vi.fn() };
  let access: PrivilegeStub;
  let fixture: ComponentFixture<Notifications>;
  let c: Notifications;

  beforeEach(async () => {
    access = new PrivilegeStub(ALL);
    api.get.mockReset().mockReturnValue(of({ content: [rec('1'), rec('2', { status: 'SCHEDULED', scheduled_at: '2026-02-01T10:00:00Z', city: 'Pune' }), rec('3', { status: 'FAILED' })] }));
    api.post.mockReset().mockReturnValue(of({}));
    api.patch.mockReset().mockReturnValue(of({}));
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    notify.success.mockClear();
    notify.error.mockClear();
    matDialog.open.mockReset().mockReturnValue({ afterClosed: () => closed.asObservable() });
    await TestBed.configureTestingModule({
      declarations: [Notifications],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialog, useValue: matDialog },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Notifications);
    c = fixture.componentInstance;
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads broadcasts from a page envelope or a bare array and counts by status', () => {
    fixture.detectChanges();
    expect(api.get).toHaveBeenCalledWith('/admin/notifications', { page: 0, size: 50 });
    expect(c.broadcasts).toHaveLength(3);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.countByStatus('SCHEDULED')).toBe(1);
    api.get.mockReturnValue(of([rec('9')]));
    c.loadBroadcasts();
    expect(c.broadcasts.map((b) => b.id)).toEqual(['9']);
    api.get.mockReturnValue(of({}));
    c.loadBroadcasts();
    expect(c.broadcasts).toEqual([]);
  });

  it('flags a load failure and toasts', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(c.hasError).toBe(true);
    expect(c.filteredBroadcasts).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('adminNotifications.messages.loadFailed');
    expect(c.isLoading).toBe(false);
  });

  it('filters by status tab and search text', () => {
    fixture.detectChanges();
    c.setStatusFilter('FAILED');
    expect(c.filteredBroadcasts.map((b) => b.id)).toEqual(['3']);
    c.setStatusFilter('all');
    c.searchQuery = ' MESSAGE 2 ';
    c.onSearchChange();
    expect(c.filteredBroadcasts.map((b) => b.id)).toEqual(['2']);
    c.searchQuery = 'title 1';
    c.onSearchChange();
    expect(c.filteredBroadcasts.map((b) => b.id)).toEqual(['1']);
  });

  it('builds table cells for broadcasts and templates', () => {
    fixture.detectChanges();
    const cell = <T>(cols: { key: string; render?: (r: T) => string }[], key: string, row: T) => cols.find((x) => x.key === key)!.render!(row);
    const long = rec('L', { message: 'm'.repeat(100) });
    expect(cell(c.broadcastColumns, 'title', long)).toBe(`Title L · ${'m'.repeat(80)}…`);
    expect(cell(c.broadcastColumns, 'channels', rec('1'))).toBe('PUSH, IN-APP');
    expect(cell(c.broadcastColumns, 'channels', rec('1', { channels: [] }))).toBe('—');
    expect(cell(c.broadcastColumns, 'target_audience', rec('2', { city: 'Pune' }))).toBe('DRIVERS · Pune');
    expect(cell(c.broadcastColumns, 'status', rec('1'))).toBe('SENT');
    expect(cell(c.broadcastColumns, 'status', rec('2', { status: 'SCHEDULED', scheduledAt: '2026-02-01T10:00:00Z' }))).toMatch(/^SCHEDULED · .*2026/);
    expect(cell(c.broadcastColumns, 'status', rec('2', { status: 'SCHEDULED' }))).toBe('SCHEDULED');
    expect(cell(c.broadcastColumns, 'created_at', rec('1'))).toMatch(/2026/);
    const tpl = { name: 'n', channel: 'EMAIL', body: 'b' };
    expect(cell(c.templateColumns, 'channel', tpl)).toBe('EMAIL');
    expect(cell(c.templateColumns, 'subject', tpl)).toBe('—');
    expect(cell(c.templateColumns, 'subject', { ...tpl, subject: 's' })).toBe('s');
    expect(cell(c.templateColumns, 'body', tpl)).toBe('b');
    expect(cell(c.templateColumns, 'body', { ...tpl, body: undefined as unknown as string })).toBe('');
  });

  it('uses translations when present and falls back to raw codes otherwise', () => {
    fixture.detectChanges();
    const t = TestBed.inject(TranslateService);
    t.setTranslation('en', { adminNotifications: { channels: { PUSH: 'Push!' }, status: { SENT: 'Sent!' }, audiences: { ALL: 'Everyone' } } });
    t.use('en');
    expect(c.formatChannel('PUSH')).toBe('Push!');
    expect(c.statusLabel('SENT')).toBe('Sent!');
    expect(c.displayAudience(rec('1', { target_audience: undefined as unknown as string }))).toBe('Everyone');
    expect(c.displayAudience(rec('1', { targetAudience: 'USERS' }))).toBe('USERS');
    expect(c.formatDate(undefined)).toBe('adminNotifications.notAvailable');
    expect(c.displayCity(rec('1', { target_city: 'Goa' }))).toBe('Goa');
    expect(c.displayScheduledAt(rec('1', { scheduled_at: 'a' }))).toBe('a');
    expect(c.displayCreatedAt(rec('1', { createdAt: 'z' }))).toBe('z');
  });

  it('maps statuses and channels to badge, icon and colour classes', () => {
    expect(c.getStatusBadgeClass('SENT')).toBe('badge-sent');
    expect(c.getStatusBadgeClass('???')).toBe('badge-secondary');
    expect(c.getChannelIcon([])).toBe('bi-info-circle');
    expect(c.getChannelIcon(['SMS', 'PUSH'])).toBe('bi-phone');
    expect(c.getChannelIcon(['SMS'])).toBe('bi-chat-dots');
    expect(c.getChannelIcon(['EMAIL'])).toBe('bi-envelope');
    expect(c.getChannelIcon(['WHATSAPP'])).toBe('bi-whatsapp');
    expect(c.getChannelIcon(['IN_APP'])).toBe('bi-bell');
    expect(c.getChannelIconColor([])).toBe('text-secondary');
    expect(c.getChannelIconColor(['PUSH'])).toBe('text-primary-custom');
    expect(c.getChannelIconColor(['SMS'])).toBe('text-success');
    expect(c.getChannelIconColor(['EMAIL'])).toBe('text-warning');
    expect(c.getChannelIconBg([])).toBe('notif-ch--gray');
    expect(c.getChannelIconBg(['PUSH'])).toBe('notif-ch--blue');
    expect(c.getChannelIconBg(['SMS'])).toBe('notif-ch--green');
    expect(c.getChannelIconBg(['EMAIL'])).toBe('notif-ch--purple');
    expect(c.getChannelIconBg(['WHATSAPP'])).toBe('notif-ch--teal');
    expect(c.getChannelIconBg(['IN_APP'])).toBe('notif-ch--gray');
  });

  it('opens the broadcast dialog and reloads only when something was created', () => {
    fixture.detectChanges();
    c.openBroadcastDialog();
    expect(matDialog.open).toHaveBeenCalledWith(BroadcastDialog, expect.objectContaining({ width: '560px' }));
    api.get.mockClear();
    closed.next(null);
    expect(api.get).not.toHaveBeenCalled();
    closed.next(true);
    expect(api.get).toHaveBeenCalledTimes(1);
  });

  it('cancels a scheduled broadcast after confirmation', () => {
    fixture.detectChanges();
    const b = rec('2', { status: 'SCHEDULED' });
    appDialog.confirm.mockReturnValue(of(false));
    c.cancelScheduled(b);
    expect(api.patch).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.cancelScheduled(b);
    expect(api.patch).toHaveBeenCalledWith('/admin/notifications/2/cancel', {});
    expect(notify.success).toHaveBeenCalledWith('adminNotifications.messages.cancelled');
    expect(c.cancellingId).toBeNull();
    api.patch.mockReturnValue(throwError(() => ({ error: { detail: 'denied' } })));
    c.cancelScheduled(b);
    expect(notify.error).toHaveBeenCalledWith('denied');
    api.patch.mockReturnValue(throwError(() => ({})));
    c.cancelScheduled(b);
    expect(notify.error).toHaveBeenLastCalledWith('adminNotifications.messages.cancelFailed');
    expect(c.cancellingId).toBeNull();
  });

  it('shows broadcast details from the server, falling back to the row', () => {
    fixture.detectChanges();
    const detail = rec('1', { title: 'Fresh' });
    api.get.mockReturnValue(of(detail));
    c.viewBroadcast(rec('1'));
    expect(c.selectedBroadcast?.title).toBe('Fresh');
    c.closeDetail();
    expect(c.selectedBroadcast).toBeNull();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const row = rec('1', { title: 'Row' });
    c.viewBroadcast(row);
    expect(c.selectedBroadcast).toEqual(row);
    expect(c.selectedBroadcast).not.toBe(row);
  });

  it('loads and creates templates', () => {
    fixture.detectChanges();
    api.get.mockReturnValue(of([{ name: 'T', channel: 'SMS', body: 'b' }]));
    c.loadTemplates();
    expect(c.templates).toHaveLength(1);
    api.get.mockReturnValue(of(null));
    c.loadTemplates();
    expect(c.templates).toEqual([]);
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.templates = [{ name: 'old', channel: 'SMS', body: 'b' }];
    c.loadTemplates();
    expect(c.templates).toEqual([]);

    c.createTemplate();
    expect(api.post).not.toHaveBeenCalled();
    c.templateDraft = { name: 'N', channel: 'SMS', subject: 'S', body: 'B', variables: ' a, ,b ' };
    api.get.mockReturnValue(of([]));
    c.createTemplate();
    expect(api.post).toHaveBeenCalledWith('/admin/notifications/templates', { name: 'N', channel: 'SMS', subject: 'S', body: 'B', variables: ['a', 'b'] });
    expect(c.templateDraft.name).toBe('');
    expect(notify.success).toHaveBeenCalledWith('adminNotifications.messages.templateCreated');
    c.templateDraft = { name: 'N', channel: 'SMS', subject: '', body: 'B', variables: '' };
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'dup' } })));
    c.createTemplate();
    expect(notify.error).toHaveBeenCalledWith('dup');
    api.post.mockReturnValue(throwError(() => ({})));
    c.createTemplate();
    expect(notify.error).toHaveBeenLastCalledWith('adminNotifications.messages.templateCreateFailed');
  });

  it('shows send, cancel and template actions only with their privileges', () => {
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const send = () => el.querySelector('button.fn-primary-btn .bi-send-fill');
    const cancelRow = () => el.querySelector('button.row-action-btn .bi-x-circle');
    const add = () => el.querySelector('.fn-action-card__body .bi-plus-lg');
    expect(send()).not.toBeNull();
    expect(cancelRow()).not.toBeNull();
    expect(add()).not.toBeNull();
    access.grant([]);
    redraw();
    expect(send()).toBeNull();
    expect(cancelRow()).toBeNull();
    expect(add()).toBeNull();
    access.grant(['ADMIN_NOTIFICATION_CANCEL']);
    redraw();
    expect(send()).toBeNull();
    expect(cancelRow()).not.toBeNull();
  });

  it('renders the detail drawer with a cancel action for scheduled broadcasts', () => {
    fixture.detectChanges();
    c.selectedBroadcast = rec('2', { status: 'SCHEDULED', scheduledAt: '2026-02-01T10:00:00Z', city: 'Pune' });
    redraw();
    const el: HTMLElement = fixture.nativeElement;
    const drawer = el.querySelector('.bc-drawer') as HTMLElement;
    expect(drawer.textContent).toContain('Title 2');
    expect(drawer.textContent).toContain('Pune');
    expect(drawer.querySelector('.bc-drawer__foot .fn-primary-btn')).not.toBeNull();
    c.selectedBroadcast = rec('4', { channels: [] });
    redraw();
    expect(el.querySelector('.bc-drawer__foot .fn-primary-btn')).toBeNull();
    (el.querySelector('.bc-close-btn') as HTMLButtonElement).click();
    expect(c.selectedBroadcast).toBeNull();
  });
});
