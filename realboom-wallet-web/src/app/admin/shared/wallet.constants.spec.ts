import { WALLET_API } from './wallet.constants';

describe('WALLET_API path builders', () => {
  const idBuilders: [keyof typeof WALLET_API, string][] = [
    ['accountEntries', '/accounts/{id}/entries'],
    ['accountStatus', '/accounts/{id}/status'],
    ['userWallet', '/users/{id}/wallet'],
    ['teamMovement', '/users/{id}/team-movement'],
    ['disputeResolution', '/disputes/{id}/resolution'],
    ['alertAcknowledgement', '/alerts/{id}/acknowledgement'],
    ['approvalFloatTopup', '/approvals/float-topups/{id}'],
    ['cashHandoverConfirm', '/cash-handovers/{id}/confirm'],
    ['cashHandoverReject', '/cash-handovers/{id}/reject'],
    ['journal', '/journals/{id}'],
    ['journalReverse', '/journals/{id}/reverse'],
    ['floatTopups', '/agents/{id}/float-topups'],
    ['creditLimit', '/agents/{id}/credit-limit'],
  ];

  it.each(idBuilders)('%s embeds the id, URL-encoded', (name, suffix) => {
    const build = WALLET_API[name] as (id: string) => string;
    const url = build('a b/c');
    expect(url.endsWith(suffix.replace('{id}', 'a%20b%2Fc'))).toBe(true);
    expect(url).not.toContain('a b/c');
  });

  it('keeps the static paths under the admin base', () => {
    const statics = (Object.values(WALLET_API) as unknown[]).filter((v): v is string => typeof v === 'string');
    expect(statics.length).toBeGreaterThan(15);
    const base = statics[0].replace(/\/overview$/, '');
    expect(statics.every((p) => p.startsWith(base))).toBe(true);
  });
});
