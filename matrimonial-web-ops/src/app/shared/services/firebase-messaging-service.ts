import { Injectable } from '@angular/core';
import { FirebaseApp, initializeApp } from 'firebase/app';
import { getToken, getMessaging, Messaging, onMessage } from 'firebase/messaging';
import { firstValueFrom } from 'rxjs';

import { environment } from '../../../environments/environment';
import { ApiService } from './api-service';
import { ToastService } from './toast-service';

/**
 * Web push for the ops portal, layered on top of (not a replacement for)
 * OpsNotificationSocket's STOMP-based live delivery — STOMP only reaches a
 * browser tab that's open and connected; this reaches the OS notification
 * tray even when the tab is backgrounded or closed, via the same
 * /api/notifications/device-tokens registry the Flutter app registers
 * against (platform: 'WEB' instead of 'ANDROID'/'IOS'). Requires
 * public/firebase-messaging-sw.js for background delivery.
 */
@Injectable({ providedIn: 'root' })
export class FirebaseMessagingService {
  private app?: FirebaseApp;
  private messaging?: Messaging;
  private currentToken?: string;

  constructor(
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {}

  private ensureInitialized(): Messaging | null {
    if (!('Notification' in window) || !('serviceWorker' in navigator)) return null;
    if (!this.messaging) {
      this.app = initializeApp(environment.firebase);
      this.messaging = getMessaging(this.app);
      onMessage(this.messaging, (payload) => {
        const title = payload.notification?.title ?? 'Notification';
        const body = payload.notification?.body ?? '';
        this.toast.info(body ? `${title} — ${body}` : title);
      });
    }
    return this.messaging;
  }

  /**
   * Call once per session after login. A denied/unsupported/failed
   * permission is a silent no-op — push is a nice-to-have on top of the
   * existing STOMP + REST notification bell, never something to block on.
   */
  async registerToken(): Promise<void> {
    const messaging = this.ensureInitialized();
    if (!messaging) return;
    try {
      const permission = await Notification.requestPermission();
      if (permission !== 'granted') return;

      const token = await getToken(messaging, { vapidKey: environment.firebase.vapidKey });
      if (!token) return;

      this.currentToken = token;
      await firstValueFrom(this.api.post('/notifications/device-tokens', { platform: 'WEB', token }));
    } catch {
      // Non-fatal — see class doc.
    }
  }

  async unregisterToken(): Promise<void> {
    if (!this.currentToken) return;
    try {
      await firstValueFrom(
        this.api.delete(`/notifications/device-tokens?token=${encodeURIComponent(this.currentToken)}`),
      );
    } catch {
      // Best-effort, same as registerToken.
    } finally {
      this.currentToken = undefined;
    }
  }
}
