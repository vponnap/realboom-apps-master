import { RouAmount } from 'rou-shared-lib';
import { sumAmounts } from '../shared/wallet-amount.util';
import { WALLET_REPORT_DEFAULT_DAYS } from '../shared/wallet.constants';
import { DateRange, SettlementCell } from '../shared/wallet.models';

/** Inter-app settlement as a grid: rows = source (lot) apps, columns = consuming apps, exact totals as `{ code, value }`. */
export interface SettlementMatrix {
  sources: string[];
  consumers: string[];
  /** `cells[source][consumer]` = the amount, null where nothing moved. */
  cells: Record<string, Record<string, RouAmount | null>>;
  rowTotals: Record<string, RouAmount>;
  columnTotals: Record<string, RouAmount>;
  grandTotal: RouAmount;
}

export function buildSettlementMatrix(list: readonly SettlementCell[]): SettlementMatrix {
  const sources = [...new Set(list.map((c) => c.sourceAppCode))].sort();
  const consumers = [...new Set(list.map((c) => c.consumingAppCode))].sort();
  const cells: Record<string, Record<string, RouAmount | null>> = {};
  for (const s of sources) cells[s] = Object.fromEntries(consumers.map((c): [string, RouAmount | null] => [c, null]));
  for (const c of list) {
    const current = cells[c.sourceAppCode][c.consumingAppCode];
    cells[c.sourceAppCode][c.consumingAppCode] = sumAmounts(current ? [current, c.amount] : [c.amount]);
  }
  const rowTotals = Object.fromEntries(sources.map((s) => [s, sumAmounts(consumers.map((c) => cells[s][c]))]));
  const columnTotals = Object.fromEntries(consumers.map((c) => [c, sumAmounts(sources.map((s) => cells[s][c]))]));
  return { sources, consumers, cells, rowTotals, columnTotals, grandTotal: sumAmounts(list.map((c) => c.amount)) };
}

/** Last 30 days up to `today` (UTC dates). */
export function defaultReportRange(today: Date): DateRange {
  const to = today.toISOString().slice(0, 10);
  const fromDate = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate() - (WALLET_REPORT_DEFAULT_DAYS - 1)));
  return { from: fromDate.toISOString().slice(0, 10), to };
}
