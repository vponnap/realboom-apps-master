import { ADMIN_WALLET_ROUTES, ADMIN_WALLET_SCREEN_KEYS } from '../admin/shared/wallet.constants';
import { ADMIN_WALLET_ROUTE_CONFIG } from '../admin/admin-routing-module';
import { AGENT_WALLET_SCREEN_KEYS } from '../agent/agent-wallet.constants';
import { WALLET_HOME_SCREEN_KEY } from '../core/constants/wallet-access.constants';

/** Matches Rider_AuditService's screen key pattern. */
const KEY_FORMAT = /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/;

function keyOf(path: string): unknown {
  return ADMIN_WALLET_ROUTE_CONFIG.find((r) => r.path === path)?.data?.['screenKey'];
}

describe('wallet audit screen keys', () => {
  const all = [WALLET_HOME_SCREEN_KEY, ...Object.values(AGENT_WALLET_SCREEN_KEYS), ...Object.values(ADMIN_WALLET_SCREEN_KEYS)] as string[];

  it('are valid, at most 100 characters and unique across the portal', () => {
    for (const key of all) {
      expect(key).toMatch(KEY_FORMAT);
      expect(key.length).toBeLessThanOrEqual(100);
    }
    expect(new Set(all).size).toBe(all.length);
  });

  it('keeps the home key it already reported', () => {
    expect(WALLET_HOME_SCREEN_KEY).toBe('wallet.home');
  });

  it('gives every admin screen a key on its route, and each detail screen one of its own', () => {
    for (const route of ADMIN_WALLET_ROUTE_CONFIG) {
      expect(route.data?.['screenKey'], `route "${route.path}"`).toEqual(expect.any(String));
    }
    expect(keyOf(ADMIN_WALLET_ROUTES.user)).toBe(ADMIN_WALLET_SCREEN_KEYS.userDetail);
    expect(keyOf(ADMIN_WALLET_ROUTES.agent)).toBe(ADMIN_WALLET_SCREEN_KEYS.agentDetail);
    expect(keyOf(ADMIN_WALLET_ROUTES.journal)).toBe(ADMIN_WALLET_SCREEN_KEYS.journalDetail);
    expect(keyOf(ADMIN_WALLET_ROUTES.users)).toBe(ADMIN_WALLET_SCREEN_KEYS.users);
    expect(keyOf(ADMIN_WALLET_ROUTES.agents)).toBe(ADMIN_WALLET_SCREEN_KEYS.agents);
    expect(keyOf(ADMIN_WALLET_ROUTES.journals)).toBe(ADMIN_WALLET_SCREEN_KEYS.journals);
  });
});
