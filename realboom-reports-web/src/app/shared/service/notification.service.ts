import { Injectable } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

/**
 * Chat transport of the "Ask AI about this row" panel. The original opened a websocket here, but its
 * `connectWebSocket()` call was commented out, so the chat never received an answer; that stays true (there is no
 * push-notification backend yet). This is only the small adapter the chat component and the list screen talk to:
 * toasts and notifications are rou-shared-lib's RouNotificationService, which Rider_Web renders.
 */
@Injectable({
  providedIn: 'root',
})
export class NotificationService {
  /** Prefill text of the chat (set by the list screen when a row is asked about). */
  public notifications: unknown = [];
  private chatResponseSubject = new BehaviorSubject<{ text: string } | null>(null);
  /** Answers of the assistant; never emits while the transport is not connected. */
  chatResponse$ = this.chatResponseSubject.asObservable();

  /** Would publish the message to the backend; inert, like the original, because nothing is connected. */
  sendMessageToBackend(message: unknown): void {
    void message;
  }

  generateId(): string {
    return 'msg-' + Date.now() + '-' + Math.random().toString(36).substring(2);
  }
}
