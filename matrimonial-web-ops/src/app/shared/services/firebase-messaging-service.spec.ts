import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const firebase = vi.hoisted(() => ({
  initializeApp: vi.fn(() => ({ app: true })),
  getMessaging: vi.fn(() => ({ messaging: true })),
  getToken: vi.fn(),
  onMessage: vi.fn(),
}));

vi.mock('firebase/app', () => ({ initializeApp: firebase.initializeApp }));
vi.mock('firebase/messaging', () => ({
  getMessaging: firebase.getMessaging,
  getToken: firebase.getToken,
  onMessage: firebase.onMessage,
}));

import { environment } from '../../../environments/environment';
import { FirebaseMessagingService } from './firebase-messaging-service';

describe('FirebaseMessagingService', () => {
  const post = vi.fn();
  const del = vi.fn();
  const info = vi.fn();
  let service: FirebaseMessagingService;
  let permission: string;

  beforeEach(() => {
    vi.clearAllMocks();
    post.mockReturnValue(of({}));
    del.mockReturnValue(of({}));
    firebase.getToken.mockResolvedValue('device-token');
    permission = 'granted';
    (globalThis as { Notification?: unknown }).Notification = { requestPermission: () => Promise.resolve(permission) };
    Object.defineProperty(navigator, 'serviceWorker', { value: {}, configurable: true });
    service = new FirebaseMessagingService({ post, delete: del } as never, { info } as never);
  });

  it('registers the device token with the notification registry as a WEB device', async () => {
    await service.registerToken();
    expect(firebase.initializeApp).toHaveBeenCalledWith(environment.firebase);
    expect(firebase.getToken).toHaveBeenCalledWith({ messaging: true }, { vapidKey: environment.firebase.vapidKey });
    expect(post).toHaveBeenCalledWith('/notifications/device-tokens', { platform: 'WEB', token: 'device-token' });
  });

  it('initialises firebase only once and shows foreground pushes as toasts', async () => {
    await service.registerToken();
    await service.registerToken();
    expect(firebase.initializeApp).toHaveBeenCalledTimes(1);
    const onForeground = firebase.onMessage.mock.calls[0][1] as (p: unknown) => void;
    onForeground({ notification: { title: 'Hi', body: 'There' } });
    onForeground({ notification: { title: 'Only title' } });
    onForeground({});
    expect(info.mock.calls.map((c) => c[0])).toEqual(['Hi — There', 'Only title', 'Notification']);
  });

  it('does nothing when the browser has no notification support', async () => {
    delete (globalThis as { Notification?: unknown }).Notification;
    await service.registerToken();
    expect(firebase.initializeApp).not.toHaveBeenCalled();
    expect(post).not.toHaveBeenCalled();
  });

  it('does nothing when permission is denied', async () => {
    permission = 'denied';
    await service.registerToken();
    expect(firebase.getToken).not.toHaveBeenCalled();
    expect(post).not.toHaveBeenCalled();
  });

  it('does not register when no token is issued', async () => {
    firebase.getToken.mockResolvedValue('');
    await service.registerToken();
    expect(post).not.toHaveBeenCalled();
  });

  it('swallows registration failures', async () => {
    firebase.getToken.mockRejectedValue(new Error('blocked'));
    await expect(service.registerToken()).resolves.toBeUndefined();
    expect(post).not.toHaveBeenCalled();
  });

  it('unregisters the stored token once, url-encoded', async () => {
    firebase.getToken.mockResolvedValue('a b/c');
    await service.registerToken();
    await service.unregisterToken();
    expect(del).toHaveBeenCalledWith('/notifications/device-tokens?token=a%20b%2Fc');
    await service.unregisterToken();
    expect(del).toHaveBeenCalledTimes(1);
  });

  it('unregister without a token is a no-op, and a failing delete is swallowed', async () => {
    await service.unregisterToken();
    expect(del).not.toHaveBeenCalled();
    await service.registerToken();
    del.mockReturnValue(throwError(() => new Error('x')));
    await expect(service.unregisterToken()).resolves.toBeUndefined();
    await service.unregisterToken();
    expect(del).toHaveBeenCalledTimes(1);
  });
});
