import { enterHostMode } from '../core/utils/wallet-host';
import { ADMIN_AGENTS_HINT, AGENT_WALLET_API, AGENT_WALLET_ROUTES, AGENT_WALLET_ROUTE_PATHS } from './agent-wallet.constants';

describe('agent wallet constants', () => {
  afterEach(() => enterHostMode('', '/login', null as unknown as string));

  it('builds the agent routes under the standalone root', () => {
    expect(AGENT_WALLET_ROUTES.overview).toBe('/agent');
    expect(AGENT_WALLET_ROUTES.load).toBe(`/agent/${AGENT_WALLET_ROUTE_PATHS.load}`);
    expect(AGENT_WALLET_ROUTES.transactions).toBe('/agent/transactions');
    expect(AGENT_WALLET_ROUTES.customers).toBe('/agent/customers');
    expect(AGENT_WALLET_ROUTES.earnings).toBe('/agent/earnings');
    expect(AGENT_WALLET_ROUTES.team).toBe('/agent/team');
    expect(AGENT_WALLET_ROUTES.teamMovement).toBe('/agent/team/movement');
    expect(ADMIN_AGENTS_HINT.link).toBe('/admin/agents');
  });

  it('prefixes every route with the host mount point when hosted in Rider_Web', () => {
    enterHostMode('/wallet', '/auth/login', '/today');
    expect(AGENT_WALLET_ROUTES.overview).toBe('/wallet/agent');
    expect(AGENT_WALLET_ROUTES.teamMovement).toBe('/wallet/agent/team/movement');
    expect(ADMIN_AGENTS_HINT.link).toBe('/wallet/admin/agents');
  });

  it('URL-encodes the id in the cash handover cancel path', () => {
    expect(AGENT_WALLET_API.cashHandoverCancel('a b/1')).toBe('/agent/cash-handovers/a%20b%2F1/cancel');
  });

  it('names the privilege that unlocks the admin hint', () => {
    expect(ADMIN_AGENTS_HINT.privilege).toBe('WALLET_ADMIN_AGENT_FLOAT_TOPUP');
  });
});
