import { FormControl, FormGroup } from '@angular/forms';
import {
  amountToText, amountValidator, dateOrderValidator, dayEnd, dayStart, fromCents, isAmountText, isAtMostPercentMax, isPositiveAmount, isoToDay,
  normalizeAmount, requestAmount, sumAmounts, toCents,
} from './wallet-amount.util';

describe('amount text', () => {
  it('accepts unsigned amounts with at most two decimals', () => {
    expect(isAmountText('12')).toBe(true);
    expect(isAmountText(' 12.5 ')).toBe(true);
    expect(isAmountText('12.345')).toBe(false);
    expect(isAmountText('-1')).toBe(false);
    expect(isAmountText('')).toBe(false);
    expect(isAmountText(null)).toBe(false);
    expect(isAmountText(undefined)).toBe(false);
  });

  it('requires a non-zero digit for a positive amount', () => {
    expect(isPositiveAmount('0.01')).toBe(true);
    expect(isPositiveAmount('0.00')).toBe(false);
    expect(isPositiveAmount('abc')).toBe(false);
    expect(isPositiveAmount(null)).toBe(false);
  });

  it('reads an amount from the API ({ code, value } or a legacy number) by its value', () => {
    expect(isPositiveAmount({ code: 'INR', value: 0.01 })).toBe(true);
    expect(isPositiveAmount({ code: 'INR', value: 0 })).toBe(false);
    expect(isPositiveAmount({ code: 'INR', value: null })).toBe(false);
    expect(isPositiveAmount(12)).toBe(true);
  });

  it('normalises to two decimals and strips leading zeros', () => {
    expect(normalizeAmount('12')).toBe('12.00');
    expect(normalizeAmount('0012.5')).toBe('12.50');
    expect(normalizeAmount('0')).toBe('0.00');
    expect(normalizeAmount(' 7.05 ')).toBe('7.05');
  });
});

describe('exact cents arithmetic', () => {
  it('converts to cents, treating malformed input as zero', () => {
    expect(toCents('1.5')).toBe(150n);
    expect(toCents('-12.30')).toBe(-1230n);
    expect(toCents('7')).toBe(700n);
    expect(toCents('1.234')).toBe(0n);
    expect(toCents(null)).toBe(0n);
    expect(toCents(undefined)).toBe(0n);
  });
  it('converts a { code, value } amount or a number to cents, rounding half up', () => {
    expect(toCents({ code: 'INR', value: 12.3 })).toBe(1230n);
    expect(toCents({ code: 'INR', value: 1.005 })).toBe(101n);
    expect(toCents({ code: 'INR', value: -2.5 })).toBe(-250n);
    expect(toCents({ code: 'INR', value: null })).toBe(0n);
    expect(toCents(7)).toBe(700n);
  });
  it('formats cents with sign and padding', () => {
    expect(fromCents(1234n)).toBe('12.34');
    expect(fromCents(-5n)).toBe('-0.05');
    expect(fromCents(0n)).toBe('0.00');
  });
  it('sums without floating point error, as { code, value }', () => {
    expect(sumAmounts([{ code: 'INR', value: 0.1 }, { code: 'INR', value: 0.2 }, null, undefined])).toEqual({ code: 'INR', value: 0.3 });
    expect(sumAmounts([])).toEqual({ code: 'INR', value: 0 });
    expect(sumAmounts([{ code: 'INR', value: -1 }, { code: 'INR', value: 0.5 }])).toEqual({ code: 'INR', value: -0.5 });
  });
  it('still sums legacy decimal text and keeps the currency of the amounts', () => {
    expect(sumAmounts(['0.10', '0.20', 'junk'])).toEqual({ code: 'INR', value: 0.3 });
    expect(sumAmounts(['1.00', { code: 'usd', value: 2 }])).toEqual({ code: 'USD', value: 3 });
  });
  it('limits a percent to 100', () => {
    expect(isAtMostPercentMax('100')).toBe(true);
    expect(isAtMostPercentMax('100.00')).toBe(true);
    expect(isAtMostPercentMax('100.01')).toBe(false);
  });
});

describe('amountValidator', () => {
  const run = (positive: boolean, value: unknown) => amountValidator(positive)(new FormControl(value));
  it('lets a blank value through (required is a separate validator)', () => {
    expect(run(true, '')).toBeNull();
    expect(run(true, null)).toBeNull();
  });
  it('flags malformed and, when asked, zero amounts', () => {
    expect(run(false, 'x')).toEqual({ amount: true });
    expect(run(true, '0')).toEqual({ positive: true });
    expect(run(false, '0')).toBeNull();
    expect(run(true, '1.5')).toBeNull();
  });
});

describe('day helpers', () => {
  it('turns a day into UTC start and end instants, and blank into undefined', () => {
    expect(dayStart('2026-01-02')).toBe('2026-01-02T00:00:00Z');
    expect(dayEnd('2026-01-02')).toBe('2026-01-02T23:59:59Z');
    expect(dayStart('')).toBeUndefined();
    expect(dayEnd(null)).toBeUndefined();
    expect(dayStart(undefined)).toBeUndefined();
  });
  it('cuts an ISO instant to its day', () => {
    expect(isoToDay('2026-01-02T05:00:00Z')).toBe('2026-01-02');
    expect(isoToDay(null)).toBe('');
    expect(isoToDay(undefined)).toBe('');
  });
});

describe('dateOrderValidator', () => {
  const group = (from: unknown, to: unknown) => new FormGroup({ from: new FormControl(from), to: new FormControl(to) });
  const check = (from: unknown, to: unknown) => dateOrderValidator('from', 'to')(group(from, to));
  it('flags an end before the start only', () => {
    expect(check('2026-02-01', '2026-01-01')).toEqual({ dateOrder: true });
    expect(check('2026-01-01', '2026-01-01')).toBeNull();
    expect(check('2026-01-01', '')).toBeNull();
    expect(check('', '2026-01-01')).toBeNull();
    expect(check(null, null)).toBeNull();
  });
  it('ignores missing controls', () => {
    expect(dateOrderValidator('a', 'b')(new FormGroup({}))).toBeNull();
  });
});

describe('request amounts', () => {
  it('turns typed text into { code, value } in the wallet currency', () => {
    expect(requestAmount('1500')).toEqual({ code: 'INR', value: 1500 });
    expect(requestAmount(' 12.5 ')).toEqual({ code: 'INR', value: 12.5 });
    expect(requestAmount('0')).toEqual({ code: 'INR', value: 0 });
  });
  it('never builds { code, value: null }: blank, unreadable or negative text is null', () => {
    expect(requestAmount('')).toBeNull();
    expect(requestAmount('   ')).toBeNull();
    expect(requestAmount(null)).toBeNull();
    expect(requestAmount('abc')).toBeNull();
    expect(requestAmount('-5')).toBeNull();
  });
  it('shows an amount from the API as editable text with two decimals', () => {
    expect(amountToText({ code: 'INR', value: 12.5 })).toBe('12.50');
    expect(amountToText('7')).toBe('7.00');
    expect(amountToText({ code: 'INR', value: null })).toBe('');
    expect(amountToText(null)).toBe('');
  });
});
