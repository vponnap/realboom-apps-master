import { RouBriefingNote, RouChartSpec, RouDecisionItem, formatChartValue } from 'rou-shared-lib';
import { BarItem } from '../shared/components/bar-chart/bar-chart';
import { AnalyticsSummary } from '../shared/models/models';
import { DASHBOARD_BRIEFING_NOTES, DASHBOARD_QUEUES } from './dashboard.constants';

/** Translates a key with optional parameters (the screen passes `TranslateService.instant`). */
export type DashboardTranslate = (key: string, params?: Record<string, unknown>) => string;

/** A money tile as the screen already builds it. */
export interface DashboardTile {
  labelKey: string;
  value: string;
  hintKey: string;
  hintParams?: Record<string, string | number>;
  icon: string;
}

/** One headline figure, ready for `rou-kpi-card`. */
export interface DashboardKpi {
  label: string;
  value: string;
  caption: string;
  icon: string;
  tone: 'plain' | 'pending' | 'bad';
}

/** A titled donut of the screen (one per queue group). */
export interface DashboardDonutCard {
  title: string;
  spec: RouChartSpec | null;
}

/** The money tiles as KPI cards; the refunds tile reads as a warning when anything was refunded. */
export function kpisFromTiles(tiles: readonly DashboardTile[], t: DashboardTranslate): DashboardKpi[] {
  return tiles.map((tile) => ({
    label: t(tile.labelKey), value: tile.value, caption: t(tile.hintKey, tile.hintParams), icon: tile.icon,
    tone: tile.labelKey.endsWith('tiles.refunds') && tile.value !== '0' ? 'pending' as const : 'plain' as const,
  }));
}

/** The totals as a ranking (horizontal bars) in the theme's colours; null when everything is zero. */
export function totalsSpec(bars: readonly BarItem[], seriesName: string): RouChartSpec | null {
  if (bars.every((bar) => !bar.value)) {
    return null;
  }
  return { type: 'bar', horizontal: true, series: [{ name: seriesName, data: bars.map((bar) => bar.value) }], labels: bars.map((bar) => bar.label) };
}

/** A donut of a group's segments with the total in the middle; null when the group is empty. */
export function donutSpec(segments: readonly { label: string; value: number }[], centerLabel: string): RouChartSpec | null {
  const total = segments.reduce((sum, segment) => sum + segment.value, 0);
  if (total === 0) {
    return null;
  }
  return { type: 'donut', series: segments.map((s) => s.value), labels: segments.map((s) => s.label), centerLabel, centerValue: formatChartValue(total) };
}

/** Splits cards into rows of at most `size`, so each row can fill its width. */
export function inRows<T>(items: readonly T[], size: number): T[][] {
  const rows: T[][] = [];
  for (let i = 0; i < items.length; i += size) {
    rows.push(items.slice(i, i + size));
  }
  return rows;
}

/** The moderation queues that hold something, one row each. */
export function queueDecisions(summary: AnalyticsSummary, t: DashboardTranslate): RouDecisionItem[] {
  return DASHBOARD_QUEUES
    .filter((queue) => (summary[queue.key] || 0) > 0)
    .map((queue) => ({
      id: queue.key, icon: queue.icon, title: t(`matrimonyOps.dashboard.home.queues.${queue.labelKey}`), tag: String(summary[queue.key]),
      tagTone: 'pending' as const, actionLabel: t('matrimonyOps.dashboard.home.review'), link: queue.link,
    }));
}

/** The banner: how many items wait for review, with the money figures as notes; "clear" when nothing waits. */
export function dashboardBriefing(
  summary: AnalyticsSummary, kpis: readonly DashboardKpi[], t: DashboardTranslate,
): { headline: string; emphasis: string; notes: RouBriefingNote[] } {
  const waiting = DASHBOARD_QUEUES.reduce((sum, queue) => sum + (summary[queue.key] || 0), 0);
  const notes = kpis.slice(0, DASHBOARD_BRIEFING_NOTES).map((kpi) => ({ icon: kpi.icon, text: `${kpi.label}: ${kpi.value}` }));
  return waiting === 0
    ? { headline: t('matrimonyOps.dashboard.home.briefing.clear'), emphasis: '', notes }
    : { headline: t('matrimonyOps.dashboard.home.briefing.headline'), emphasis: t('matrimonyOps.dashboard.home.briefing.need', { count: waiting }), notes };
}
