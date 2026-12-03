import { RouAmount, RouAmountLike, RouBriefingNote, RouChartSpec, formatChartValue, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { OverviewAppRow, WalletOverview } from '../admin/shared/wallet.models';
import { walletPath } from '../core/utils/wallet-host';
import { WALLET_CURRENCY } from '../shared/constants/currency.constants';
import { WALLET_HOME_KPIS } from './wallet-home.constants';

/** Translates a key with optional parameters (the screen passes `TranslateService.instant`). */
export type WalletHomeTranslate = (key: string, params?: Record<string, unknown>) => string;

/** One headline figure, ready for `rou-kpi-card`. */
export interface WalletHomeKpi {
  label: string;
  value: string;
  icon: string;
}

/** An amount from the service (`{ code, value }`, or a legacy decimal string) as a number for drawing; unreadable counts as zero. */
export function amountOf(value: RouAmountLike): number {
  return rouAmountValue(value) ?? 0;
}

function compactMoney(value: RouAmountLike): string {
  return formatChartValue(amountOf(value), 'currency', rouAmountCode(value, WALLET_CURRENCY.code), true);
}

/** The platform figures of the overview as KPI cards: compact amounts and plain counts. */
export function overviewKpis(overview: WalletOverview, t: WalletHomeTranslate): WalletHomeKpi[] {
  return WALLET_HOME_KPIS.map((kpi) => ({
    label: t(kpi.labelKey), icon: kpi.icon,
    value: kpi.kind === 'amount' ? compactMoney(overview[kpi.field] as RouAmount | null) : formatChartValue(overview[kpi.field] as number),
  }));
}

/** Who the platform owes: customers, agent float and agent earnings as a donut with the total in the middle; null when it owes nothing. */
export function liabilitySpec(overview: WalletOverview, t: WalletHomeTranslate): RouChartSpec | null {
  const parts = [amountOf(overview.customerOutstanding), amountOf(overview.agentFloatOutstanding), amountOf(overview.agentEarningsOwed)];
  if (parts.every((part) => part === 0)) {
    return null;
  }
  return {
    type: 'donut', series: parts, format: 'currency', currency: WALLET_CURRENCY.code,
    labels: [t('walletHome.kpis.customerOutstanding'), t('walletHome.kpis.agentFloat'), t('walletHome.kpis.agentEarnings')],
    centerLabel: t('walletHome.kpis.totalLiability'), centerValue: compactMoney(overview.totalLiability),
  };
}

/** Credits issued and consumed per app as grouped bars; null when no app has any. */
export function perAppSpec(rows: readonly OverviewAppRow[], t: WalletHomeTranslate): RouChartSpec | null {
  const issued = rows.map((row) => amountOf(row.issued));
  const consumed = rows.map((row) => amountOf(row.consumed));
  if ([...issued, ...consumed].every((value) => value === 0)) {
    return null;
  }
  return {
    type: 'bar', format: 'currency', currency: WALLET_CURRENCY.code, labels: rows.map((row) => row.appCode),
    series: [{ name: t('walletHome.charts.issued'), data: issued }, { name: t('walletHome.charts.consumed'), data: consumed }],
  };
}

/** The banner: the total owed as its emphasis, with the customer and agent counts and the last reconciliation as notes. */
export function walletBriefing(
  overview: WalletOverview, canOpenReconciliation: boolean, t: WalletHomeTranslate,
): { headline: string; emphasis: string; notes: RouBriefingNote[] } {
  const notes: RouBriefingNote[] = [
    { icon: 'bi-people-fill', text: t('walletHome.briefing.customers', { count: overview.customerCount }) },
    { icon: 'bi-person-badge-fill', text: t('walletHome.briefing.agents', { count: overview.agentCount }) },
  ];
  const run = overview.lastReconciliation;
  if (run) {
    notes.push({
      icon: run.mismatchCount > 0 ? 'bi-exclamation-triangle' : 'bi-check2-circle',
      text: t(run.mismatchCount > 0 ? 'walletHome.briefing.mismatches' : 'walletHome.briefing.reconciled', { count: run.mismatchCount }),
      ...(canOpenReconciliation ? { link: walletPath('/admin/reconciliation') } : {}),
    });
  }
  return { headline: t('walletHome.briefing.headline'), emphasis: compactMoney(overview.totalLiability), notes };
}
