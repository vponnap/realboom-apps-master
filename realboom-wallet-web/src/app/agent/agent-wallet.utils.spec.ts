import { HttpErrorResponse } from '@angular/common/http';
import { EMPTY_VALUE, GENERIC_ERROR_KEY, JOURNAL_TYPE_LABEL_KEYS } from './agent-wallet.constants';
import { EntryView } from './agent-wallet.models';
import {
  compareAmounts,
  dayEndIso,
  dayStartIso,
  emptyTransactionFilters,
  formatAmount,
  fromMinorUnits,
  labelKeyFor,
  mergePerApp,
  normalizeAmountInput,
  onboardedGrantedApps,
  referenceText,
  splitEqually,
  sumAmounts,
  toMinorUnits,
  walletErrorCode,
  walletErrorKey,
} from './agent-wallet.utils';

const httpError = (status: number, body: unknown) => new HttpErrorResponse({ status, error: body });
const inr = (value: number) => ({ code: 'INR', value });

describe('agent wallet amount helpers', () => {
  it('converts decimal strings to integer minor units without float math', () => {
    expect(toMinorUnits('10000.10')).toBe(1000010n);
    expect(toMinorUnits('0.30')).toBe(30n);
    expect(toMinorUnits('0.3')).toBe(30n);
    expect(toMinorUnits('-1.05')).toBe(-105n);
    expect(toMinorUnits(' 7 ')).toBe(700n);
    expect(toMinorUnits('1.239')).toBe(123n); // extra decimals are truncated
    expect(toMinorUnits('1e3')).toBeNull();
    expect(toMinorUnits('')).toBeNull();
    expect(toMinorUnits(null)).toBeNull();
  });

  it('converts minor units back to a 2-decimal string', () => {
    expect(fromMinorUnits(1000010n)).toBe('10000.10');
    expect(fromMinorUnits(30n)).toBe('0.30');
    expect(fromMinorUnits(-5n)).toBe('-0.05');
    expect(fromMinorUnits(0n)).toBe('0.00');
  });

  it('sums exactly where floats would drift (0.10 + 0.20 = 0.30)', () => {
    expect(sumAmounts(['0.10', '0.20'])).toBe('0.30');
    expect(sumAmounts(['10000.10', '0.30', 'bad'])).toBe('10000.40');
    expect(sumAmounts([])).toBe('0.00');
  });

  it('compares amounts like a comparator and returns null for non-numbers', () => {
    expect(compareAmounts('10000.10', '10000.1')).toBe(0);
    expect(compareAmounts('0.30', '0.29')).toBe(1);
    expect(compareAmounts('0.29', '0.30')).toBe(-1);
    expect(compareAmounts('x', '1')).toBeNull();
  });

  it('normalizes a typed amount to the API format and rejects zero, negatives and >2 decimals', () => {
    expect(normalizeAmountInput('500')).toBe('500.00');
    expect(normalizeAmountInput(' 0.3 ')).toBe('0.30');
    expect(normalizeAmountInput('10000.10')).toBe('10000.10');
    expect(normalizeAmountInput('0')).toBeNull();
    expect(normalizeAmountInput('0.00')).toBeNull();
    expect(normalizeAmountInput('-5')).toBeNull();
    expect(normalizeAmountInput('1.234')).toBeNull();
    expect(normalizeAmountInput('abc')).toBeNull();
    expect(normalizeAmountInput(null)).toBeNull();
  });

  it('formats grouped amounts exactly', () => {
    expect(formatAmount('10000.10')).toBe('10,000.10');
    expect(formatAmount('0.30')).toBe('0.30');
    expect(formatAmount(null)).toBe(EMPTY_VALUE);
    expect(formatAmount('n/a')).toBe('n/a');
  });
});

describe('agent wallet error helpers', () => {
  it('reads the errorCode from a CommonResponseObject error body', () => {
    expect(walletErrorCode(httpError(422, { success: false, errorCode: 'INSUFFICIENT_BALANCE' }))).toBe('INSUFFICIENT_BALANCE');
  });

  it('treats a bare 503 as DOWNSTREAM_UNAVAILABLE and anything else without a code as null', () => {
    expect(walletErrorCode(httpError(503, null))).toBe('DOWNSTREAM_UNAVAILABLE');
    expect(walletErrorCode(httpError(500, 'boom'))).toBeNull();
    expect(walletErrorCode(httpError(400, { errorCode: '' }))).toBeNull();
    expect(walletErrorCode(new Error('not http'))).toBeNull();
  });

  it('maps known codes to their translation key and unknown codes to the generic key', () => {
    expect(walletErrorKey(httpError(422, { errorCode: 'INSUFFICIENT_BALANCE' }))).toBe('agentWallet.errors.INSUFFICIENT_BALANCE');
    expect(walletErrorKey(httpError(503, null))).toBe('agentWallet.errors.DOWNSTREAM_UNAVAILABLE');
    expect(walletErrorKey(httpError(400, { errorCode: 'SOMETHING_NEW' }))).toBe(GENERIC_ERROR_KEY);
    expect(walletErrorKey(httpError(0, null))).toBe(GENERIC_ERROR_KEY);
  });
});

describe('agent wallet misc helpers', () => {
  it('returns the label key for known codes and null otherwise', () => {
    expect(labelKeyFor(JOURNAL_TYPE_LABEL_KEYS, 'AGENT_LOAD')).toBe('agentWallet.journalTypes.AGENT_LOAD');
    expect(labelKeyFor(JOURNAL_TYPE_LABEL_KEYS, 'UNKNOWN')).toBeNull();
    expect(labelKeyFor(JOURNAL_TYPE_LABEL_KEYS, null)).toBeNull();
  });

  it('turns a date input into UTC day bounds', () => {
    expect(dayStartIso('2026-03-04')).toBe('2026-03-04T00:00:00Z');
    expect(dayEndIso('2026-03-04')).toBe('2026-03-04T23:59:59Z');
    expect(dayStartIso('')).toBeUndefined();
    expect(dayEndIso('')).toBeUndefined();
  });

  it('merges float and earnings per-app totals into one row per app, keeping the latest entry time', () => {
    const rows = mergePerApp(
      [
        { appCode: 'A', totalCredit: inr(100), totalDebit: inr(40), lastEntryAt: '2026-01-02T00:00:00Z' },
        { appCode: 'B', totalCredit: inr(5), totalDebit: inr(0), lastEntryAt: null },
      ],
      [
        { appCode: 'A', totalCredit: inr(3), totalDebit: inr(0), lastEntryAt: '2026-01-05T00:00:00Z' },
        { appCode: 'C', totalCredit: inr(1), totalDebit: inr(0), lastEntryAt: '2026-01-01T00:00:00Z' },
      ],
    );

    expect(rows).toEqual([
      { appCode: 'A', floatCredit: inr(100), floatDebit: inr(40), earningsCredit: inr(3), lastEntryAt: '2026-01-05T00:00:00Z' },
      { appCode: 'B', floatCredit: inr(5), floatDebit: inr(0), earningsCredit: inr(0), lastEntryAt: null },
      { appCode: 'C', floatCredit: inr(0), floatDebit: inr(0), earningsCredit: inr(1), lastEntryAt: '2026-01-01T00:00:00Z' },
    ]);
  });

  it('reads legacy decimal-string totals into { code, value } rows', () => {
    const legacy = (text: string) => text as unknown as { code: string; value: number };
    const rows = mergePerApp([{ appCode: 'A', totalCredit: legacy('12.50'), totalDebit: null, lastEntryAt: null }], []);
    expect(rows).toEqual([{ appCode: 'A', floatCredit: inr(12.5), floatDebit: null, earningsCredit: inr(0), lastEntryAt: null }]);
  });

  it('builds empty ledger filters for a tab', () => {
    expect(emptyTransactionFilters('EARNINGS')).toEqual({ account: 'EARNINGS', app: '', direction: '', from: '', to: '' });
  });

  it('shows the business reference when present, otherwise the journal id', () => {
    const base = { journalId: 'j-1', referenceType: null, referenceId: null } as EntryView;
    expect(referenceText({ ...base, referenceType: 'BOOKING', referenceId: 'b-9' })).toBe('BOOKING · b-9');
    expect(referenceText({ ...base, referenceId: 'b-9' })).toBe('b-9');
    expect(referenceText(base)).toBe('j-1');
    expect(referenceText({ ...base, journalId: '' })).toBe(EMPTY_VALUE);
  });
});

describe('splitEqually', () => {
  it('shares a total so the parts add up exactly, the leftover cents going to the first people', () => {
    expect(splitEqually('100.00', 3)).toEqual(['33.34', '33.33', '33.33']);
    expect(sumAmounts(splitEqually('100.00', 3))).toBe('100.00');
    expect(splitEqually('90.00', 3)).toEqual(['30.00', '30.00', '30.00']);
    expect(splitEqually('0.01', 3)).toEqual(['0.01', '0.00', '0.00']);
    expect(splitEqually(inr(10), 4)).toEqual(['2.50', '2.50', '2.50', '2.50']);
  });

  it('gives nothing for a non-positive total or nobody to share with', () => {
    expect(splitEqually('0', 3)).toEqual([]);
    expect(splitEqually('abc', 3)).toEqual([]);
    expect(splitEqually('100.00', 0)).toEqual([]);
  });
});

describe('onboardedGrantedApps', () => {
  it('keeps only granted registered apps, once each, in registry order', () => {
    const apps = onboardedGrantedApps([
      { appCode: 'BESTRIDE', displayName: 'BestRide', granted: false },
      { appCode: 'MATRIMONY', displayName: 'Matrimony', granted: true },
      { appCode: '', displayName: 'Blank', granted: true },
      { appCode: 'MATRIMONY', displayName: 'Again', granted: true },
      { appCode: 'SHOP', displayName: 'Shop', granted: true },
    ]);
    expect(apps.map((a) => a.appCode)).toEqual(['MATRIMONY', 'SHOP']);
    expect(apps[0].displayName).toBe('Matrimony');
  });

  it('returns an empty list for no registry', () => {
    expect(onboardedGrantedApps(null)).toEqual([]);
    expect(onboardedGrantedApps(undefined)).toEqual([]);
    expect(onboardedGrantedApps([])).toEqual([]);
  });
});

describe('{ code, value } amounts', () => {
  it('reads them into minor units, rounding half up', () => {
    expect(toMinorUnits(inr(10000.1))).toBe(1000010n);
    expect(toMinorUnits(inr(1.005))).toBe(101n);
    expect(toMinorUnits({ code: 'INR', value: null })).toBeNull();
  });

  it('sums and compares them with legacy text', () => {
    expect(sumAmounts([inr(0.1), '0.20', null])).toBe('0.30');
    expect(compareAmounts(inr(10.5), '10.50')).toBe(0);
    expect(compareAmounts(inr(10.51), inr(10.5))).toBe(1);
    expect(compareAmounts(null, inr(1))).toBeNull();
  });

  it('formats them grouped without a symbol', () => {
    expect(formatAmount(inr(1234567.5))).toBe('12,34,567.50');
    expect(formatAmount({ code: 'INR', value: null })).toBe(EMPTY_VALUE);
  });
});
