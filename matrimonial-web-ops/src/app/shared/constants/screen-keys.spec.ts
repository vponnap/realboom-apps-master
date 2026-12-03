import { Route } from '@angular/router';
import { describe, expect, it } from 'vitest';

import { AGENT_ROUTES } from '../../agent/agent.routes';
import { MATRIMONY_CONTENT_ROUTES } from '../../matrimony-routes';
import {
  MATRIMONY_AGENT_SCREEN_KEYS,
  MATRIMONY_SCREEN_KEYS,
  SCREEN_KEY_MAX_LENGTH,
  SCREEN_KEY_PATTERN,
  SCREEN_KEY_ROUTE_DATA,
} from './screen-keys';

const keyOf = (route: Route): unknown => route.data?.[SCREEN_KEY_ROUTE_DATA];

/** Every screen route of the remote: the content routes plus the agent area's leaves (its parent carries no key). */
function screenRoutes(): { name: string; route: Route }[] {
  const screens: { name: string; route: Route }[] = [];
  for (const route of MATRIMONY_CONTENT_ROUTES) {
    if (route.redirectTo !== undefined) continue;
    if (route.path === 'agent') {
      AGENT_ROUTES.forEach((leaf) => screens.push({ name: `agent/${leaf.path}`, route: leaf }));
    } else {
      screens.push({ name: String(route.path), route });
    }
  }
  return screens;
}

describe('matrimony screen keys (audit trail)', () => {
  it('gives every routed screen an explicit screen key, never a path-derived fallback', () => {
    const screens = screenRoutes();
    expect(screens.length).toBeGreaterThan(15);
    for (const { name, route } of screens) {
      expect(typeof keyOf(route), `${name} has no data.screenKey`).toBe('string');
    }
  });

  it('uses keys that match the audit service pattern, stay under the length cap and sit in the matrimony feature', () => {
    for (const { name, route } of screenRoutes()) {
      const key = keyOf(route) as string;
      expect(SCREEN_KEY_PATTERN.test(key), `${name}: ${key}`).toBe(true);
      expect(key.length).toBeLessThanOrEqual(SCREEN_KEY_MAX_LENGTH);
      expect(key.startsWith('matrimony.'), `${name}: ${key}`).toBe(true);
    }
  });

  it('never shares a key between two screens', () => {
    const keys = screenRoutes().map(({ route }) => keyOf(route) as string);
    expect(new Set(keys).size).toBe(keys.length);
  });

  it('has no unused entries in the key tables', () => {
    const used = new Set(screenRoutes().map(({ route }) => keyOf(route)));
    for (const key of [...Object.values(MATRIMONY_SCREEN_KEYS), ...Object.values(MATRIMONY_AGENT_SCREEN_KEYS)]) {
      expect(used.has(key), `${key} is declared but no route carries it`).toBe(true);
    }
  });
});
