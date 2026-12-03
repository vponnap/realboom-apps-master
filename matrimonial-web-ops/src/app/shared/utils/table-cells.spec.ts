import { describe, expect, it } from 'vitest';

import { EMPTY_CELL } from '../constants/table-cell.constants';
import { amountTextParams, cellAmount, cellDate, cellDateTime, cellPercent, cellText, cellTimestamp } from './table-cells';

describe('table cell formatters', () => {
  it('cellText shows a placeholder for blanks and stringifies the rest', () => {
    expect(cellText(null)).toBe(EMPTY_CELL);
    expect(cellText(undefined)).toBe(EMPTY_CELL);
    expect(cellText('')).toBe(EMPTY_CELL);
    expect(cellText(0)).toBe('0');
    expect(cellText('abc')).toBe('abc');
  });

  it('formats dates, date-times and timestamps, with a placeholder when missing', () => {
    expect(cellDate('2026-01-05T15:20:00')).toBe('Jan 5, 2026');
    expect(cellDateTime('2026-01-05T15:20:00')).toBe('Jan 5, 2026, 3:20 PM');
    expect(cellTimestamp('2026-01-05T15:20:00')).toBe('5 Jan 2026, 15:20');
    expect(cellDate(null)).toBe(EMPTY_CELL);
    expect(cellDateTime(undefined)).toBe(EMPTY_CELL);
    expect(cellTimestamp('')).toBe(EMPTY_CELL);
  });

  it('cellAmount shows a { code, value } amount with its currency symbol and decimals', () => {
    expect(cellAmount({ code: 'INR', value: 3500 })).toBe('₹3,500.00');
    expect(cellAmount({ code: 'INR', value: 0 })).toBe('₹0.00');
    expect(cellAmount({ code: 'INR', value: null })).toBe(EMPTY_CELL);
    expect(cellAmount(null)).toBe(EMPTY_CELL);
    expect(cellAmount(undefined, 'USD')).toBe(EMPTY_CELL);
  });

  it('cellAmount still shows a legacy bare number or decimal text in the fallback currency', () => {
    expect(cellAmount(499, 'INR')).toBe('₹499.00');
    expect(cellAmount('10.5', 'INR')).toBe('₹10.50');
  });

  it('amountTextParams gives the code and the value with the currency decimals, or blanks', () => {
    expect(amountTextParams({ code: 'INR', value: 1500 })).toEqual({ currency: 'INR', amount: '1,500.00' });
    expect(amountTextParams(250, 'USD')).toEqual({ currency: 'USD', amount: '250.00' });
    expect(amountTextParams(null, 'INR')).toEqual({ currency: '', amount: '' });
  });

  it('cellPercent appends the sign', () => {
    expect(cellPercent(12.5)).toBe('12.5%');
    expect(cellPercent(0)).toBe('0%');
    expect(cellPercent(null)).toBe(EMPTY_CELL);
    expect(cellPercent(undefined)).toBe(EMPTY_CELL);
  });
});
