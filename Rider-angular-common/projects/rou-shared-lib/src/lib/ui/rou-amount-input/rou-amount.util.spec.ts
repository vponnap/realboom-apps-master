import {
  rouAmountCode,
  rouAmountOrNull,
  rouAmountValue,
  rouToAmount,
  rouCurrencyDecimals,
  rouCurrencySymbol,
  rouEditableAmount,
  rouFormatAmount,
  rouNormalizeCurrency,
  rouParseAmount,
  rouRoundAmount,
  rouSanitizeAmountTyping,
} from './rou-amount.util';

describe('rou amount helpers', () => {
  it('reads a currency code as three upper-case letters, or nothing', () => {
    expect(rouNormalizeCurrency(' inr ')).toBe('INR');
    expect(rouNormalizeCurrency('RUPEES')).toBe('');
    expect(rouNormalizeCurrency(null)).toBe('');
  });

  it('knows each currency\'s decimal places and falls back to two', () => {
    expect(rouCurrencyDecimals('INR')).toBe(2);
    expect(rouCurrencyDecimals('USD')).toBe(2);
    expect(rouCurrencyDecimals('JPY')).toBe(0);
    expect(rouCurrencyDecimals('KWD')).toBe(3);
    expect(rouCurrencyDecimals('')).toBe(2);
    expect(rouCurrencyDecimals('ZZZ')).toBe(2);
  });

  it('gives the currency symbol, or the code when there is none', () => {
    expect(rouCurrencySymbol('INR', 'en-IN')).toBe('₹');
    expect(rouCurrencySymbol('USD', 'en-US')).toBe('$');
    expect(rouCurrencySymbol('', 'en')).toBe('');
  });

  it('rounds half up in whole minor units', () => {
    expect(rouRoundAmount(1.005, 2)).toBe(1.01);
    expect(rouRoundAmount(2.5, 0)).toBe(3);
    expect(rouRoundAmount(-1.005, 2)).toBe(-1.01);
    expect(rouRoundAmount(10.12349, 3)).toBe(10.123);
  });

  it('reads typed or pasted text, with grouping and either decimal mark', () => {
    expect(rouParseAmount('1,00,000.50')).toBe(100000.5);
    expect(rouParseAmount('1.234,56')).toBe(1234.56);
    expect(rouParseAmount('1 234.5')).toBe(1234.5);
    expect(rouParseAmount('12,5')).toBe(12.5);
    expect(rouParseAmount('12,500')).toBe(12.5);
    expect(rouParseAmount('1,234,567')).toBe(1234567);
    expect(rouParseAmount('.5')).toBe(0.5);
    expect(rouParseAmount('-7')).toBe(-7);
    expect(rouParseAmount('')).toBeNull();
    expect(rouParseAmount('   ')).toBeNull();
    expect(rouParseAmount('12abc')).toBeNaN();
  });

  it('keeps only digits and one decimal point, cut to the currency\'s decimals while typing', () => {
    expect(rouSanitizeAmountTyping('12a3.4567', 2)).toBe('123.45');
    expect(rouSanitizeAmountTyping('1.2.3', 2)).toBe('1.23');
    expect(rouSanitizeAmountTyping('99.5', 0)).toBe('99');
    expect(rouSanitizeAmountTyping('10,75', 2)).toBe('10.75');
    expect(rouSanitizeAmountTyping('-5', 2)).toBe('5');
    expect(rouSanitizeAmountTyping('-5', 2, true)).toBe('-5');
  });

  it('formats with grouping and exactly the currency\'s decimal places', () => {
    expect(rouFormatAmount(100000, 'INR', 'en-IN')).toBe('1,00,000.00');
    expect(rouFormatAmount(1234.5, 'USD', 'en-US')).toBe('1,234.50');
    expect(rouFormatAmount(1234.5, 'JPY', 'en-US')).toBe('1,235');
    expect(rouFormatAmount(1.2, 'KWD', 'en-US')).toBe('1.200');
    expect(rouFormatAmount(5, 'INR', 'en-IN', 3)).toBe('5.000');
    expect(rouFormatAmount(null, 'INR', 'en-IN')).toBe('');
    expect(rouFormatAmount(Number.NaN, 'INR', 'en-IN')).toBe('');
  });

  it('shows the plain number to edit, with the currency\'s decimals', () => {
    expect(rouEditableAmount(1500, 2)).toBe('1500.00');
    expect(rouEditableAmount(1500.456, 2)).toBe('1500.46');
    expect(rouEditableAmount(null, 2)).toBe('');
  });

  it('reads an amount value from the object, a legacy number or legacy text', () => {
    expect(rouAmountValue({ code: 'INR', value: 150 })).toBe(150);
    expect(rouAmountValue(42.5)).toBe(42.5);
    expect(rouAmountValue('10.00')).toBe(10);
    expect(rouAmountValue({ code: 'INR', value: null })).toBeNull();
    expect(rouAmountValue('')).toBeNull();
    expect(rouAmountValue('abc')).toBeNull();
    expect(rouAmountValue(null)).toBeNull();
    expect(rouAmountValue(undefined)).toBeNull();
    expect(rouAmountValue(Number.NaN)).toBeNull();
  });

  it('takes the own currency of an amount, else the fallback', () => {
    expect(rouAmountCode({ code: 'usd', value: 1 }, 'INR')).toBe('USD');
    expect(rouAmountCode({ code: '', value: 1 }, 'inr')).toBe('INR');
    expect(rouAmountCode(5, 'AED')).toBe('AED');
    expect(rouAmountCode(5)).toBe('');
  });

  it('normalises any shape into { code, value } or null', () => {
    expect(rouToAmount({ code: 'INR', value: 150 })).toEqual({ code: 'INR', value: 150 });
    expect(rouToAmount('10.00', 'INR')).toEqual({ code: 'INR', value: 10 });
    expect(rouToAmount(7, 'jpy')).toEqual({ code: 'JPY', value: 7 });
    expect(rouToAmount({ code: 'INR', value: null }, 'INR')).toBeNull();
    expect(rouToAmount(null, 'INR')).toBeNull();
  });

  it('builds a request amount only when there is a value', () => {
    expect(rouAmountOrNull(99.5, 'inr')).toEqual({ code: 'INR', value: 99.5 });
    expect(rouAmountOrNull(null, 'INR')).toBeNull();
    expect(rouAmountOrNull(undefined, 'INR')).toBeNull();
    expect(rouAmountOrNull(Number.NaN, 'INR')).toBeNull();
  });
});
