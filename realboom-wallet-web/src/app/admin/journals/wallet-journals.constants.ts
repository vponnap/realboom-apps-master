import { JournalFilter } from '../shared/wallet.models';

/** Route parameter of the journal detail. */
export const JOURNAL_ID_PARAM = 'journalId';

/** A fresh, empty journal filter. */
export function emptyJournalFilter(): JournalFilter {
  return { type: '', app: '', user: '', agent: '', status: '', from: '', to: '' };
}
