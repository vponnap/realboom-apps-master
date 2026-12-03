import { Injectable, NgZone, OnDestroy, inject } from '@angular/core';
import { ActivatedRouteSnapshot, NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { filter, takeUntil } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  SCREEN_KEY_FALLBACK_PREFIX,
  SCREEN_KEY_MAX_LENGTH,
  SCREEN_KEY_ROUTE_DATA,
} from '../constants/screen-keys';
import {
  SCREEN_VIEW_APP_CHANNEL,
  SCREEN_VIEW_DEDUPE_WINDOW_MS,
  SCREEN_VIEW_ENDPOINT_PATH,
  SCREEN_VIEW_FLUSH_INTERVAL_MS,
  SCREEN_VIEW_MAX_BATCH,
  SCREEN_VIEW_MAX_QUEUE,
  SCREEN_VIEW_TOKEN_STORAGE_KEY,
} from '../constants/screen-view.constants';

/** One queued screen view (shape of Rider_AuditService ScreenViewInput; identity comes from the token). */
export interface ScreenViewEvent {
  eventId: string;
  screenKey: string;
  occurredAt: string;
  appChannel: string;
  feature: string;
  details?: Record<string, string>;
}

const SEGMENT_ID_LIKE = /^(\d+|[0-9a-f]{8}-[0-9a-f-]{27}|[0-9a-f]{16,})$/i;

/**
 * Turns a router URL into a valid fallback screen key: query/fragment dropped, lower-case, each
 * segment reduced to `[a-z0-9_-]`, id-looking segments (numbers, UUIDs, long hex) replaced by `id`,
 * prefixed with `admin.`, capped at 100 characters. Returns null when nothing usable is left.
 */
export function sanitiseScreenKey(url: string): string | null {
  const path = (url ?? '').split(/[?#]/)[0];
  const segments = path
    .split('/')
    .map((s) => s.trim())
    .filter(Boolean)
    .map((s) => (SEGMENT_ID_LIKE.test(s) ? 'id' : s.toLowerCase().replace(/[^a-z0-9_-]+/g, '-').replace(/^-+|-+$/g, '')))
    .filter(Boolean);
  if (segments.length === 0) return null;
  let key = [SCREEN_KEY_FALLBACK_PREFIX, ...segments].join('.');
  if (key.length > SCREEN_KEY_MAX_LENGTH) key = key.slice(0, SCREEN_KEY_MAX_LENGTH).replace(/\.$/, '');
  return /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/.test(key) ? key : null;
}

/**
 * Reports every signed-in screen the admin opens to Rider_AuditService (`POST .../screen-views`),
 * fire-and-forget: events are queued in memory, de-duplicated, batched (<= 50) and sent in the
 * background by `fetch` with `keepalive` (so the last batch survives tab close; `sendBeacon` cannot
 * carry the Authorization header). Failures, rate limits and offline state are swallowed -- nothing
 * here throws or delays navigation. Started once by the Layout (works standalone and federated).
 */
@Injectable({ providedIn: 'root' })
export class ScreenViewReporter implements OnDestroy {
  private readonly router = inject(Router);
  private readonly zone = inject(NgZone);
  private readonly destroy$ = new Subject<void>();

  private queue: ScreenViewEvent[] = [];
  private started = false;
  private timer: ReturnType<typeof setInterval> | null = null;
  private lastKey: string | null = null;
  private lastAt = 0;

  private readonly onHide = (): void => {
    if (typeof document === 'undefined' || document.visibilityState !== 'visible') this.flush();
  };

  /** Starts listening to navigation; safe to call repeatedly. */
  start(): void {
    if (this.started) return;
    this.started = true;
    try {
      this.router.events
        .pipe(
          filter((e): e is NavigationEnd => e instanceof NavigationEnd),
          takeUntil(this.destroy$),
        )
        .subscribe((e) => this.onNavigation(e.urlAfterRedirects));

      this.zone.runOutsideAngular(() => {
        this.timer = setInterval(() => this.flush(), SCREEN_VIEW_FLUSH_INTERVAL_MS);
      });
      if (typeof document !== 'undefined') document.addEventListener('visibilitychange', this.onHide);
      if (typeof window !== 'undefined') window.addEventListener('pagehide', this.onHide);
    } catch {
      /* reporting must never break the app */
    }
  }

  /** Resolves the key of the active route (deepest `data.screenKey`) or the sanitised URL. */
  resolveScreenKey(url: string): string | null {
    let key: string | null = null;
    let route: ActivatedRouteSnapshot | null = this.router.routerState?.snapshot?.root ?? null;
    while (route) {
      const k = route.data?.[SCREEN_KEY_ROUTE_DATA];
      if (typeof k === 'string' && k) key = k;
      route = route.firstChild;
    }
    return key ?? sanitiseScreenKey(url);
  }

  /** Queues a screen view unless signed out or an immediate repeat. Never throws. */
  record(screenKey: string, now: number = Date.now()): void {
    try {
      if (!screenKey || !this.hasToken()) return;
      if (screenKey === this.lastKey && now - this.lastAt < SCREEN_VIEW_DEDUPE_WINDOW_MS) return;
      const previous = this.lastKey;
      this.lastKey = screenKey;
      this.lastAt = now;
      const event: ScreenViewEvent = {
        eventId: this.newId(),
        screenKey,
        occurredAt: new Date(now).toISOString(),
        appChannel: SCREEN_VIEW_APP_CHANNEL,
        feature: screenKey.split('.').slice(0, 2).join('.'),
        ...(previous ? { details: { previousScreenKey: previous } } : {}),
      };
      this.queue.push(event);
      if (this.queue.length > SCREEN_VIEW_MAX_QUEUE) this.queue.splice(0, this.queue.length - SCREEN_VIEW_MAX_QUEUE);
      if (this.queue.length >= SCREEN_VIEW_MAX_BATCH) this.flush();
    } catch {
      /* swallow */
    }
  }

  /** Sends the queued events in batches of <= 50; dropped when offline or signed out. Never throws. */
  flush(): void {
    try {
      if (this.queue.length === 0) return;
      const token = this.token();
      if (!token || (typeof navigator !== 'undefined' && navigator.onLine === false)) {
        this.queue = []; // not worth keeping: offline or signed out
        return;
      }
      const fetchFn = (globalThis as { fetch?: typeof fetch }).fetch;
      if (!fetchFn) {
        this.queue = [];
        return;
      }
      const url = `${environment.gatewayUrl}${SCREEN_VIEW_ENDPOINT_PATH}`;
      while (this.queue.length > 0) {
        const batch = this.queue.splice(0, SCREEN_VIEW_MAX_BATCH);
        try {
          void Promise.resolve(
            fetchFn(url, {
              method: 'POST',
              keepalive: true,
              headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
              body: JSON.stringify({ events: batch }),
            }),
          ).catch(() => undefined);
        } catch {
          /* swallow synchronous fetch errors */
        }
      }
    } catch {
      this.queue = [];
    }
  }

  /** Number of events waiting to be sent (diagnostics and tests). */
  get pending(): number {
    return this.queue.length;
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
    if (typeof document !== 'undefined') document.removeEventListener('visibilitychange', this.onHide);
    if (typeof window !== 'undefined') window.removeEventListener('pagehide', this.onHide);
    this.flush();
    this.started = false;
  }

  private onNavigation(url: string): void {
    try {
      const key = this.resolveScreenKey(url);
      if (key) this.record(key);
    } catch {
      /* swallow */
    }
  }

  private token(): string | null {
    try {
      return localStorage.getItem(SCREEN_VIEW_TOKEN_STORAGE_KEY);
    } catch {
      return null;
    }
  }

  private hasToken(): boolean {
    return !!this.token();
  }

  private newId(): string {
    const c = (globalThis as { crypto?: Crypto }).crypto;
    if (c?.randomUUID) return c.randomUUID();
    return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
  }
}
