import { EMPTY_VALUE } from './agent-wallet.constants';
import { WalletAmountPipe } from './wallet-amount.pipe';

describe('WalletAmountPipe', () => {
  const pipe = new WalletAmountPipe();

  it('formats decimal strings exactly, without float rounding errors', () => {
    expect(pipe.transform('10000.10')).toBe('10,000.10');
    expect(pipe.transform('0.30')).toBe('0.30');
    expect(pipe.transform('0.1')).toBe('0.10');
    // Beyond float precision (> 2^53 minor units would lose cents with parseFloat-based math).
    expect(pipe.transform('1234567890123.99')).toBe('12,34,56,78,90,123.99');
  });

  it('formats a { code, value } amount without a symbol', () => {
    expect(pipe.transform({ code: 'INR', value: 1234567.5 })).toBe('12,34,567.50');
    expect(pipe.transform({ code: 'INR', value: -0.3 })).toBe('-0.30');
    expect(pipe.transform({ code: 'INR', value: null })).toBe(EMPTY_VALUE);
  });

  it('groups in the Indian style and always shows two decimals', () => {
    expect(pipe.transform('1234567.5')).toBe('12,34,567.50');
    expect(pipe.transform('500')).toBe('500.00');
  });

  it('keeps the sign of negative amounts', () => {
    expect(pipe.transform('-0.30')).toBe('-0.30');
    expect(pipe.transform('-10000.10')).toBe('-10,000.10');
  });

  it('shows the empty marker for missing values and non-numbers as-is', () => {
    expect(pipe.transform(null)).toBe(EMPTY_VALUE);
    expect(pipe.transform(undefined)).toBe(EMPTY_VALUE);
    expect(pipe.transform('')).toBe(EMPTY_VALUE);
    expect(pipe.transform('abc')).toBe('abc');
  });
});
