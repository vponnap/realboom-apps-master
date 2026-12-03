import { buildSettlementMatrix, defaultReportRange } from './wallet-reports.util';

const inr = (value: number) => ({ code: 'INR', value });

describe('buildSettlementMatrix', () => {
  it('is empty for no cells', () => {
    const m = buildSettlementMatrix([]);
    expect(m.sources).toEqual([]);
    expect(m.consumers).toEqual([]);
    expect(m.grandTotal).toEqual(inr(0));
  });

  it('sorts apps, sums repeated cells exactly and totals rows and columns', () => {
    const m = buildSettlementMatrix([
      { sourceAppCode: 'B', consumingAppCode: 'Y', amount: inr(0.1) },
      { sourceAppCode: 'A', consumingAppCode: 'Y', amount: inr(1.2) },
      { sourceAppCode: 'A', consumingAppCode: 'X', amount: inr(0.2) },
      { sourceAppCode: 'A', consumingAppCode: 'X', amount: inr(0.1) },
    ]);
    expect(m.sources).toEqual(['A', 'B']);
    expect(m.consumers).toEqual(['X', 'Y']);
    expect(m.cells['A']['X']).toEqual(inr(0.3));
    expect(m.cells['B']['X']).toBeNull();
    expect(m.rowTotals).toEqual({ A: inr(1.5), B: inr(0.1) });
    expect(m.columnTotals).toEqual({ X: inr(0.3), Y: inr(1.3) });
    expect(m.grandTotal).toEqual(inr(1.6));
  });

  it('still sums a legacy decimal-string amount sent during the rollout', () => {
    const legacy = '0.25' as unknown as { code: string; value: number };
    const m = buildSettlementMatrix([
      { sourceAppCode: 'A', consumingAppCode: 'X', amount: legacy },
      { sourceAppCode: 'A', consumingAppCode: 'X', amount: inr(0.5) },
    ]);
    expect(m.cells['A']['X']).toEqual(inr(0.75));
    expect(m.grandTotal).toEqual(inr(0.75));
  });
});

describe('defaultReportRange', () => {
  it('covers today and the 29 days before it', () => {
    expect(defaultReportRange(new Date('2026-03-31T12:00:00Z'))).toEqual({ from: '2026-03-02', to: '2026-03-31' });
  });
  it('crosses a month boundary', () => {
    expect(defaultReportRange(new Date('2026-01-10T00:00:00Z'))).toEqual({ from: '2025-12-12', to: '2026-01-10' });
  });
});
