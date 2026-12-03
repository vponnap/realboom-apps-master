import { padAmountText, sanitizeAmountText } from './money.util';

describe('sanitizeAmountText', () => {
  it('keeps digits and one decimal point with at most two decimals', () => {
    expect(sanitizeAmountText('₹1,500.505')).toBe('1500.50');
    expect(sanitizeAmountText('12.3.4')).toBe('12.34');
    expect(sanitizeAmountText('abc')).toBe('');
    expect(sanitizeAmountText('500.')).toBe('500.');
    expect(sanitizeAmountText(null)).toBe('');
  });
});

describe('padAmountText', () => {
  it('always gives two decimals', () => {
    expect(padAmountText('500')).toBe('500.00');
    expect(padAmountText('500.5')).toBe('500.50');
    expect(padAmountText('500.')).toBe('500.00');
    expect(padAmountText('')).toBe('');
    expect(padAmountText('x')).toBe('x');
  });
});
