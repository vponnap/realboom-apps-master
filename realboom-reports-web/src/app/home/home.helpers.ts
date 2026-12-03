import { RouChartSpec, formatChartValue } from 'rou-shared-lib';
import { HOME_FORMATS } from './home.constants';

/** Translates a key with optional parameters (the screen passes `TranslateService.instant`). */
export type HomeTranslate = (key: string, params?: Record<string, unknown>) => string;

/** The counters the live-metrics call answers with (a count that is missing counts as zero). */
export interface HomeCounts {
  totalReportsGenerated?: number;
  totalReportsFailed?: number;
  xlsxGeneratedCount?: number;
  xlsxFailedCount?: number;
  csvGeneratedCount?: number;
  csvFailedCount?: number;
  pdfGeneratedCount?: number;
  pdfFailedCount?: number;
}

/** One headline figure, ready for `rou-kpi-card`. */
export interface HomeKpi {
  key: string;
  label: string;
  value: string;
  caption: string;
  icon: string;
  tone: 'plain' | 'bad';
}

function count(value: number | undefined): number {
  return Number.isFinite(value) ? (value as number) : 0;
}

/** The total and one card per format; a card reads as a warning while any report of it failed. */
export function homeKpis(counts: HomeCounts, t: HomeTranslate): HomeKpi[] {
  const rows = [
    { key: 'total', labelKey: 'reports.dashboard.cards.totalReports', icon: 'bi-files', generated: count(counts.totalReportsGenerated), failed: count(counts.totalReportsFailed) },
    ...HOME_FORMATS.map((format) => ({
      key: format.key, labelKey: format.labelKey, icon: format.icon,
      generated: count(counts[format.generatedField]), failed: count(counts[format.failedField]),
    })),
  ];
  return rows.map((row) => ({
    key: row.key, label: t(row.labelKey), value: formatChartValue(row.generated), icon: row.icon,
    caption: t('reports.dashboard.home.kpiCaption', { ok: row.generated - row.failed, failed: row.failed }),
    tone: row.failed > 0 ? 'bad' as const : 'plain' as const,
  }));
}

/** How the generated reports split over the formats, as a donut with the total in the middle; null when none were generated. */
export function formatShareSpec(counts: HomeCounts, t: HomeTranslate): RouChartSpec | null {
  const series = HOME_FORMATS.map((format) => count(counts[format.generatedField]));
  const total = series.reduce((sum, value) => sum + value, 0);
  if (total === 0) {
    return null;
  }
  return { type: 'donut', series, labels: HOME_FORMATS.map((format) => t(format.shortLabelKey)), centerLabel: t('reports.dashboard.cards.totalReports'), centerValue: formatChartValue(total) };
}

/** Delivered against failed per format as stacked bars; null when none were generated. */
export function outcomeSpec(counts: HomeCounts, t: HomeTranslate): RouChartSpec | null {
  const generated = HOME_FORMATS.map((format) => count(counts[format.generatedField]));
  if (generated.every((value) => value === 0)) {
    return null;
  }
  const failed = HOME_FORMATS.map((format) => count(counts[format.failedField]));
  return {
    type: 'bar', stacked: true, labels: HOME_FORMATS.map((format) => t(format.shortLabelKey)),
    series: [
      { name: t('reports.dashboard.home.ok'), data: generated.map((value, i) => Math.max(value - failed[i], 0)) },
      { name: t('reports.dashboard.home.failed'), data: failed },
    ],
  };
}
