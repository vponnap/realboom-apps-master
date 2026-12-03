import { journalSentence } from './journal-sentence';

describe('journalSentence', () => {
  const base = { totalAmount: { code: 'INR', value: 250 }, appCode: 'MATRIMONY', subjectUserId: 'f52a2897-26db-4eaf', initiatedByUserId: 'admin-0001-xyz' };

  it('names the type, the amount, the app and shortened people', () => {
    const s = journalSentence({ ...base, journalType: 'ADMIN_GRANT' });

    expect(s.key).toBe('adminWallet.journal.sentence.ADMIN_GRANT');
    expect(s.params).toEqual(expect.objectContaining({ amount: '250.00', app: 'MATRIMONY', who: 'f52a2897', by: 'admin-00' }));
  });

  it('has a sentence for every journal type the wallet posts', () => {
    for (const type of ['AGENT_LOAD', 'ADMIN_GRANT', 'PURCHASE', 'CONSUME', 'HOLD', 'HOLD_CAPTURE', 'HOLD_RELEASE', 'REFUND',
      'AGENT_FLOAT_TOPUP', 'AGENT_COMMISSION', 'ADJUSTMENT', 'REVERSAL', 'OFFLINE_COLLECTION', 'OFFLINE_SETTLEMENT', 'MEMBER_TRANSFER', 'WRITE_OFF', 'RIDE_SETTLEMENT'] as const) {
      expect(journalSentence({ ...base, journalType: type }).key, type).toBe(`adminWallet.journal.sentence.${type}`);
    }
  });

  it('copes with a posting that has no subject', () => {
    expect(journalSentence({ ...base, subjectUserId: null, journalType: 'REVERSAL' }).params['who']).toBe('—');
  });
});

describe('journalSentence amounts', () => {
  const base = { appCode: 'MATRIMONY', subjectUserId: null, initiatedByUserId: 'admin-0001-xyz', journalType: 'ADMIN_GRANT' as const };

  it('groups a { code, value } amount without a currency symbol', () => {
    expect(journalSentence({ ...base, totalAmount: { code: 'INR', value: 125000.5 } }).params['amount']).toBe('1,25,000.50');
  });

  it('still shows a legacy decimal-string amount', () => {
    const legacy = '99.5' as unknown as { code: string; value: number };
    expect(journalSentence({ ...base, totalAmount: legacy }).params['amount']).toBe('99.50');
  });
});
