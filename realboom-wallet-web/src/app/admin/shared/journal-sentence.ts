import { JournalView } from './wallet.models';
import { formatMoney } from '../../shared/utils/money.util';

/** How many characters of a user id are shown in a sentence (the full id is on the journal itself). */
const SHORT_ID_LENGTH = 8;

/** The i18n key of the sentence for each journal type; a type without one falls back to the generic sentence. */
const SENTENCE_KEYS: Readonly<Record<string, string>> = {
  AGENT_LOAD: 'adminWallet.journal.sentence.AGENT_LOAD',
  ADMIN_GRANT: 'adminWallet.journal.sentence.ADMIN_GRANT',
  PURCHASE: 'adminWallet.journal.sentence.PURCHASE',
  CONSUME: 'adminWallet.journal.sentence.CONSUME',
  HOLD: 'adminWallet.journal.sentence.HOLD',
  HOLD_CAPTURE: 'adminWallet.journal.sentence.HOLD_CAPTURE',
  HOLD_RELEASE: 'adminWallet.journal.sentence.HOLD_RELEASE',
  REFUND: 'adminWallet.journal.sentence.REFUND',
  AGENT_FLOAT_TOPUP: 'adminWallet.journal.sentence.AGENT_FLOAT_TOPUP',
  AGENT_COMMISSION: 'adminWallet.journal.sentence.AGENT_COMMISSION',
  ADJUSTMENT: 'adminWallet.journal.sentence.ADJUSTMENT',
  REVERSAL: 'adminWallet.journal.sentence.REVERSAL',
  OFFLINE_COLLECTION: 'adminWallet.journal.sentence.OFFLINE_COLLECTION',
  OFFLINE_SETTLEMENT: 'adminWallet.journal.sentence.OFFLINE_SETTLEMENT',
  MEMBER_TRANSFER: 'adminWallet.journal.sentence.MEMBER_TRANSFER',
  WRITE_OFF: 'adminWallet.journal.sentence.WRITE_OFF',
  RIDE_SETTLEMENT: 'adminWallet.journal.sentence.RIDE_SETTLEMENT',
};

const GENERIC_KEY = 'adminWallet.journal.sentence.generic';

function shortId(id: string | null | undefined): string {
  return id ? id.slice(0, SHORT_ID_LENGTH) : '—';
}

/**
 * One plain sentence saying what a posting did ("An admin granted 250.00 MATRIMONY credits to f52a2897"), so an
 * operational user does not have to read debits and credits to understand a journal. Pure: the sentence itself is
 * translated by the caller from the returned key and parameters.
 */
export function journalSentence(
  j: Pick<JournalView, 'journalType' | 'totalAmount' | 'appCode' | 'subjectUserId' | 'initiatedByUserId'>,
): { key: string; params: Record<string, string> } {
  return {
    key: SENTENCE_KEYS[j.journalType] ?? GENERIC_KEY,
    params: {
      amount: formatMoney(j.totalAmount, false),
      app: j.appCode,
      who: shortId(j.subjectUserId),
      by: shortId(j.initiatedByUserId),
      type: j.journalType,
    },
  };
}
