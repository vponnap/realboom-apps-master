import { describe, expect, it } from 'vitest';
import { unwrap } from '../credits/credits.service';
import { daysLeft, formatMoney } from './store.helpers';

describe('store.helpers', () => {
  it('formats a { code, value } amount with its own currency and decimal places', () => {
    expect(formatMoney({ code: 'INR', value: 1999 })).toBe('₹1,999.00');
    expect(formatMoney({ code: 'INR', value: 150000 })).toBe('₹1,50,000.00');
    expect(formatMoney({ code: 'INR', value: null })).toBe('');
    expect(formatMoney(null)).toBe('');
  });

  it('still shows a legacy bare number or decimal text, with the fallback currency or none', () => {
    expect(formatMoney(1999, 'INR')).toBe('₹1,999.00');
    expect(formatMoney('499.5', 'INR')).toBe('₹499.50');
    expect(formatMoney('120.00')).toBe('120.00');
    expect(formatMoney('abc', 'INR')).toBe('');
  });

  it('counts whole days left, never below zero', () => {
    const now = new Date('2026-01-01T00:00:00Z');
    expect(daysLeft('2026-01-11T00:00:00Z', now)).toBe(10);
    expect(daysLeft('2026-01-01T06:00:00Z', now)).toBe(1);
    expect(daysLeft('2025-12-01T00:00:00Z', now)).toBe(0);
    expect(daysLeft(null, now)).toBe(0);
  });
});

describe('wallet envelope', () => {
  it('returns the payload and refuses a refusal or an empty answer', () => {
    expect(unwrap({ success: true, responseObject: { a: 1 } })).toEqual({ a: 1 });
    expect(() => unwrap({ success: false, message: 'no' })).toThrow('no');
    expect(() => unwrap({ success: true })).toThrow();
  });
});
