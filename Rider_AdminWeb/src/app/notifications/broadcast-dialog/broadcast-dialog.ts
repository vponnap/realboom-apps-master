import { ChangeDetectorRef, Component, HostListener, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { filter } from 'rxjs/operators';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { BroadcastRecord } from '../notifications';
import {
  AUDIENCE_OPTIONS,
  BROADCAST_CHANNEL_CODES,
  BROADCAST_MESSAGE_MAX_LENGTH,
  BROADCAST_TITLE_MAX_LENGTH,
} from '../notifications.constants';

interface ChannelState {
  PUSH: boolean;
  SMS: boolean;
  IN_APP: boolean;
}

@Component({
  standalone: false,
  selector: 'app-broadcast-dialog',
  templateUrl: './broadcast-dialog.html',
  styleUrls: ['./broadcast-dialog.scss'],
})
export class BroadcastDialog implements OnInit {
  form!: FormGroup;
  isSubmitting = false;
  errorMessage = '';
  /** Form state as first opened -- drives the "Unsaved changes" pill / discard prompt. */
  private formSnapshot = '';
  private confirmingClose = false;

  channels: ChannelState = {
    PUSH: false,
    SMS: false,
    IN_APP: true,
  };

  readonly channelKeys: (keyof ChannelState)[] = [...BROADCAST_CHANNEL_CODES];

  readonly audienceOptions = AUDIENCE_OPTIONS;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notification: NotificationService,
    private appDialog: AppDialogService,
    public dialogRef: MatDialogRef<BroadcastDialog>,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      title: ['', [Validators.required, Validators.maxLength(BROADCAST_TITLE_MAX_LENGTH)]],
      message: ['', [Validators.required, Validators.maxLength(BROADCAST_MESSAGE_MAX_LENGTH)]],
      target_audience: ['ALL', [Validators.required]],
      target_city: [''],
      last_active_days: [''],
      scheduled_at: [''],
    });
    this.formSnapshot = JSON.stringify({ form: this.form.getRawValue(), channels: this.channels });
    this.interceptDialogClose();
  }

  get hasChanges(): boolean {
    return !!this.form && JSON.stringify({ form: this.form.getRawValue(), channels: this.channels }) !== this.formSnapshot;
  }

  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent): void {
    if (!this.hasChanges) return;
    event.preventDefault();
    event.returnValue = '';
  }

  /** Routes Esc / backdrop clicks through cancel() so they get the same discard prompt as Cancel/X. */
  private interceptDialogClose(): void {
    this.dialogRef.disableClose = true;
    this.dialogRef.backdropClick().subscribe(() => this.cancel());
    this.dialogRef.keydownEvents()
      .pipe(filter((e) => e.key === 'Escape'))
      .subscribe(() => this.cancel());
  }

  get selectedChannelKeys(): string[] {
    return this.channelKeys.filter((k) => this.channels[k]);
  }

  get isScheduled(): boolean {
    return !!this.form.get('scheduled_at')?.value;
  }

  get canSubmit(): boolean {
    return this.form.valid && this.selectedChannelKeys.length > 0 && !this.isSubmitting;
  }

  get titleRemaining(): number {
    return BROADCAST_TITLE_MAX_LENGTH - String(this.form.get('title')?.value || '').length;
  }

  get messageRemaining(): number {
    return BROADCAST_MESSAGE_MAX_LENGTH - String(this.form.get('message')?.value || '').length;
  }

  get minScheduleDateTime(): string {
    const date = new Date(Date.now() + 5 * 60 * 1000);
    const tzOffset = date.getTimezoneOffset() * 60000;
    return new Date(date.getTime() - tzOffset).toISOString().slice(0, 16);
  }

  toggleChannel(key: keyof ChannelState): void {
    this.channels[key] = !this.channels[key];
  }

  isChannelSelected(key: keyof ChannelState): boolean {
    return this.channels[key];
  }

  formatChannelLabel(key: string): string {
    const i18nKey = `adminNotifications.channels.${key}`;
    const label = this.translate.instant(i18nKey);
    return label !== i18nKey ? label : key.replace('_', '-');
  }

  hasError(field: string, error: string): boolean {
    const ctrl = this.form.get(field);
    return !!(ctrl && ctrl.touched && ctrl.hasError(error));
  }

  cancel(): void {
    if (!this.hasChanges) {
      this.dialogRef.close(null);
      return;
    }
    if (this.confirmingClose) return;
    this.confirmingClose = true;
    this.appDialog.confirm({
      title: this.translate.instant('adminNotifications.broadcast.discardTitle'),
      message: this.translate.instant('adminNotifications.broadcast.discardMessage'),
      icon: 'bi-exclamation-triangle',
      variant: 'warning',
      confirmText: this.translate.instant('adminNotifications.broadcast.discard'),
      cancelText: this.translate.instant('adminNotifications.broadcast.stay'),
    }).subscribe((confirmed) => {
      this.confirmingClose = false;
      if (confirmed) this.dialogRef.close(null);
    });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const selectedChannels = this.selectedChannelKeys;
    if (selectedChannels.length === 0) {
      this.errorMessage = this.translate.instant('adminNotifications.broadcast.channelRequiredError');
      return;
    }

    this.errorMessage = '';
    this.isSubmitting = true;

    const formValue = this.form.value;
    const payload: Record<string, any> = {
      title: formValue.title,
      message: formValue.message,
      targetAudience: formValue.target_audience,
      city: formValue.target_city || null,
      lastActiveDays: formValue.last_active_days ? parseInt(formValue.last_active_days, 10) : null,
      channels: selectedChannels,
      scheduledAt: formValue.scheduled_at ? new Date(formValue.scheduled_at).toISOString() : null,
    };

    this.api.post<BroadcastRecord>('/admin/notifications/send', payload).subscribe({
      next: () => {
        this.notification.success(
          this.translate.instant(
            payload['scheduledAt'] ? 'adminNotifications.broadcast.scheduledOk' : 'adminNotifications.broadcast.sentOk',
          ),
        );
        this.isSubmitting = false;
        this.cdr.detectChanges();
        this.dialogRef.close(true);
      },
      error: (err) => {
        this.errorMessage = err?.error?.detail || this.translate.instant('adminNotifications.broadcast.createFailed');
        this.isSubmitting = false;
        this.cdr.detectChanges();
      },
    });
  }
}
