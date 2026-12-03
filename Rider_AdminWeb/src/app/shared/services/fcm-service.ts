import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';

/**
 * Firebase Cloud Messaging service.
 *
 * Lifecycle:
 *  - Call setup() after the user logs in (subscribes to push & registers the FCM token with the backend).
 *  - Call cleanup() before/after the user logs out (unregisters the token so the backend stops sending pushes).
 *
 * Prerequisites:
 *  - Fill in the Firebase config placeholders in src/environments/environment.ts (and environment.development.ts).
 *  - Fill in the same placeholders in public/firebase-messaging-sw.js.
 *  - Run: npm install firebase
 */
@Injectable({ providedIn: 'root' })
export class FcmService {
  private swRegistration: ServiceWorkerRegistration | null = null;
  private readonly tokenKey = 'bestride_fcm_token';

  constructor(private http: HttpClient) {}

  /**
   * Request notification permission, register the service worker, obtain an FCM token,
   * register it with the backend (once per token), and listen for foreground messages.
   * Safe to call multiple times — skips work if the token is unchanged.
   */
  async setup(): Promise<void> {
    // if (!('Notification' in window) || !('serviceWorker' in navigator)) return;

    // try {
    //   const { initializeApp, getApps } = await import('firebase/app');
    //   const { getMessaging, getToken, onMessage } = await import('firebase/messaging');

    //   if (getApps().length === 0) {
    //     initializeApp(environment.firebase);
    //   }

    //   const permission = await Notification.requestPermission();
    //   if (permission !== 'granted') return;

    //   this.swRegistration = await navigator.serviceWorker.register('/firebase-messaging-sw.js');
    //   await navigator.serviceWorker.ready;

    //   const messaging = getMessaging();
    //   const token = await getToken(messaging, {
    //     vapidKey: environment.firebase.vapidKey,
    //     serviceWorkerRegistration: this.swRegistration,
    //   });

    //   if (!token) return;

    //   const existingToken = localStorage.getItem(this.tokenKey);
    //   if (existingToken !== token) {
    //     await this.registerWithBackend(token);
    //     localStorage.setItem(this.tokenKey, token);
    //   }

    //   // Show foreground messages as native notifications via the SW registration
    //   onMessage(messaging, (payload) => {
    //     const title = payload.notification?.title ?? 'BEST RIDE Admin';
    //     const body = payload.notification?.body ?? '';
    //     if (this.swRegistration && Notification.permission === 'granted') {
    //       this.swRegistration.showNotification(title, {
    //         body,
    //         icon: '/favicon.ico',
    //       });
    //     }
    //   });
    // } catch (err) {
    //   console.warn('FCM setup skipped:', err);
    // }
  }

  /**
   * Delete the FCM token from Firebase and unregister it from the backend.
   * Called on logout so the backend stops delivering push notifications to this device.
   */
  async cleanup(): Promise<void> {
    // try {
    //   const token = localStorage.getItem(this.tokenKey);
    //   if (!token) return;

    //   // Unregister from backend first (still has the token)
    //   await this.http
    //     .delete(`${environment.nmsBaseUrl}/devices/fcm-token`, { body: { token } })
    //     .toPromise();

    //   // Then delete from Firebase
    //   const { getMessaging, deleteToken } = await import('firebase/messaging');
    //   const messaging = getMessaging();
    //   await deleteToken(messaging);

    //   localStorage.removeItem(this.tokenKey);
    // } catch (_) {
    //   // Best-effort; ignore errors during logout cleanup
    // }
  }

  private async registerWithBackend(token: string): Promise<void> {
    await this.http
      .post(`${environment.nmsBaseUrl}/devices/fcm-token`, { token })
      .toPromise();
  }
}
