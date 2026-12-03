import { WalletOverview } from '../admin/shared/wallet.models';
import { amountOf, liabilitySpec, overviewKpis, perAppSpec, walletBriefing } from './wallet-home.helpers';

const inr = (value: number) => ({ code: 'INR', value });
const t = (key: string, params?: Record<string, unknown>): string => (params ? `${key}|${JSON.stringify(params)}` : key);
const overview = (over: Partial<WalletOverview> = {}): WalletOverview => ({
  customerOutstanding: inr(0), customerHeld: inr(0), agentFloatOutstanding: inr(0), agentEarningsOwed: inr(0), totalLiability: inr(0),
  customerCount: 0, agentCount: 0, perApp: [], lastReconciliation: null, ...over,
});

describe('wallet home helpers', () => {
  it('reads a { code, value } amount, legacy decimal text and unreadable text as a number', () => {
    expect(amountOf(inr(12.5))).toBe(12.5);
    expect(amountOf('12.50')).toBe(12.5);
    expect(amountOf('abc')).toBe(0);
    expect(amountOf(null)).toBe(0);
  });

  it('builds amount and count cards', () => {
    const kpis = overviewKpis(overview({ totalLiability: inr(250000), customerCount: 1200 }), t);
    expect(kpis).toHaveLength(6);
    expect(kpis[0].value).toContain('2.5L');
    expect(kpis[4].value).not.toContain('₹');
  });

  it('draws the liability donut only when something is owed', () => {
    expect(liabilitySpec(overview(), t)).toBeNull();
    const spec = liabilitySpec(overview({ customerOutstanding: inr(10), agentFloatOutstanding: inr(5), agentEarningsOwed: inr(1), totalLiability: inr(16) }), t);
    expect(spec).toMatchObject({ type: 'donut', series: [10, 5, 1], format: 'currency' });
    expect(spec?.labels).toHaveLength(3);
  });

  it('draws issued against consumed per app, and nothing when all are zero', () => {
    const zero = { appCode: 'A', issued: inr(0), purchased: inr(0), consumed: inr(0), refunded: inr(0), commission: inr(0), expired: inr(0) };
    expect(perAppSpec([zero], t)).toBeNull();
    expect(perAppSpec([], t)).toBeNull();
    const spec = perAppSpec([{ ...zero, issued: inr(9) }, { ...zero, appCode: 'B', consumed: inr(4) }], t);
    expect(spec?.series).toEqual([{ name: 'walletHome.charts.issued', data: [9, 0] }, { name: 'walletHome.charts.consumed', data: [0, 4] }]);
    expect(spec?.labels).toEqual(['A', 'B']);
  });

  it('adds a reconciliation note only when there was a run, as a warning when it found mismatches', () => {
    expect(walletBriefing(overview(), true, t).notes).toHaveLength(2);
    const clean = walletBriefing(overview({ lastReconciliation: { mismatchCount: 0 } as never }), false, t).notes[2];
    expect(clean).toMatchObject({ icon: 'bi-check2-circle', text: expect.stringContaining('walletHome.briefing.reconciled') });
    const bad = walletBriefing(overview({ lastReconciliation: { mismatchCount: 3 } as never }), true, t).notes[2];
    expect(bad).toMatchObject({ icon: 'bi-exclamation-triangle', link: '/admin/reconciliation' });
  });
});
