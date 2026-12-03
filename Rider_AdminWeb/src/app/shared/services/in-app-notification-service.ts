import { Injectable, OnDestroy } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BehaviorSubject, Observable, Subscription } from 'rxjs';
import { map } from 'rxjs/operators';
import { Client, StompSubscription } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { AuthService } from './auth-service';
import { InAppNotification, InAppNotificationPage } from '../models/models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class InAppNotificationService implements OnDestroy {

  private stompClient: Client | null = null;
  private stompSub: StompSubscription | null = null;
  private authSub: Subscription;

  readonly notifications$ = new BehaviorSubject<InAppNotification[]>([]);
  readonly unreadCount$ = new BehaviorSubject<number>(0);

  // Rider_NMS's InAppNotificationController, through the gateway's /api/v1/nms/** route.
  private readonly base = `${environment.nmsBaseUrl}/in-app/notifications`;

  constructor(
    private http: HttpClient,
    private auth: AuthService,
  ) {
    this.authSub = this.auth.user$.subscribe(user => {
      if (user) {
        this.init();
      } else {
        this.disconnect();
      }
    });
  }

  private init(): void {
    const token = localStorage.getItem('access_token');
    if (!token) return;
    this.loadUnreadCount();
    this.loadRecent();
    this.connect(token);
  }

  private connect(token: string): void {
    if (this.stompClient?.active) return;

    this.stompClient = new Client({
      // SockJS can't send an Authorization header on its /info + transport requests, so the
      // gateway accepts the token as ?access_token= on this path only; re-read on each
      // (re)connect so a refreshed token is picked up.
      // The socket bypasses the HTTP interceptor, so an expired token made every reconnect 401 at
      // the gateway. This app has no refresh flow of its own; the host shell (Rider_Web) refreshes
      // the shared access_token, so wait until it is valid again instead of retrying a dead one.
      beforeConnect: async () => {
        const client = this.stompClient;
        while (client === this.stompClient && this.expiresWithin(localStorage.getItem('access_token'), 30)) {
          await new Promise((resolve) => setTimeout(resolve, 5000));
        }
        const fresh = localStorage.getItem('access_token') ?? token;
        client!.connectHeaders = { Authorization: `Bearer ${fresh}` };
      },
      webSocketFactory: () => {
        const current = localStorage.getItem('access_token') ?? token;
        // No iframe-based fallbacks: NMS disables them (allowed-origin patterns are set) and the
        // gateway's X-Frame-Options: DENY blocks them anyway, so trying them only adds 404s.
        return new SockJS(`${environment.wsUrl}?access_token=${encodeURIComponent(current)}`, undefined, {
          transports: ['websocket', 'xhr-streaming', 'xhr-polling'],
        }) as unknown as WebSocket;
      },
      reconnectDelay: 5000,
      onConnect: () => {
        this.stompSub = this.stompClient!.subscribe(
          '/user/queue/notifications',
          (msg) => {
            const n = JSON.parse(msg.body) as InAppNotification;
            this.notifications$.next([n, ...this.notifications$.value]);
            this.unreadCount$.next(this.unreadCount$.value + 1);
          },
        );
      },
    });

    this.stompClient.activate();
  }

  /** True when the JWT is missing, unreadable, or its exp claim is within {@code seconds} from now. */
  private expiresWithin(token: string | null, seconds: number): boolean {
    if (!token) return true;
    try {
      const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
      return typeof payload.exp !== 'number' || payload.exp * 1000 - Date.now() < seconds * 1000;
    } catch {
      return true;
    }
  }

  private disconnect(): void {
    this.stompSub?.unsubscribe();
    this.stompClient?.deactivate();
    this.stompClient = null;
    this.stompSub = null;
    this.notifications$.next([]);
    this.unreadCount$.next(0);
  }

  // NMS wraps every body as CommonResponseObject { success, message, responseObject }.
  private unwrap<T>(res: any): T {
    return res && typeof res === 'object' && 'responseObject' in res ? res.responseObject as T : res as T;
  }

  // NMS's InAppNotification has no adminUserId/type (it is shared by every caller, not
  // admin-scoped), so normalize it into the shape the header bell and notifications page use.
  private toAppNotification(raw: any): InAppNotification {
    return {
      id: raw.id,
      adminUserId: raw.userId,
      title: raw.title,
      message: raw.message,
      type: raw.type ?? 'SYSTEM_ALERT',
      read: raw.read,
      createdAt: raw.createdAt,
    };
  }

  private loadRecent(): void {
    this.getNotifications(0, 10)
      .subscribe({ next: (p) => this.notifications$.next(p.content), error: () => {} });
  }

  loadUnreadCount(): void {
    this.http.get<any>(`${this.base}/unread-count`)
      .pipe(map((r) => this.unwrap<{ unreadCount: number }>(r)))
      .subscribe({ next: (r) => this.unreadCount$.next(r?.unreadCount ?? 0), error: () => {} });
  }

  getNotifications(page: number, size: number): Observable<InAppNotificationPage> {
    return this.http.get<any>(this.base, { params: { page, size } }).pipe(
      map((r) => this.unwrap<InAppNotificationPage>(r)),
      map((p) => ({ ...p, content: (p?.content ?? []).map((n) => this.toAppNotification(n)) })),
    );
  }

  markAsRead(id: string): void {
    this.http.patch<void>(`${this.base}/${id}/read`, {}).subscribe({
      next: () => {
        const updated = this.notifications$.value.map(n => n.id === id ? { ...n, read: true } : n);
        this.notifications$.next(updated);
        this.unreadCount$.next(Math.max(0, this.unreadCount$.value - 1));
      },
      error: () => {},
    });
  }

  markAllAsRead(): void {
    this.http.patch<void>(`${this.base}/read-all`, {}).subscribe({
      next: () => {
        this.notifications$.next(this.notifications$.value.map(n => ({ ...n, read: true })));
        this.unreadCount$.next(0);
      },
      error: () => {},
    });
  }

  ngOnDestroy(): void {
    this.authSub.unsubscribe();
    this.disconnect();
  }
}
