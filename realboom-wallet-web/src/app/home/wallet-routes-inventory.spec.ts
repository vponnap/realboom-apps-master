import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { ADMIN_WALLET_ROUTES, ADMIN_WALLET_SCREEN_KEYS } from '../admin/shared/wallet.constants';
import { AGENT_WALLET_ROUTE_PATHS } from '../agent/agent-wallet.constants';
import { ADMIN_PERMISSIONS, AGENT_PERMISSIONS, APP_ROUTES } from '../core/constants/wallet-access.constants';
import { WALLET_HOME_SECTIONS } from './wallet-home.constants';

/**
 * The wallet screens that exist today. If one of these changes or goes missing the test fails, so a redesign can never
 * silently remove a screen, a route, a screen key or a permission.
 */
describe('Wallet routes inventory', () => {
  it('keeps every admin route', () => {
    expect(Object.values(ADMIN_WALLET_ROUTES)).toEqual(expect.arrayContaining([
      '', 'users', 'users/:userId', 'agents', 'agents/:userId', 'journals', 'journals/:journalId', 'system-accounts',
      'reports', 'reconciliation', 'team-movement', 'department-funding',
    ]));
  });

  it('keeps every agent route', () => {
    expect(Object.values(AGENT_WALLET_ROUTE_PATHS)).toEqual(expect.arrayContaining([
      '', 'load', 'transactions', 'customers', 'team', 'team/movement', 'earnings', 'cash',
    ]));
  });

  it('keeps the top-level areas and the home', () => {
    expect(APP_ROUTES).toEqual({ login: 'login', agent: 'agent', admin: 'admin', home: 'home' });
  });

  it('keeps every audit screen key', () => {
    expect(Object.values(ADMIN_WALLET_SCREEN_KEYS)).toEqual(expect.arrayContaining([
      'admin.wallet', 'admin.wallet.users', 'admin.wallet.agents', 'admin.wallet.journals', 'admin.wallet.system-accounts',
      'admin.wallet.reports',
      'admin.wallet.reconciliation', 'admin.wallet.team-movement', 'admin.wallet.department-funding',
    ]));
  });

  it('keeps every permission key', () => {
    expect(Object.values(ADMIN_PERMISSIONS)).toEqual(expect.arrayContaining([
      'view_wallet_overview', 'view_wallet_users', 'view_wallet_agents', 'view_wallet_journals',
      'view_wallet_reports', 'view_wallet_reconciliation',
      'view_wallet_team_movement', 'view_wallet_department_funding',
    ]));
    expect(Object.values(AGENT_PERMISSIONS)).toEqual(expect.arrayContaining([
      'view_agent_wallet', 'load_agent_wallet', 'view_agent_customers', 'view_agent_earnings', 'distribute_team_wallet', 'view_team_movement',
    ]));
  });
});

describe('Wallet home', () => {
  const cards = WALLET_HOME_SECTIONS.flatMap((s) => s.cards);

  it('only offers screens behind a real permission key', () => {
    for (const card of cards) {
      expect(ROU_PERMISSION_PRIVILEGES[card.permission], card.permission).toBeTruthy();
    }
  });

  it('points every card at an in-portal path', () => {
    for (const card of cards) {
      expect(card.path.startsWith('/agent') || card.path.startsWith('/admin'), card.path).toBe(true);
    }
  });

  it('has a plain-language title and sentence for every card', () => {
    for (const card of cards) {
      expect(card.titleKey && card.descriptionKey).toBeTruthy();
    }
  });
});
