import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const stomp = vi.hoisted(() => {
  const instances: Array<{
    config: Record<string, any>;
    active: boolean;
    activate: ReturnType<typeof vi.fn>;
    deactivate: ReturnType<typeof vi.fn>;
    subscribe: ReturnType<typeof vi.fn>;
  }> = [];
  class Client {
    active = false;
    activate = vi.fn(() => {
      this.active = true;
    });
    deactivate = vi.fn();
    subscribe = vi.fn();
    constructor(public config: Record<string, any>) {
      instances.push(this as never);
    }
  }
  return { Client, instances };
});

vi.mock('@stomp/stompjs', () => ({ Client: stomp.Client }));

import { environment } from '../../../environments/environment';
import { OpsNotificationSocket } from './ops-notification-socket';

describe('OpsNotificationSocket', () => {
  let play: ReturnType<typeof vi.fn>;
  let token: string | null;
  let socket: OpsNotificationSocket;

  beforeEach(() => {
    stomp.instances.length = 0;
    token = 'jwt';
    play = vi.fn().mockResolvedValue(undefined);
    vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(play as never);
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {});
    vi.spyOn(HTMLMediaElement.prototype, 'load').mockImplementation(() => {});
    socket = new OpsNotificationSocket({ getToken: () => token } as never);
  });

  afterEach(() => vi.restoreAllMocks());

  it('does not connect without a session token', () => {
    token = null;
    socket.connect(vi.fn());
    expect(stomp.instances).toHaveLength(0);
  });

  it('connects to the websocket derived from the api url with the bearer token', () => {
    socket.connect(vi.fn());
    const client = stomp.instances[0];
    expect(client.config['brokerURL']).toBe(
      environment.apiUrl.replace(/\/api\/?$/, '').replace(/^http/, 'ws') + '/ws-raw',
    );
    expect(client.config['connectHeaders']).toEqual({ Authorization: 'Bearer jwt' });
    expect(client.activate).toHaveBeenCalled();
  });

  it('does not open a second connection while one is active', () => {
    socket.connect(vi.fn());
    socket.connect(vi.fn());
    expect(stomp.instances).toHaveLength(1);
  });

  it('delivers pushes on the private queue and chimes', () => {
    const received = vi.fn();
    socket.connect(received);
    const client = stomp.instances[0];
    client.config['onConnect']();
    expect(client.subscribe.mock.calls[0][0]).toBe('/user/queue/ops-notifications');
    const handler = client.subscribe.mock.calls[0][1] as (m: { body: string }) => void;
    play.mockClear();
    handler({ body: JSON.stringify({ id: 'n1' }) });
    expect(received).toHaveBeenCalledWith({ id: 'n1' });
    expect(play).toHaveBeenCalled();
  });

  it('ignores a malformed push without chiming', () => {
    const received = vi.fn();
    socket.connect(received);
    const client = stomp.instances[0];
    client.config['onConnect']();
    const handler = client.subscribe.mock.calls[0][1] as (m: { body: string }) => void;
    play.mockClear();
    handler({ body: '{not json' });
    expect(received).not.toHaveBeenCalled();
    expect(play).not.toHaveBeenCalled();
  });

  it('tolerates stomp and websocket errors', () => {
    socket.connect(vi.fn());
    const config = stomp.instances[0].config;
    expect(() => {
      config['onStompError']();
      config['onWebSocketError']();
    }).not.toThrow();
  });

  it('primes the chime once on the first user gesture', async () => {
    play.mockClear();
    document.dispatchEvent(new Event('click'));
    const afterFirstGesture = play.mock.calls.length;
    expect(afterFirstGesture).toBeGreaterThanOrEqual(1);
    await Promise.resolve();
    document.dispatchEvent(new Event('keydown'));
    document.dispatchEvent(new Event('click'));
    expect(play).toHaveBeenCalledTimes(afterFirstGesture);
  });

  it('disconnects the client', () => {
    socket.connect(vi.fn());
    socket.disconnect();
    expect(stomp.instances[0].deactivate).toHaveBeenCalled();
    expect(() => new OpsNotificationSocket({ getToken: () => null } as never).disconnect()).not.toThrow();
  });
});
