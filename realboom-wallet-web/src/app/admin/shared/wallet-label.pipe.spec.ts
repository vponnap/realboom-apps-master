import { WALLET_LABEL_MAPS } from './wallet.constants';
import { WalletLabelPipe, WalletTonePipe, walletLabelKey } from './wallet-label.pipe';

describe('walletLabelKey', () => {
  it('maps a known code to its translation key', () => {
    const [code, key] = Object.entries(WALLET_LABEL_MAPS.journalType)[0];
    expect(walletLabelKey('journalType', code)).toBe(key);
  });
  it('passes an unknown code through so it is shown as received', () => expect(walletLabelKey('journalType', 'MYSTERY')).toBe('MYSTERY'));
  it('is empty for no code', () => {
    expect(walletLabelKey('journalType', null)).toBe('');
    expect(walletLabelKey('journalType', undefined)).toBe('');
    expect(walletLabelKey('journalType', '')).toBe('');
  });
  it('does not resolve inherited object properties as codes', () => expect(walletLabelKey('journalType', 'toString')).toBe('toString'));
});

describe('WalletLabelPipe', () => {
  it('delegates to walletLabelKey', () => expect(new WalletLabelPipe().transform('X', 'direction')).toBe('X'));
});

describe('WalletTonePipe', () => {
  const tones = { OK: 'success', BAD: 'danger' } as const;
  it('looks the tone up and defaults to neutral', () => {
    const pipe = new WalletTonePipe();
    expect(pipe.transform('OK', tones)).toBe('success');
    expect(pipe.transform('BAD', tones)).toBe('danger');
    expect(pipe.transform('???', tones)).toBe('neutral');
    expect(pipe.transform(null, tones)).toBe('neutral');
  });
});
