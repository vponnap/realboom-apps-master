import { RouSharedLibModule } from 'rou-shared-lib';
import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { BroadcastDialog } from './broadcast-dialog';

describe('BroadcastDialog', () => {
  const api = { post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  let backdrop: Subject<void>;
  let keys: Subject<{ key: string }>;
  const ref = { disableClose: false, close: vi.fn(), backdropClick: () => backdrop.asObservable(), keydownEvents: () => keys.asObservable() };
  let fixture: ComponentFixture<BroadcastDialog>;
  let c: BroadcastDialog;

  beforeEach(async () => {
    backdrop = new Subject<void>();
    keys = new Subject<{ key: string }>();
    api.post.mockReset().mockReturnValue(of({}));
    notify.success.mockClear();
    notify.error.mockClear();
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    ref.close.mockClear();
    ref.disableClose = false;
    await TestBed.configureTestingModule({
      declarations: [BroadcastDialog],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: AppDialogService, useValue: appDialog },
        { provide: MatDialogRef, useValue: ref },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(BroadcastDialog);
    c = fixture.componentInstance;
    fixture.detectChanges();
  });

  const fill = () => c.form.patchValue({ title: 'Hello', message: 'World' });
  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('starts clean with IN_APP preselected and a locked dialog', () => {
    expect(ref.disableClose).toBe(true);
    expect(c.hasChanges).toBe(false);
    expect(c.selectedChannelKeys).toEqual(['IN_APP']);
    expect(c.isScheduled).toBe(false);
    expect(c.canSubmit).toBe(false);
    expect(c.titleRemaining).toBe(200);
    expect(c.messageRemaining).toBe(1000);
    expect(c.minScheduleDateTime).toMatch(/^\d{4}-\d\d-\d\dT\d\d:\d\d$/);
  });

  it('tracks channel toggles, remaining characters and submit eligibility', () => {
    fill();
    expect(c.canSubmit).toBe(true);
    expect(c.hasChanges).toBe(true);
    expect(c.titleRemaining).toBe(195);
    expect(c.messageRemaining).toBe(995);
    c.toggleChannel('IN_APP');
    expect(c.isChannelSelected('IN_APP')).toBe(false);
    expect(c.canSubmit).toBe(false);
    c.toggleChannel('PUSH');
    expect(c.selectedChannelKeys).toEqual(['PUSH']);
    c.form.patchValue({ scheduled_at: '2030-01-01T10:00' });
    expect(c.isScheduled).toBe(true);
    redraw();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('adminNotifications.broadcast.scheduleBroadcast');
  });

  it('labels channels from translations with a code fallback and reports touched errors', () => {
    expect(c.formatChannelLabel('IN_APP')).toBe('IN-APP');
    const t = TestBed.inject(TranslateService);
    t.setTranslation('en', { adminNotifications: { channels: { SMS: 'Text' } } });
    t.use('en');
    expect(c.formatChannelLabel('SMS')).toBe('Text');
    expect(c.hasError('title', 'required')).toBe(false);
    c.form.get('title')!.markAsTouched();
    expect(c.hasError('title', 'required')).toBe(true);
    expect(c.hasError('nope', 'required')).toBe(false);
  });

  it('refuses to submit an invalid form and marks it touched', () => {
    c.submit();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.form.get('title')!.touched).toBe(true);
  });

  it('refuses to submit without a channel', () => {
    fill();
    c.toggleChannel('IN_APP');
    c.submit();
    expect(api.post).not.toHaveBeenCalled();
    expect(c.errorMessage).toBe('adminNotifications.broadcast.channelRequiredError');
  });

  it('sends an immediate broadcast and closes with true', () => {
    fill();
    c.form.patchValue({ target_city: 'Pune', last_active_days: '30' });
    c.toggleChannel('SMS');
    c.submit();
    expect(api.post).toHaveBeenCalledWith('/admin/notifications/send', {
      title: 'Hello',
      message: 'World',
      targetAudience: 'ALL',
      city: 'Pune',
      lastActiveDays: 30,
      channels: ['SMS', 'IN_APP'],
      scheduledAt: null,
    });
    expect(notify.success).toHaveBeenCalledWith('adminNotifications.broadcast.sentOk');
    expect(ref.close).toHaveBeenCalledWith(true);
    expect(c.isSubmitting).toBe(false);
  });

  it('schedules a broadcast with an ISO timestamp and null optionals', () => {
    fill();
    c.form.patchValue({ scheduled_at: '2030-01-01T10:00' });
    c.submit();
    const body = api.post.mock.calls[0][1] as { scheduledAt: string; city: null; lastActiveDays: null };
    expect(body.scheduledAt).toBe(new Date('2030-01-01T10:00').toISOString());
    expect(body.city).toBeNull();
    expect(body.lastActiveDays).toBeNull();
    expect(notify.success).toHaveBeenCalledWith('adminNotifications.broadcast.scheduledOk');
  });

  it('shows the server error or a fallback and stays open', () => {
    fill();
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'quota' } })));
    c.submit();
    expect(c.errorMessage).toBe('quota');
    expect(ref.close).not.toHaveBeenCalled();
    api.post.mockReturnValue(throwError(() => ({})));
    c.submit();
    expect(c.errorMessage).toBe('adminNotifications.broadcast.createFailed');
    expect(c.isSubmitting).toBe(false);
    redraw();
    expect((fixture.nativeElement as HTMLElement).querySelector('.alert-danger')?.textContent).toContain('createFailed');
  });

  it('closes straight away when pristine and asks before discarding edits', () => {
    c.cancel();
    expect(ref.close).toHaveBeenCalledWith(null);
    expect(appDialog.confirm).not.toHaveBeenCalled();
    ref.close.mockClear();

    fill();
    appDialog.confirm.mockReturnValue(of(false));
    c.cancel();
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    expect(ref.close).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.cancel();
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('ignores a second discard prompt while one is open', () => {
    fill();
    const pending = new Subject<boolean>();
    appDialog.confirm.mockReturnValue(pending.asObservable());
    c.cancel();
    c.cancel();
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    pending.next(true);
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('routes backdrop clicks and Escape through cancel', () => {
    backdrop.next();
    expect(ref.close).toHaveBeenCalledWith(null);
    ref.close.mockClear();
    keys.next({ key: 'Enter' });
    expect(ref.close).not.toHaveBeenCalled();
    keys.next({ key: 'Escape' });
    expect(ref.close).toHaveBeenCalledWith(null);
  });

  it('blocks leaving the page only while there are unsaved changes', () => {
    const event = { preventDefault: vi.fn(), returnValue: 'x' } as unknown as BeforeUnloadEvent;
    c.beforeUnload(event);
    expect(event.preventDefault).not.toHaveBeenCalled();
    fill();
    c.beforeUnload(event);
    expect(event.preventDefault).toHaveBeenCalled();
    expect(event.returnValue).toBe('');
  });
});
