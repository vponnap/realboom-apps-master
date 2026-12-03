import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { BroadcastDialog } from './broadcast-dialog/broadcast-dialog';
import {
  BROADCAST_STATUS_BADGE_CLASSES,
  BROADCAST_TABLE_COLUMNS,
  NotificationColumnDef,
  TABLE_PREVIEW_MAX_LENGTH,
  TEMPLATE_CHANNEL_CODES,
  TEMPLATE_TABLE_COLUMNS,
} from './notifications.constants';

export interface NotificationTemplate {
  id?: string;
  name: string;
  channel: string;
  subject?: string;
  body: string;
  variables?: string[];
}

export interface BroadcastRecord {
  id: string;
  title: string;
  message: string;
  target_audience: string;
  targetAudience?: string;
  target_city?: string;
  city?: string;
  channels: string[];
  status: 'SENT' | 'SCHEDULED' | 'CANCELLED' | 'FAILED';
  scheduled_at?: string;
  scheduledAt?: string;
  created_at: string;
  createdAt?: string;
}

interface NotificationsPage {
  content: BroadcastRecord[];
  totalElements: number;
}

@Component({
  standalone: false,
  selector: 'app-notifications',
  templateUrl: './notifications.html',
  styleUrls: ['./notifications.scss'],
})
export class Notifications implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  broadcasts: BroadcastRecord[] = [];
  filteredBroadcasts: BroadcastRecord[] = [];
  isLoading = false;
  hasError = false;
  searchQuery = '';
  statusFilter = 'all';
  cancellingId: string | null = null;
  selectedBroadcast: BroadcastRecord | null = null;
  lastUpdated: Date | null = null;
  templates: NotificationTemplate[] = [];
  readonly templateChannels = TEMPLATE_CHANNEL_CODES;
  templateDraft = { name: '', channel: 'PUSH', subject: '', body: '', variables: '' };
  broadcastColumns: RouCommonTableColumn<BroadcastRecord>[] = [];
  templateColumns: RouCommonTableColumn<NotificationTemplate>[] = [];

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notification: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.buildColumns();
    this.loadBroadcasts();
  }

  /** Column definitions for both lists; headings are translated once here. */
  private buildColumns(): void {
    const none = '—';
    this.broadcastColumns = this.columnsFor<BroadcastRecord>(BROADCAST_TABLE_COLUMNS, {
      title: (b) => [b.title, this.preview(b.message)].filter(Boolean).join(' · '),
      channels: (b) => (b.channels?.length ? b.channels.map((c) => this.formatChannel(c)).join(', ') : none),
      target_audience: (b) => [this.displayAudience(b), this.displayCity(b)].filter(Boolean).join(' · '),
      status: (b) => {
        const scheduledAt = b.status === 'SCHEDULED' ? this.displayScheduledAt(b) : undefined;
        return scheduledAt ? `${this.statusLabel(b.status)} · ${this.formatDate(scheduledAt)}` : this.statusLabel(b.status);
      },
      created_at: (b) => this.formatDate(this.displayCreatedAt(b)),
    });
    this.templateColumns = this.columnsFor<NotificationTemplate>(TEMPLATE_TABLE_COLUMNS, {
      channel: (t) => this.formatChannel(t.channel),
      subject: (t) => t.subject || none,
      body: (t) => this.preview(t.body),
    });
  }

  private columnsFor<T extends object>(
    defs: readonly NotificationColumnDef[],
    renders: Record<string, (row: T) => string>,
  ): RouCommonTableColumn<T>[] {
    return defs.map((def) => ({
      key: def.key,
      label: this.translate.instant(def.labelKey),
      render: renders[def.key],
    }));
  }

  private preview(text: string | undefined): string {
    const value = text || '';
    return value.length > TABLE_PREVIEW_MAX_LENGTH ? `${value.slice(0, TABLE_PREVIEW_MAX_LENGTH)}…` : value;
  }

  loadBroadcasts(): void {
    this.isLoading = true;
    this.hasError = false;
    this.api.get<BroadcastRecord[] | NotificationsPage>('/admin/notifications', { page: 0, size: 50 })
      .pipe(finalize(() => this.finishLoading('isLoading')))
      .subscribe({
      next: (data) => {
        this.broadcasts = Array.isArray(data) ? data : data.content || [];
        this.lastUpdated = new Date();
        this.applyFilter();
      },
      error: () => {
        this.broadcasts = [];
        this.filteredBroadcasts = [];
        this.hasError = true;
        this.notification.error(this.translate.instant('adminNotifications.messages.loadFailed'));
      },
    });
  }

  applyFilter(): void {
    const q = this.searchQuery.toLowerCase().trim();
    this.filteredBroadcasts = this.broadcasts.filter((b) => {
      const matchesStatus = this.statusFilter === 'all' || b.status === this.statusFilter;
      const matchesSearch = !q || b.title.toLowerCase().includes(q) || b.message.toLowerCase().includes(q);
      return matchesStatus && matchesSearch;
    });
    this.cdr.detectChanges();
  }

  onSearchChange(): void {
    this.applyFilter();
  }

  setStatusFilter(filter: string): void {
    this.statusFilter = filter;
    this.applyFilter();
  }

  countByStatus(status: string): number {
    return this.broadcasts.filter(b => b.status === status).length;
  }

  openBroadcastDialog(): void {
    const ref = this.dialog.open(BroadcastDialog, {
      width: '560px',
      maxHeight: '90vh',
      disableClose: false,
      data: null,
    });
    ref.afterClosed().subscribe((created) => {
      if (created) {
        this.loadBroadcasts();
      }
    });
  }

  cancelScheduled(broadcast: BroadcastRecord): void {
    this.appDialog.confirm({
      title: this.translate.instant('adminNotifications.cancelDialog.title'),
      message: this.translate.instant('adminNotifications.cancelDialog.message', { title: broadcast.title }),
      icon: 'bi-calendar-x',
      variant: 'warning',
      confirmText: this.translate.instant('adminNotifications.cancelDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.cancellingId = broadcast.id;
      this.api.patch<BroadcastRecord>(`/admin/notifications/${broadcast.id}/cancel`, {}).subscribe({
        next: () => {
          this.notification.success(this.translate.instant('adminNotifications.messages.cancelled'));
          this.cancellingId = null;
          this.cdr.detectChanges();
          this.loadBroadcasts();
        },
        error: (err) => {
          this.notification.error(err?.error?.detail || this.translate.instant('adminNotifications.messages.cancelFailed'));
          this.cancellingId = null;
          this.cdr.detectChanges();
        },
      });
    });
  }

  viewBroadcast(broadcast: BroadcastRecord): void {
    this.api.get<BroadcastRecord>(`/admin/notifications/${broadcast.id}`).subscribe({
      next: (res) => {
        this.selectedBroadcast = res;
        this.cdr.detectChanges();
      },
      error: () => {
        this.selectedBroadcast = { ...broadcast };
        this.cdr.detectChanges();
      },
    });
  }

  closeDetail(): void {
    this.selectedBroadcast = null;
    this.cdr.detectChanges();
  }

  loadTemplates(): void {
    this.api.get<NotificationTemplate[]>('/admin/notifications/templates').subscribe({
      next: (res) => {
        this.templates = res || [];
        this.cdr.detectChanges();
      },
      error: () => this.templates = [],
    });
  }

  createTemplate(): void {
    if (!this.templateDraft.name || !this.templateDraft.body) return;
    this.api.post('/admin/notifications/templates', {
      name: this.templateDraft.name,
      channel: this.templateDraft.channel,
      subject: this.templateDraft.subject,
      body: this.templateDraft.body,
      variables: this.templateDraft.variables.split(',').map(v => v.trim()).filter(Boolean),
    }).subscribe({
      next: () => {
        this.notification.success(this.translate.instant('adminNotifications.messages.templateCreated'));
        this.templateDraft = { name: '', channel: 'PUSH', subject: '', body: '', variables: '' };
        this.loadTemplates();
      },
      error: (err) => this.notification.error(err?.error?.detail || this.translate.instant('adminNotifications.messages.templateCreateFailed')),
    });
  }

  getStatusBadgeClass(status: string): string {
    return BROADCAST_STATUS_BADGE_CLASSES[status] || 'badge-secondary';
  }

  getChannelIcon(channels: string[]): string {
    if (!channels || channels.length === 0) return 'bi-info-circle';
    if (channels.includes('PUSH')) return 'bi-phone';
    if (channels.includes('SMS')) return 'bi-chat-dots';
    if (channels.includes('EMAIL')) return 'bi-envelope';
    if (channels.includes('WHATSAPP')) return 'bi-whatsapp';
    return 'bi-bell';
  }

  getChannelIconColor(channels: string[]): string {
    if (!channels || channels.length === 0) return 'text-secondary';
    if (channels.includes('PUSH')) return 'text-primary-custom';
    if (channels.includes('SMS')) return 'text-success';
    return 'text-warning';
  }

  getChannelIconBg(channels: string[]): string {
    if (!channels || channels.length === 0) return 'notif-ch--gray';
    if (channels.includes('PUSH')) return 'notif-ch--blue';
    if (channels.includes('SMS')) return 'notif-ch--green';
    if (channels.includes('EMAIL')) return 'notif-ch--purple';
    if (channels.includes('WHATSAPP')) return 'notif-ch--teal';
    return 'notif-ch--gray';
  }

  formatDate(dateString?: string): string {
    if (!dateString) return this.translate.instant('adminNotifications.notAvailable');
    return this.rouTimezone.formatLocale(dateString, 'datetime', {
      dateStyle: 'medium',
      timeStyle: 'short',
    } as Intl.DateTimeFormatOptions, 'en-IN');
  }

  /** Translated channel label; falls back to the raw code for unknown channels. */
  formatChannel(channel: string): string {
    return this.labelFor('adminNotifications.channels', channel, channel.replace('_', '-'));
  }

  /** Translated broadcast status label; falls back to the raw status code. */
  statusLabel(status: string): string {
    return this.labelFor('adminNotifications.status', status, status);
  }

  displayAudience(b: BroadcastRecord): string {
    const code = b.targetAudience || b.target_audience || 'ALL';
    return this.labelFor('adminNotifications.audiences', code, code);
  }

  private labelFor(prefix: string, code: string, fallback: string): string {
    const key = `${prefix}.${code}`;
    const label = this.translate.instant(key);
    return label !== key ? label : fallback;
  }

  displayCity(b: BroadcastRecord): string | undefined {
    return b.city || b.target_city;
  }

  displayScheduledAt(b: BroadcastRecord): string | undefined {
    return b.scheduledAt || b.scheduled_at;
  }

  displayCreatedAt(b: BroadcastRecord): string | undefined {
    return b.createdAt || b.created_at;
  }

  private finishLoading(flag: 'isLoading'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }
}
