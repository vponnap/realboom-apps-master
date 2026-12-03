import { BAR_FILL_RATIO, CHART_HEIGHT, CHART_PADDING, CHART_WIDTH, FALLBACK_STATUS_COLORS, STATUS_COLORS } from './dashboard.constants';
import { DashboardStatusSlice } from './dashboard.models';

export interface ChartGeometry {
  /** SVG `points` of the line. */
  line: string;
  /** SVG `points` of the filled area under the line. */
  area: string;
  dots: { x: number; y: number }[];
  bars: { x: number; y: number; width: number; height: number }[];
}

export type DeltaDirection = 'up' | 'down' | 'flat';

export interface FormattedDelta {
  direction: DeltaDirection;
  /** Absolute value, one decimal. */
  text: string;
}

function round(n: number): number {
  return Math.round(n * 100) / 100;
}

/** Positions of `values` inside the chart viewBox (y grows downwards; the baseline is at the bottom padding). */
export function buildChartGeometry(values: readonly number[]): ChartGeometry {
  const n = values.length;
  const max = Math.max(1, ...values);
  const innerW = CHART_WIDTH - 2 * CHART_PADDING;
  const innerH = CHART_HEIGHT - 2 * CHART_PADDING;
  const baseline = CHART_HEIGHT - CHART_PADDING;
  const yOf = (v: number): number => round(baseline - (Math.max(v, 0) / max) * innerH);

  const dots = values.map((v, i) => ({
    x: round(n === 1 ? CHART_WIDTH / 2 : CHART_PADDING + (i * innerW) / (n - 1)),
    y: yOf(v),
  }));
  const slot = n === 0 ? 0 : innerW / n;
  const barWidth = round(slot * BAR_FILL_RATIO);
  const bars = values.map((v, i) => {
    const y = yOf(v);
    return { x: round(CHART_PADDING + i * slot + (slot - barWidth) / 2), y, width: barWidth, height: round(baseline - y) };
  });
  const line = dots.map((d) => `${d.x},${d.y}`).join(' ');
  const area = n === 0 ? '' : `${dots[0].x},${baseline} ${line} ${dots[n - 1].x},${baseline}`;
  return { line, area, dots, bars };
}

export function statusColor(name: string, index: number): string {
  return STATUS_COLORS[name] ?? FALLBACK_STATUS_COLORS[index % FALLBACK_STATUS_COLORS.length];
}

/** `conic-gradient(...)` background for the status donut; empty when there is nothing to draw. */
export function donutGradient(slices: readonly DashboardStatusSlice[]): string {
  const total = slices.reduce((sum, s) => sum + Math.max(s.value, 0), 0);
  if (total <= 0) return '';
  let from = 0;
  const stops = slices.map((s, i) => {
    const to = from + (Math.max(s.value, 0) / total) * 100;
    const stop = `${statusColor(s.name, i)} ${round(from)}% ${round(to)}%`;
    from = to;
    return stop;
  });
  return `conic-gradient(${stops.join(', ')})`;
}

export function formatDelta(delta: number | null | undefined): FormattedDelta {
  const value = typeof delta === 'number' && Number.isFinite(delta) ? delta : 0;
  const direction: DeltaDirection = value > 0 ? 'up' : value < 0 ? 'down' : 'flat';
  return { direction, text: Math.abs(value).toFixed(1) };
}

/** Share of `value` in `total`, whole percent. */
export function sharePercent(value: number, total: number): number {
  return total > 0 ? Math.round((value / total) * 100) : 0;
}
