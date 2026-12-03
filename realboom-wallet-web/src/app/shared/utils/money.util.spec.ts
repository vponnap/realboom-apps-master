import { formatMoney } from './money.util';

describe('formatMoney', () => {
  it('adds the symbol, groups the digits the Indian way and keeps two decimals', () => {
    expect(formatMoney('1234567.5')).toBe('₹12,34,567.50');
    expect(formatMoney('250000')).toBe('₹2,50,000.00');
    expect(formatMoney('0.1')).toBe('₹0.10');
    expect(formatMoney(1500)).toBe('₹1,500.00');
  });

  it('keeps the sign in front of the symbol and can leave the symbol out', () => {
    expect(formatMoney('-1200.25')).toBe('-₹1,200.25');
    expect(formatMoney('1200', false)).toBe('1,200.00');
  });

  it('shows a dash for nothing and leaves other text alone', () => {
    expect(formatMoney(null)).toBe('—');
    expect(formatMoney('')).toBe('—');
    expect(formatMoney('abc')).toBe('abc');
    expect(formatMoney('1.234')).toBe('1.234');
  });

  it('formats a { code, value } amount in its own currency, the wallet currency when it names none', () => {
    expect(formatMoney({ code: 'INR', value: 1234567.5 })).toBe('₹12,34,567.50');
    expect(formatMoney({ code: 'INR', value: -1200.25 })).toBe('-₹1,200.25');
    expect(formatMoney({ code: 'INR', value: 1200 }, false)).toBe('1,200.00');
    expect(formatMoney({ code: '', value: 5 })).toBe('₹5.00');
    expect(formatMoney({ code: 'USD', value: 5 })).toBe('$5.00');
    expect(formatMoney({ code: 'INR', value: null })).toBe('—');
  });

  it('is exact for amounts beyond floating-point range', () => {
    expect(formatMoney('12345678901234567.89')).toBe('₹12,34,56,78,90,12,34,567.89');
  });
});
