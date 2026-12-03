import { Route } from '@angular/router';
import { ADMIN_SCREEN_KEYS, SCREEN_KEY_MAX_LENGTH, SCREEN_KEY_ROUTE_DATA, withScreenKeys } from './screen-keys';

describe('screen keys', () => {
  it('are lower-case dotted, within the backend length, and unique', () => {
    const values = Object.values(ADMIN_SCREEN_KEYS);
    for (const key of values) {
      expect(key).toMatch(/^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/);
      expect(key.length).toBeLessThanOrEqual(SCREEN_KEY_MAX_LENGTH);
    }
    expect(new Set(values).size).toBe(values.length);
  });

  describe('withScreenKeys', () => {
    it('adds the key to a known route and keeps its other data', () => {
      const routes: Route[] = [{ path: 'dashboard', data: { permission: 'view_dashboard' } }];
      const [route] = withScreenKeys(routes);
      expect(route.data).toEqual({ permission: 'view_dashboard', [SCREEN_KEY_ROUTE_DATA]: ADMIN_SCREEN_KEYS.dashboard });
      expect(routes[0].data).toEqual({ permission: 'view_dashboard' });
    });

    it('adds data to a known route that had none', () => {
      const [route] = withScreenKeys([{ path: 'vendors' }]);
      expect(route.data).toEqual({ [SCREEN_KEY_ROUTE_DATA]: ADMIN_SCREEN_KEYS.vendors });
    });

    it('leaves unknown paths and pathless routes alone', () => {
      const unknown: Route = { path: 'not-a-screen' };
      const pathless: Route = { children: [] };
      const result = withScreenKeys([unknown, pathless]);
      expect(result[0]).toBe(unknown);
      expect(result[1]).toBe(pathless);
    });
  });
});
