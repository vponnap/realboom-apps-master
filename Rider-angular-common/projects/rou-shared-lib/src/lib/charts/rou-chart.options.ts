import type { ApexOptions } from 'apexcharts';

/** The kinds of chart the dashboards use. */
export type RouChartType = 'area' | 'line' | 'bar' | 'donut' | 'radialBar';

/** How a number is written on an axis, a tooltip or in the middle of a donut. */
export type RouChartFormat = 'number' | 'currency' | 'percent';

/** One named series of a line, area or bar chart. */
export interface RouChartSeries {
  name: string;
  data: number[];
}

/**
 * What one chart shows. For `donut` and `radialBar` the series is a plain list of numbers with one label each; for the others it is
 * a list of named series over the categories in `labels`.
 */
export interface RouChartSpec {
  type: RouChartType;
  series: number[] | RouChartSeries[];
  labels?: string[];
  height?: number;
  format?: RouChartFormat;
  /** ISO currency code for `format: 'currency'`. */
  currency?: string;
  stacked?: boolean;
  /** Bars lie down (a ranking) instead of standing up. */
  horizontal?: boolean;
  /** A donut's centre: the caption and the figure (for example "Total" and "128"). */
  centerLabel?: string;
  centerValue?: string;
  /** A bare line with no axes, grid or tooltip chrome: the trend line inside a KPI card. */
  sparkline?: boolean;
}

/** The colours and font a chart takes from the page's theme. */
export interface RouChartPalette {
  colors: string[];
  text: string;
  muted: string;
  grid: string;
  dark: boolean;
  fontFamily: string;
}

export const ROU_CHART_DEFAULT_HEIGHT = 280;
export const ROU_CHART_SPARKLINE_HEIGHT = 48;

const FALLBACK = { primary: '#0B6E4F', secondary: '#D4A017', success: '#2F7343', danger: '#B3261E', warning: '#E8A33D', info: '#3F6FA8', text: '#5a6a7e', grid: '#e5e7eb' };

/** Parses #rgb, #rrggbb or rgb()/rgba() into [r, g, b]; null for anything else (for example an unresolved color-mix). */
export function parseColor(value: string): [number, number, number] | null {
  const text = value.trim().toLowerCase();
  const hex = /^#([0-9a-f]{3}|[0-9a-f]{6})$/.exec(text);
  if (hex) {
    const h = hex[1].length === 3 ? hex[1].split('').map((c) => c + c).join('') : hex[1];
    return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16)];
  }
  const rgb = /^rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)/.exec(text);
  return rgb ? [Number(rgb[1]), Number(rgb[2]), Number(rgb[3])] : null;
}

/** The colour lightened towards white by {@code amount} (0..1); the input is returned unchanged when it cannot be parsed. */
export function tint(color: string, amount: number): string {
  const rgb = parseColor(color);
  if (!rgb) {
    return color;
  }
  const [r, g, b] = rgb.map((c) => Math.round(c + (255 - c) * amount));
  return `#${[r, g, b].map((c) => c.toString(16).padStart(2, '0')).join('')}`;
}

function read(style: CSSStyleDeclaration, name: string, fallback: string): string {
  const value = style.getPropertyValue(name).trim();
  return value && parseColor(value) ? value : fallback;
}

/**
 * The chart palette of the page as it is now: the theme's primary and secondary colours lead, then lighter tints of them and the
 * status colours, so every theme gets charts in its own colours. Read again whenever the theme or its mode changes.
 */
export function readChartPalette(root: HTMLElement = document.documentElement): RouChartPalette {
  const style = getComputedStyle(root);
  const primary = read(style, '--rou-primary', FALLBACK.primary);
  const secondary = read(style, '--rou-secondary', FALLBACK.secondary);
  const dark = root.getAttribute('data-theme-mode') === 'dark';
  return {
    colors: [primary, secondary, tint(primary, 0.4), read(style, '--theme-success-pill-text', FALLBACK.success), tint(secondary, 0.45),
      FALLBACK.info, read(style, '--danger-text', FALLBACK.danger), tint(primary, 0.65)],
    text: read(style, '--edu-ink', dark ? '#e2e8f0' : '#1b2a4a'),
    muted: read(style, '--edu-muted', FALLBACK.text),
    grid: dark ? 'rgba(255,255,255,0.10)' : 'rgba(0,0,0,0.07)',
    dark,
    fontFamily: (root.ownerDocument?.body ? getComputedStyle(root.ownerDocument.body).fontFamily : style.fontFamily) || "'Outfit', 'Poppins', sans-serif",
  };
}

/** 12500 is "12.5k", 1.2 crore is "1.2Cr" and so on, the way an axis wants it. */
export function compactNumber(value: number): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '0';
  }
  const abs = Math.abs(value);
  if (abs >= 10_000_000) return `${(value / 10_000_000).toFixed(1)}Cr`;
  if (abs >= 100_000) return `${(value / 100_000).toFixed(1)}L`;
  if (abs >= 1_000) return `${(value / 1_000).toFixed(1)}k`;
  return `${Math.round(value * 100) / 100}`;
}

/** The figure as text: an exact amount for a tooltip, or the short form for an axis. */
export function formatChartValue(value: number, format: RouChartFormat = 'number', currency = 'INR', compact = false): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '';
  }
  if (format === 'percent') {
    return `${Math.round(value * 10) / 10}%`;
  }
  if (format === 'currency') {
    try {
      return compact ? `${new Intl.NumberFormat('en-IN', { style: 'currency', currency, maximumFractionDigits: 0 }).format(0).replace(/[\d.,\s]/g, '')}${compactNumber(value)}`
        : new Intl.NumberFormat('en-IN', { style: 'currency', currency, maximumFractionDigits: 2 }).format(value);
    } catch {
      return `${currency} ${compact ? compactNumber(value) : value}`;
    }
  }
  return compact ? compactNumber(value) : new Intl.NumberFormat('en-IN').format(value);
}

/** True when there is nothing to draw (no series, or every value is zero for a donut). */
export function chartIsEmpty(spec: RouChartSpec): boolean {
  if (!spec.series || spec.series.length === 0) {
    return true;
  }
  if (spec.type === 'donut' || spec.type === 'radialBar') {
    return (spec.series as number[]).every((v) => !v);
  }
  return (spec.series as RouChartSeries[]).every((s) => !s.data || s.data.length === 0);
}

/**
 * The ApexCharts options for a spec in the page's palette. Charts are drawn flat, with soft gradients for area charts, rounded
 * bars, smooth lines, no toolbar and animations off when the user asked for reduced motion.
 */
export function buildChartOptions(spec: RouChartSpec, palette: RouChartPalette, reducedMotion: boolean): ApexOptions {
  const format = spec.format ?? 'number';
  const money = (value: number, compact = false): string => formatChartValue(value, format, spec.currency, compact);
  const sparkline = !!spec.sparkline;
  const base: ApexOptions = {
    chart: {
      type: spec.type,
      height: spec.height ?? (sparkline ? ROU_CHART_SPARKLINE_HEIGHT : ROU_CHART_DEFAULT_HEIGHT),
      fontFamily: palette.fontFamily,
      foreColor: palette.muted,
      background: 'transparent',
      toolbar: { show: false },
      zoom: { enabled: false },
      sparkline: { enabled: sparkline },
      stacked: !!spec.stacked,
      animations: { enabled: !reducedMotion, speed: 320 },
    },
    colors: palette.colors,
    dataLabels: { enabled: false },
    legend: { show: !sparkline, position: 'bottom', fontSize: '12px', markers: { size: 6 }, labels: { colors: palette.muted } },
    tooltip: { theme: palette.dark ? 'dark' : 'light', y: { formatter: (value: number) => money(value) } },
    grid: { borderColor: palette.grid, strokeDashArray: 4, padding: { left: 8, right: 8 } },
    stroke: { curve: 'smooth', width: spec.type === 'bar' || spec.type === 'donut' || spec.type === 'radialBar' ? 0 : 3, lineCap: 'round' },
  };

  if (spec.type === 'donut') {
    const total = (spec.series as number[]).reduce((sum, v) => sum + (v || 0), 0);
    return {
      ...base, series: spec.series as number[], labels: spec.labels ?? [],
      stroke: { width: 2, colors: [palette.dark ? '#16213e' : '#ffffff'] },
      plotOptions: {
        pie: {
          donut: {
            size: '72%',
            labels: {
              show: true,
              name: { show: true, fontSize: '12px', color: palette.muted, offsetY: 18 },
              value: { show: true, fontSize: '26px', fontWeight: 700, color: palette.text, offsetY: -14, formatter: (v: string) => money(Number(v)) },
              total: { show: true, showAlways: true, label: spec.centerLabel ?? '', fontSize: '12px', color: palette.muted,
                formatter: () => spec.centerValue ?? money(total) },
            },
          },
        },
      },
    };
  }

  if (spec.type === 'radialBar') {
    return {
      ...base, series: spec.series as number[], labels: spec.labels ?? [],
      plotOptions: {
        radialBar: {
          hollow: { size: '58%' }, track: { background: palette.grid },
          dataLabels: { name: { fontSize: '12px', color: palette.muted }, value: { fontSize: '24px', fontWeight: 700, color: palette.text, formatter: (v: number) => money(v) } },
        },
      },
    };
  }

  // An axis label that is not a number (a category name on the left of a horizontal bar chart) is shown as it is; only figures are formatted.
  const axisValue = (value: number | string): string => (typeof value === 'number' && Number.isFinite(value) ? money(value, true) : String(value ?? ''));
  const horizontal = spec.type === 'bar' && !!spec.horizontal;
  const wholeNumbers = format === 'number' ? { decimalsInFloat: 0, forceNiceScale: true } : {};
  const xaxis: ApexOptions['xaxis'] = sparkline ? {} : {
    categories: spec.labels ?? [], axisBorder: { color: palette.grid }, axisTicks: { color: palette.grid },
    // On a horizontal bar chart the figures run along the bottom, which ApexCharts calls the x axis.
    labels: { style: { colors: palette.muted, fontSize: '11px' }, rotate: 0, hideOverlappingLabels: true, ...(horizontal ? { formatter: axisValue } : {}) },
  };
  const yaxis: ApexOptions['yaxis'] = sparkline ? undefined : {
    ...wholeNumbers,
    labels: { style: { colors: palette.muted, fontSize: '11px' }, formatter: axisValue },
  };

  const common: ApexOptions = { ...base, series: spec.series as RouChartSeries[], xaxis, yaxis };
  if (spec.type === 'bar') {
    return {
      ...common,
      plotOptions: { bar: { horizontal: !!spec.horizontal, borderRadius: 6, borderRadiusApplication: 'end', columnWidth: '46%', barHeight: '58%' } },
      fill: { opacity: 1 },
    };
  }
  if (spec.type === 'area') {
    return {
      ...common,
      fill: { type: 'gradient', gradient: { shadeIntensity: 1, opacityFrom: 0.38, opacityTo: 0.02, stops: [0, 90, 100] } },
    };
  }
  return { ...common, fill: { opacity: 1 }, markers: { size: sparkline ? 0 : 3, strokeWidth: 0, hover: { sizeOffset: 2 } } };
}
