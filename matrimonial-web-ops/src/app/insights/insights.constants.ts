import { RouCommonTableColumn } from 'rou-shared-lib';

import { EMPTY_CELL } from '../shared/constants/table-cell.constants';
import {
  AnalyticsDemographicBucket,
  AnalyticsFunnelStage,
  AnalyticsInterval,
  AnalyticsRevenueBreakdown,
} from '../shared/models/models';
import { cellAmount, cellPercent } from '../shared/utils/table-cells';

export type InsightsTabId = 'trends' | 'journey' | 'revenue' | 'members';

/** A column whose heading is a translation key, resolved when the table is rendered. */
export type InsightsKeyedColumn<T extends object> = Omit<RouCommonTableColumn<T>, 'label'> & { labelKey: string };

/** Looks up a translation; the components pass `TranslateService.instant` bound to the service. */
export type InsightsTranslator = (key: string, params?: Record<string, unknown>) => string;

export const INSIGHTS_I18N = 'matrimonyOps.insights.';

export interface InsightsPresetRange {
  /** Translation key of the button label. */
  labelKey: string;
  days: number;
  /** Daily buckets stop being readable past a couple of months. */
  interval: AnalyticsInterval;
}

/** Privilege codes (privilege.json) of each analytics endpoint backing the insights panels. */
export const INSIGHTS_PRIVILEGES = {
  timeSeries: 'MATRIMONY_ANALYTICS_TIMESERIES_READ',
  funnel: 'MATRIMONY_ANALYTICS_FUNNEL_READ',
  opsPerformance: 'MATRIMONY_ANALYTICS_OPS_PERFORMANCE_READ',
  revenue: 'MATRIMONY_ANALYTICS_REVENUE_READ',
  demographics: 'MATRIMONY_ANALYTICS_DEMOGRAPHICS_READ',
} as const;

export interface InsightsTab {
  id: InsightsTabId;
  labelKey: string;
  icon: string;
  /** The tab shows when the user holds any one of these. */
  privileges: readonly string[];
}

export const INSIGHTS_TABS: InsightsTab[] = [
  { id: 'trends', labelKey: 'matrimonyOps.insights.tabs.trends', icon: 'bi-graph-up', privileges: [INSIGHTS_PRIVILEGES.timeSeries] },
  {
    id: 'journey',
    labelKey: 'matrimonyOps.insights.tabs.journey',
    icon: 'bi-diagram-3',
    privileges: [INSIGHTS_PRIVILEGES.funnel, INSIGHTS_PRIVILEGES.opsPerformance],
  },
  { id: 'revenue', labelKey: 'matrimonyOps.insights.tabs.revenue', icon: 'bi-cash-coin', privileges: [INSIGHTS_PRIVILEGES.revenue] },
  { id: 'members', labelKey: 'matrimonyOps.insights.tabs.members', icon: 'bi-people', privileges: [INSIGHTS_PRIVILEGES.demographics] },
];

export const INSIGHTS_PRESETS: InsightsPresetRange[] = [
  { labelKey: 'matrimonyOps.insights.presets.d7', days: 7, interval: 'DAY' },
  { labelKey: 'matrimonyOps.insights.presets.d30', days: 30, interval: 'DAY' },
  { labelKey: 'matrimonyOps.insights.presets.d90', days: 90, interval: 'WEEK' },
  { labelKey: 'matrimonyOps.insights.presets.m12', days: 365, interval: 'MONTH' },
];

/** Index into INSIGHTS_PRESETS of the range shown on first load. */
export const INSIGHTS_DEFAULT_PRESET_INDEX = 1;

/** Translation keys for the time-series names; an unknown series key falls back to the raw key. */
export const INSIGHTS_SERIES_LABEL_KEYS: Record<string, string> = {
  signups: 'matrimonyOps.insights.series.signups',
  profilesCreated: 'matrimonyOps.insights.series.profilesCreated',
  profilesApproved: 'matrimonyOps.insights.series.profilesApproved',
  profilesRejected: 'matrimonyOps.insights.series.profilesRejected',
  interestsSent: 'matrimonyOps.insights.series.interestsSent',
  mutualMatches: 'matrimonyOps.insights.series.mutualMatches',
  messagesSent: 'matrimonyOps.insights.series.messagesSent',
  reportsRaised: 'matrimonyOps.insights.series.reportsRaised',
  revenueGross: 'matrimonyOps.insights.series.revenueGross',
  refunds: 'matrimonyOps.insights.series.refunds',
  paymentsFailed: 'matrimonyOps.insights.series.paymentsFailed',
};

/** Age bands sort by volume from the API; a demographic axis has to run in age order. */
export const INSIGHTS_AGE_BAND_ORDER = ['Under 21', '21-25', '26-30', '31-35', '36-40', '41-50', '50+', 'UNKNOWN'];

export const INSIGHTS_DEFAULT_CURRENCY = 'INR';
export const INSIGHTS_MAX_REVIEWERS = 10;
export const INSIGHTS_MAX_MOTHER_TONGUES = 8;

// ---------------------------------------------------------------- table helpers

/** Share of members lost between this stage and the one before it, rounded to one decimal. */
export function funnelDropOff(stage: AnalyticsFunnelStage | undefined): number | null {
  if (!stage || stage.conversionFromPrevious === null) return null;
  return Math.round((100 - stage.conversionFromPrevious) * 10) / 10;
}

/** "3h 20m" reads faster than "200 minutes" when scanning a queue table. */
export function formatMinutes(minutes: number | null | undefined, t: InsightsTranslator): string {
  if (minutes === null || minutes === undefined) return EMPTY_CELL;
  if (minutes < 60) return t(`${INSIGHTS_I18N}time.minutes`, { m: minutes });
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return t(`${INSIGHTS_I18N}time.hoursMinutes`, { h: hours, m: minutes % 60 });
  const days = Math.floor(hours / 24);
  return t(`${INSIGHTS_I18N}time.daysHours`, { d: days, h: hours % 24 });
}

/** Men per woman in a bucket - the balance column that decides whether matching can work there. */
export function genderSkew(bucket: AnalyticsDemographicBucket, t: InsightsTranslator): string {
  if (bucket.male === 0 && bucket.female === 0) return EMPTY_CELL;
  if (bucket.female === 0) return t(`${INSIGHTS_I18N}skew.menNoWomen`, { men: bucket.male });
  return t(`${INSIGHTS_I18N}skew.menPerWoman`, { ratio: (bucket.male / bucket.female).toFixed(1) });
}

// ---------------------------------------------------------------- table columns

export const FUNNEL_STAGE_COLUMNS: InsightsKeyedColumn<AnalyticsFunnelStage>[] = [
  { key: 'label', labelKey: `${INSIGHTS_I18N}funnel.columns.stage` },
  { key: 'count', labelKey: `${INSIGHTS_I18N}funnel.columns.members` },
  { key: 'conversionFromPrevious', labelKey: `${INSIGHTS_I18N}funnel.columns.fromPrevious`, render: (stage) => cellPercent(stage.conversionFromPrevious) },
  { key: 'conversionFromPrevious', labelKey: `${INSIGHTS_I18N}funnel.columns.dropOff`, render: (stage) => cellPercent(funnelDropOff(stage)) },
  { key: 'conversionFromStart', labelKey: `${INSIGHTS_I18N}funnel.columns.fromSignup`, render: (stage) => cellPercent(stage.conversionFromStart) },
];

/** Money columns: each amount carries its own currency; `currency` (the response's) is the fallback for a legacy bare number. */
export function buildGatewayHealthColumns(currency: string): InsightsKeyedColumn<AnalyticsRevenueBreakdown>[] {
  const k = `${INSIGHTS_I18N}gateway.columns.`;
  return [
    { key: 'key', labelKey: `${k}gateway` },
    { key: 'gross', labelKey: `${k}gross`, render: (row) => cellAmount(row.gross, currency) },
    { key: 'refunded', labelKey: `${k}refunded`, render: (row) => cellAmount(row.refunded, currency) },
    { key: 'net', labelKey: `${k}net`, render: (row) => cellAmount(row.net, currency) },
    { key: 'succeeded', labelKey: `${k}succeeded` },
    { key: 'failed', labelKey: `${k}failed` },
    { key: 'successRate', labelKey: `${k}successRate`, render: (row) => cellPercent(row.successRate) },
  ];
}

/** Resolves the heading keys of a column set into display labels. */
export function translateColumns<T extends object>(columns: InsightsKeyedColumn<T>[], t: InsightsTranslator): RouCommonTableColumn<T>[] {
  return columns.map(({ labelKey, ...rest }) => ({ ...rest, label: t(labelKey) }));
}

export const GATEWAY_HEALTH_EMPTY_KEY = `${INSIGHTS_I18N}gateway.empty`;

/** The balance cell is a sentence, so the columns are built with the translator in hand. */
export function buildStateBalanceColumns(t: InsightsTranslator): InsightsKeyedColumn<AnalyticsDemographicBucket>[] {
  const k = `${INSIGHTS_I18N}state.columns.`;
  return [
    { key: 'key', labelKey: `${k}state` },
    { key: 'total', labelKey: `${k}profiles` },
    { key: 'male', labelKey: `${k}men` },
    { key: 'female', labelKey: `${k}women` },
    { key: 'key', labelKey: `${k}balance`, render: (row) => genderSkew(row, t) },
  ];
}

export const STATE_BALANCE_EMPTY_KEY = `${INSIGHTS_I18N}state.empty`;
