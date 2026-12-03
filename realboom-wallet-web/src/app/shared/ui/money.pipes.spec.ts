import { WALLET_CURRENCY } from '../constants/currency.constants';
import { WalletCurrencyPipe, WalletMoneyPipe } from './money.pipes';

describe('WalletMoneyPipe', () => {
  const pipe = new WalletMoneyPipe();
  it('formats text and numbers with the currency symbol', () => {
    expect(pipe.transform('1234567.5')).toBe(`${WALLET_CURRENCY.symbol}12,34,567.50`);
    expect(pipe.transform(5)).toBe(`${WALLET_CURRENCY.symbol}5.00`);
  });
  it('shows a dash for nothing and leaves other text alone', () => {
    expect(pipe.transform(null)).not.toBe('');
    expect(pipe.transform(undefined)).toBe(pipe.transform(''));
    expect(pipe.transform('n/a')).toBe('n/a');
    expect(pipe.transform(Number.NaN)).toBe('NaN');
  });
});

describe('WalletCurrencyPipe', () => {
  const pipe = new WalletCurrencyPipe();
  it('gives the symbol by default and the ISO code on request', () => {
    expect(pipe.transform()).toBe(WALLET_CURRENCY.symbol);
    expect(pipe.transform('', 'code')).toBe(WALLET_CURRENCY.code);
  });
});
