import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { TranslateService } from '@ngx-translate/core';
import { InAppNotificationService } from '../../shared/services/in-app-notification-service';
import { InAppNotification, InAppNotificationType } from '../../shared/models/models';

type FilterTab = 'all' | 'unread';

@Component({
  standalone: false,
  selector: 'app-in-app',
  templateUrl: './in-app.html',
  styleUrls: ['./in-app.scss'],
})
export class InApp implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);

  notifications: InAppNotification[] = [];
  filtered: InAppNotification[] = [];
  activeTab: FilterTab = 'all';
  isLoading = false;
  hasMore = false;
  page = 0;
  readonly pageSize = 20;
  unreadCount = 0;

  private subs: Subscription[] = [];

  constructor(
    private inAppService: InAppNotificationService,
    private router: Router,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.subs.push(
      this.inAppService.unreadCount$.subscribe(c => (this.unreadCount = c)),
    );
    this.load(true);
  }

  ngOnDestroy(): void {
    this.subs.forEach(s => s.unsubscribe());
  }

  load(reset = false): void {
    if (reset) {
      this.page = 0;
      this.notifications = [];
    }
    this.isLoading = true;
    this.inAppService.getNotifications(this.page, this.pageSize).subscribe({
      next: (res) => {
        this.notifications = [...this.notifications, ...res.content];
        this.hasMore = !res.last;
        this.applyFilter();
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.isLoading = false;
        this.cdr.detectChanges();
      },
    });
  }

  loadMore(): void {
    this.page++;
    this.load(false);
  }

  setTab(tab: FilterTab): void {
    this.activeTab = tab;
    this.applyFilter();
  }

  private applyFilter(): void {
    this.filtered = this.activeTab === 'unread'
      ? this.notifications.filter(n => !n.read)
      : [...this.notifications];
  }

  onItemClick(n: InAppNotification): void {
    if (!n.read) {
      this.inAppService.markAsRead(n.id);
      n = { ...n, read: true };
      this.notifications = this.notifications.map(x => x.id === n.id ? n : x);
      this.applyFilter();
      this.cdr.detectChanges();
    }
    const route = this.resolveRoute(n);
    if (route) this.router.navigate(route);
  }

  markAllRead(): void {
    this.inAppService.markAllAsRead();
    this.notifications = this.notifications.map(n => ({ ...n, read: true }));
    this.applyFilter();
    this.cdr.detectChanges();
  }

  private resolveRoute(n: InAppNotification): string[] | null {
    if (!n.referenceId) return null;
    const type = n.referenceType?.toUpperCase();
    if (type === 'DRIVER') return ['/drivers', n.referenceId];
    if (type === 'VENDOR') return ['/vendors', n.referenceId];
    if (type === 'TICKET') return ['/support', n.referenceId];
    return null;
  }

  notificationIcon(type: InAppNotificationType): string {
    if (type.startsWith('DRIVER')) return 'bi-person-fill';
    if (type.startsWith('VENDOR')) return 'bi-shop';
    if (type.startsWith('SUPPORT')) return 'bi-headset';
    if (type.startsWith('PAYOUT')) return 'bi-cash-stack';
    if (type === 'REFUND_REQUESTED') return 'bi-arrow-return-left';
    return 'bi-bell-fill';
  }

  notificationIconColor(type: InAppNotificationType): string {
    if (type.includes('APPROVED') || type.includes('COMPLETED')) return 'icon-green';
    if (type.includes('REJECTED') || type.includes('SUSPENDED')) return 'icon-red';
    if (type.includes('ALERT') || type.includes('REQUESTED')) return 'icon-amber';
    return 'icon-blue';
  }

  /** Translated type label; falls back to the prettified code for types without a translation key. */
  typeLabel(type: InAppNotificationType): string {
    const key = `adminNotifications.inApp.types.${type}`;
    const label = this.translate.instant(key);
    return label !== key
      ? label
      : type.replace(/_/g, ' ').toLowerCase().replace(/\b\w/g, c => c.toUpperCase());
  }

  /** Translated reference entity (Driver / Vendor / Ticket); falls back to the raw value. */
  referenceTypeLabel(type?: string): string {
    if (!type) return '';
    const key = `adminNotifications.inApp.referenceTypes.${type.toUpperCase()}`;
    const label = this.translate.instant(key);
    return label !== key ? label : type;
  }

  formatDate(iso: string): string {
    return this.rouTimezone.formatLocale(iso, 'datetime', {
      dateStyle: 'medium',
      timeStyle: 'short',
    } as Intl.DateTimeFormatOptions, 'en-IN');
  }
}
