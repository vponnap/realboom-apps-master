import { DepartmentHead } from '../shared/wallet.models';

/** One department head on the funding screen: whether they are picked, the amount typed, and how the grant went. */
export interface FundingRow {
  head: DepartmentHead;
  selected: boolean;
  amount: string;
  status: 'idle' | 'sending' | 'done' | 'failed';
  error: string;
}
