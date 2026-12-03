import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { AppNotification } from './notifications.models';
import { NotificationsService } from './notifications.service';

/** The member's notifications, newest first: tap one to mark it read, or mark them all read. */
@Component({
  selector: 'app-notifications',
  templateUrl: './notifications.html',
  styleUrl: './notifications.scss',
  standalone: false,
})
export class Notifications implements OnInit {
  private readonly service = inject(NotificationsService);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);

  items: AppNotification[] = [];
  page = 0;
  hasMore = false;
  loading = true;
  failed = false;

  ngOnInit(): void {
    this.load(0);
  }

  get anyUnread(): boolean {
    return this.items.some((n) => !n.read);
  }

  load(page: number): void {
    this.loading = true;
    this.failed = false;
    this.service
      .page(page)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.items = page === 0 ? result.content : [...this.items, ...result.content];
          this.page = page;
          this.hasMore = !result.last;
        },
        error: () => (this.failed = true),
      });
  }

  open(notification: AppNotification): void {
    if (notification.read) return;
    this.service.markRead(notification.id).subscribe({
      next: () => {
        this.items = this.items.map((n) => (n.id === notification.id ? { ...n, read: true } : n));
        this.cdr.markForCheck();
      },
      error: () => undefined,
    });
  }

  markAllRead(): void {
    this.service.markAllRead().subscribe({
      next: () => {
        this.items = this.items.map((n) => ({ ...n, read: true }));
        this.cdr.markForCheck();
      },
      error: () => this.toast.error(this.translate.instant('customerApp.notifications.errors.action')),
    });
  }

  trackItem(_: number, item: AppNotification): string {
    return item.id;
  }
}
