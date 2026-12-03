import { Injectable, OnDestroy, inject } from '@angular/core';
import { BehaviorSubject, Observable, Subscription, of, timer } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { NMS_PATHS, NOTIFICATIONS_PAGE_SIZE, UNREAD_POLL_MS } from './notifications.constants';
import { AppNotification, UnreadCount } from './notifications.models';

/**
 * The member's in-app notifications (Rider_NMS): the inbox pages, marking read, and the unread count behind the bell.
 * The count is refreshed once a minute while the member is signed in; a failure keeps the last known number (the bell
 * is a hint and must never raise an error or block the page).
 */
@Injectable({ providedIn: 'root' })
export class NotificationsService implements OnDestroy {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly countSubject = new BehaviorSubject<number>(0);
  private polling?: Subscription;

  readonly unread$: Observable<number> = this.countSubject.asObservable();

  /** Starts refreshing the count now and then every minute; a second call is a no-op. */
  start(): void {
    if (this.polling) return;
    this.polling = timer(0, UNREAD_POLL_MS)
      .pipe(
        switchMap(() => (this.auth.isAuthenticated() ? this.fetchCount() : of(null))),
      )
      .subscribe((count) => {
        if (count !== null) this.countSubject.next(count);
      });
  }

  stop(): void {
    this.polling?.unsubscribe();
    this.polling = undefined;
    this.countSubject.next(0);
  }

  ngOnDestroy(): void {
    this.stop();
  }

  page(page: number): Observable<Paged<AppNotification>> {
    return this.api.get<Paged<AppNotification>>(NMS_PATHS.list, { page, size: NOTIFICATIONS_PAGE_SIZE }, 'nms');
  }

  markRead(id: string): Observable<void> {
    return this.api.patch<void>(NMS_PATHS.markRead(id), {}, 'nms').pipe(map(() => this.countSubject.next(Math.max(0, this.countSubject.value - 1))));
  }

  markAllRead(): Observable<void> {
    return this.api.patch<void>(NMS_PATHS.markAllRead, {}, 'nms').pipe(map(() => this.countSubject.next(0)));
  }

  private fetchCount(): Observable<number | null> {
    return this.api.get<UnreadCount>(NMS_PATHS.unread, undefined, 'nms').pipe(
      map((result) => result.unreadCount),
      catchError(() => of(null)),
    );
  }
}
