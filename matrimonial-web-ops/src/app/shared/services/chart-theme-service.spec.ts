import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { OPS_STYLE_SCOPE_CLASS } from '../ops-style-scope.constants';
import { ChartThemeService } from './chart-theme-service';

describe('ChartThemeService', () => {
  let isDark: boolean;
  let service: ChartThemeService;

  beforeEach(() => {
    isDark = false;
    service = new ChartThemeService({
      get isDark() {
        return isDark;
      },
    } as never);
  });

  afterEach(() => {
    document.documentElement.style.cssText = '';
    document.querySelectorAll(`.${OPS_STYLE_SCOPE_CLASS}`).forEach((n) => n.remove());
    document.documentElement.removeAttribute('data-theme');
    vi.restoreAllMocks();
  });

  it('reads the palette from CSS variables, with fallbacks when they are unset', () => {
    expect(service.positiveColor).toBe('#3a8a4e');
    expect(service.negativeColor).toBe('#b3261e');
    expect(service.textColor).toBe('#6b5a45');
    expect(service.gridColor).toBe('#e8dfd1');
    expect(service.seriesColors).toHaveLength(8);
    document.documentElement.style.setProperty('--success', '#00ff00');
    expect(service.positiveColor).toBe('#00ff00');
    expect(service.seriesColors[3]).toBe('#00ff00');
  });

  it('prefers variables from the portal scope element', () => {
    const scope = document.createElement('div');
    scope.className = OPS_STYLE_SCOPE_CLASS;
    scope.style.setProperty('--danger', '#123456');
    document.body.appendChild(scope);
    expect(service.negativeColor).toBe('#123456');
  });

  it('mirrors the shared theme', () => {
    expect(service.isDark).toBe(false);
    isDark = true;
    expect(service.isDark).toBe(true);
    expect(service.tooltip()).toEqual({ theme: 'dark', shared: true, intersect: false });
    isDark = false;
    expect(service.tooltip().theme).toBe('light');
  });

  it('emits when data-theme changes and stops on unsubscribe', async () => {
    const seen = vi.fn();
    const sub = service.changes.subscribe(seen);
    document.documentElement.setAttribute('data-theme', 'dark');
    await vi.waitFor(() => expect(seen).toHaveBeenCalledTimes(1));
    sub.unsubscribe();
    document.documentElement.setAttribute('data-theme', 'light');
    await new Promise((r) => setTimeout(r, 10));
    expect(seen).toHaveBeenCalledTimes(1);
  });

  it('builds the base chart, honouring the toolbar choice and reduced motion', () => {
    const chart = service.baseChart('line', 300);
    expect(chart).toMatchObject({ type: 'line', height: 300, toolbar: { show: true }, zoom: { enabled: true } });
    expect(service.baseChart('donut', 200, false)).toMatchObject({ toolbar: { show: false }, zoom: { enabled: false } });

    const original = window.matchMedia;
    try {
      window.matchMedia = (() => ({ matches: true })) as never;
      expect(service.baseChart('bar', 100).animations?.enabled).toBe(false);
      window.matchMedia = (() => ({ matches: false })) as never;
      expect(service.baseChart('bar', 100).animations?.enabled).toBe(true);
      window.matchMedia = undefined as never;
      expect(service.baseChart('bar', 100).animations?.enabled).toBe(true);
    } finally {
      window.matchMedia = original;
    }
  });

  it('builds grid, legend, labels and axes', () => {
    expect(service.grid().borderColor).toBe(service.gridColor);
    expect(service.legend().labels?.colors).toBe(service.textColor);
    expect(service.dataLabels()).toMatchObject({ enabled: false });
    expect(service.dataLabels(true)).toMatchObject({ enabled: true });
    const x = service.categoryAxis(['a', 'b']);
    expect(x.categories).toEqual(['a', 'b']);
    expect(service.valueAxis().title).toBeUndefined();
    const y = service.valueAxis('Count');
    expect(y.title?.text).toBe('Count');
    const formatter = y.labels?.formatter as (v: number) => string;
    expect(formatter(12_500)).toBe('12.5k');
  });

  it('abbreviates numbers on axes', () => {
    expect(service.compactNumber(NaN)).toBe('0');
    expect(service.compactNumber(null as never)).toBe('0');
    expect(service.compactNumber(undefined as never)).toBe('0');
    expect(service.compactNumber(999.4)).toBe('999');
    expect(service.compactNumber(1_500)).toBe('1.5k');
    expect(service.compactNumber(250_000)).toBe('2.5L');
    expect(service.compactNumber(25_000_000)).toBe('2.5Cr');
    expect(service.compactNumber(-1_500)).toBe('-1.5k');
  });
});
