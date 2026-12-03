import { RouBriefingNote, RouChartSpec, RouDecisionItem, ROU_AMOUNT_FALLBACK_CURRENCY, formatChartValue, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { ADMIN_DASHBOARD_BRIEFING_NOTES, ADMIN_KPI_DEFINITIONS, ADMIN_PENDING_ICONS } from './dashboard.constants';
import type { DashboardLive, DashboardPending, DashboardToday, RideHourData, StatusSegment } from './dashboard';

/** Translates a key with optional parameters (the screen passes `TranslateService.instant`). */
export type DashboardTranslate = (key: string, params?: Record<string, unknown>) => string;

/** One headline figure, ready for `rou-kpi-card`. */
export interface DashboardKpiCard {
  key: string;
  label: string;
  value: string;
  caption: string;
  icon: string;
  link: string;
  tone: 'plain' | 'pending' | 'bad';
}

/** One row of the pending-approvals count by kind (`drivers`, `vendors`, `documents_resubmitted`). */
export interface DashboardPendingAction {
  label: string;
  key: string;
  link: string;
}

/** The headline figures of the day, in card order. */
export function dashboardKpiCards(live: DashboardLive, today: DashboardToday, pending: DashboardPending, t: DashboardTranslate): DashboardKpiCard[] {
  const number = (value: number | undefined): string => formatChartValue(value || 0);
  const values: Record<string, { value: string; params?: Record<string, unknown> }> = {
    activeDrivers: { value: number(live.active_drivers) },
    liveRides: { value: number(live.live_rides) },
    todayRevenue: {
      value: formatChartValue(rouAmountValue(today.revenue) ?? 0, 'currency', rouAmountCode(today.revenue, ROU_AMOUNT_FALLBACK_CURRENCY), true),
      params: { count: today.total_rides || 0 },
    },
    pendingApprovals: { value: number((pending.drivers || 0) + (pending.vendors || 0)), params: { drivers: pending.drivers || 0, vendors: pending.vendors || 0 } },
    todayRides: {
      value: number(today.total_rides),
      params: { fare: formatChartValue(rouAmountValue(today.avg_fare) ?? 0, 'currency', rouAmountCode(today.avg_fare, ROU_AMOUNT_FALLBACK_CURRENCY)) },
    },
    cancellations: { value: number(today.cancellations) },
    newUsers: { value: number(today.new_users) },
    newDrivers: { value: number(today.new_driver_signups) },
  };
  return ADMIN_KPI_DEFINITIONS.map((definition) => ({
    key: definition.key,
    label: t(`dashboard.kpis.${definition.key}.label`),
    value: values[definition.key].value,
    caption: t(`dashboard.kpis.${definition.key}.sub`, values[definition.key].params),
    icon: definition.icon,
    link: definition.link,
    // a queue only draws attention while it has something in it
    tone: definition.tone !== 'plain' && values[definition.key].value === '0' ? 'plain' : definition.tone,
  }));
}

/** Rides per hour as a column chart; null when the API sent no hourly data. */
export function rideHourSpec(rows: readonly RideHourData[], seriesName: string): RouChartSpec | null {
  if (rows.length === 0) {
    return null;
  }
  return { type: 'bar', series: [{ name: seriesName, data: rows.map((row) => row.rides) }], labels: rows.map((row) => row.name) };
}

/** Where the rides ended up as a donut in the theme's colours; null when there are no rides. */
export function statusSpec(rows: readonly StatusSegment[], t: DashboardTranslate): RouChartSpec | null {
  const total = rows.reduce((sum, row) => sum + row.value, 0);
  if (total === 0) {
    return null;
  }
  return {
    type: 'donut', series: rows.map((row) => row.value), labels: rows.map((row) => t(row.name)),
    centerLabel: t('dashboard.charts.statusBreakdown.total'), centerValue: formatChartValue(total),
  };
}

/** The approval queues that hold something, one row each for the "needs your decision" list. */
export function pendingDecisions(pending: DashboardPending, actions: readonly DashboardPendingAction[], t: DashboardTranslate): RouDecisionItem[] {
  const counts = pending as unknown as Record<string, number | undefined>;
  return actions
    .filter((action) => (counts[action.key] || 0) > 0)
    .map((action) => ({
      id: action.key, icon: ADMIN_PENDING_ICONS[action.key] ?? 'bi-hourglass-split', title: t(action.label), tag: String(counts[action.key]),
      tagTone: 'pending' as const, actionLabel: t('adminDashboard.review'), link: action.link,
    }));
}

/** The banner: how many approvals wait, with the live driver and ride counts as notes; "under control" when nothing waits. */
export function dashboardBriefing(
  pending: DashboardPending, live: DashboardLive, t: DashboardTranslate,
): { headline: string; emphasis: string; notes: RouBriefingNote[] } {
  const waiting = (pending.drivers || 0) + (pending.vendors || 0) + (pending.documents_resubmitted || 0);
  const notes: RouBriefingNote[] = [
    { icon: 'bi-car-front-fill', text: t('adminDashboard.briefing.drivers', { count: live.active_drivers || 0 }), link: '/drivers' },
    { icon: 'bi-activity', text: t('adminDashboard.briefing.rides', { count: live.live_rides || 0 }), link: '/rides' },
  ].slice(0, ADMIN_DASHBOARD_BRIEFING_NOTES);
  return waiting === 0
    ? { headline: t('adminDashboard.briefing.clear'), emphasis: '', notes }
    : { headline: t('adminDashboard.briefing.headline'), emphasis: t('adminDashboard.briefing.need', { count: waiting }), notes };
}
