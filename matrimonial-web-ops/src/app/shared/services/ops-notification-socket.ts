import { Injectable } from '@angular/core';
import { Client, IMessage } from '@stomp/stompjs';

import { environment } from '../../../environments/environment';
import { OpsNotification } from '../models/models';
import { AuthService } from './auth-service';

/**
 * Live push for the ops notification bell: a private message on /user/queue/ops-notifications,
 * sent to each connected ops staff member of the organization the item belongs to (never a broadcast,
 * which would reach every organization's accounts). REST
 * (loadNotifications/loadUnreadCount in Header) remains the source of truth and the
 * catch-up path for anything missed while disconnected; this only adds live delivery
 * on top, mirroring the gateway app's NotificationService/@stomp/stompjs pattern.
 */
@Injectable({ providedIn: 'root' })
export class OpsNotificationSocket {
  private client?: Client;
  private readonly chime = new Audio('assets/audios/alarm-warning-beeps-ra-music-1-00-02.mp3');
  private chimePrimed = false;

  constructor(private readonly auth: AuthService) {
    this.primeOnUserGesture();
  }

  /** Browsers block unprompted audio; load+pause on the first click/keydown to satisfy autoplay policy. */
  private primeOnUserGesture(): void {
    const prime = () => {
      if (this.chimePrimed) return;
      this.chime.load();
      this.chime
        .play()
        .then(() => {
          this.chime.pause();
          this.chime.currentTime = 0;
        })
        .catch(() => {});
      this.chimePrimed = true;
      document.removeEventListener('click', prime);
      document.removeEventListener('keydown', prime);
    };
    document.addEventListener('click', prime);
    document.addEventListener('keydown', prime);
  }

  connect(onNotification: (notification: OpsNotification) => void): void {
    const token = this.auth.getToken();
    if (!token || this.client?.active) return;

    const wsUrl = environment.apiUrl.replace(/\/api\/?$/, '').replace(/^http/, 'ws') + '/ws-raw';

    this.client = new Client({
      brokerURL: wsUrl,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 10000,
      onConnect: () => {
        this.client!.subscribe('/user/queue/ops-notifications', (msg: IMessage) => {
          try {
            onNotification(JSON.parse(msg.body) as OpsNotification);
            this.playChime();
          } catch {
            // Malformed push — ignore, REST catch-up will still surface it.
          }
        });
      },
      onStompError: () => {},
      onWebSocketError: () => {},
    });
    this.client.activate();
  }

  disconnect(): void {
    this.client?.deactivate();
  }

  private playChime(): void {
    this.chime.currentTime = 0;
    this.chime.play().catch(() => {});
  }
}
