import { Injectable } from '@angular/core';
import {
  ApexChart,
  ApexDataLabels,
  ApexGrid,
  ApexLegend,
  ApexTooltip,
  ApexXAxis,
  ApexYAxis,
} from 'ng-apexcharts';
import { Observable } from 'rxjs';

import { OPS_STYLE_SCOPE_CLASS } from '../ops-style-scope.constants';

import { ThemeService } from './theme-service';

/**
 * Keeps ApexCharts in step with the shared theme.
 *
 * The palette is read from the live CSS custom properties rather than hard-coded, because the shared
 * library ships many themes (light and dark) and the host switches between them - duplicating those values
 * here would mean a chart quietly disagreeing with the page around it. Charts subscribe to {@link changes}
 * and re-apply these options whenever <html data-theme> changes.
 */
@Injectable({ providedIn: 'root' })
export class ChartThemeService {
  constructor(private readonly theme: ThemeService) {}

  /** Emits whenever the chart palette should be recomputed (the theme attribute on <html> changed). */
  get changes(): Observable<unknown> {
    return new Observable<unknown>((subscriber) => {
      const observer = new MutationObserver(() => subscriber.next(undefined));
      observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
      return () => observer.disconnect();
    });
  }

  get isDark(): boolean {
    return this.theme.isDark;
  }

  /** Categorical series colours, brand-first then a spread that stays distinguishable. */
  get seriesColors(): string[] {
    return [
      this.cssVar('--kumkum', '#a31621'),
      this.cssVar('--pasupu', '#e8a33d'),
      this.cssVar('--info', '#3f6fa8'),
      this.cssVar('--success', '#3a8a4e'),
      this.cssVar('--haldi', '#c9962b'),
      this.cssVar('--danger', '#b3261e'),
      this.cssVar('--kumkum-light', '#c53a45'),
      this.cssVar('--gray-500', '#8f7c63'),
    ];
  }

  get positiveColor(): string {
    return this.cssVar('--success', '#3a8a4e');
  }

  get negativeColor(): string {
    return this.cssVar('--danger', '#b3261e');
  }

  get textColor(): string {
    return this.cssVar('--text-secondary', '#6b5a45');
  }

  get gridColor(): string {
    return this.cssVar('--divider', '#e8dfd1');
  }

  /**
   * Shared chart frame. `toolbar` stays on for line/area charts - zoom and PNG/CSV export are
   * most of the reason for using a chart library at all - and is turned off per-chart where it
   * would only add clutter (donuts, small bars).
   */
  baseChart(type: ApexChart['type'], height: number, toolbar = true): ApexChart {
    return {
      type,
      height,
      fontFamily: "'Inter', 'Poppins', sans-serif",
      background: 'transparent',
      foreColor: this.textColor,
      toolbar: {
        show: toolbar,
        tools: { download: true, selection: false, zoom: toolbar, pan: false, reset: toolbar },
      },
      zoom: { enabled: toolbar },
      animations: {
        // Honour the OS setting rather than animating over someone who asked us not to.
        enabled: !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches,
        speed: 260,
      },
    };
  }

  grid(): ApexGrid {
    return {
      borderColor: this.gridColor,
      strokeDashArray: 4,
      padding: { left: 8, right: 8 },
    };
  }

  legend(): ApexLegend {
    return {
      position: 'top',
      horizontalAlign: 'right',
      fontSize: '12px',
      markers: { size: 6 },
      labels: { colors: this.textColor },
    };
  }

  dataLabels(show = false): ApexDataLabels {
    return { enabled: show, style: { fontSize: '11px' } };
  }

  tooltip(): ApexTooltip {
    return { theme: this.isDark ? 'dark' : 'light', shared: true, intersect: false };
  }

  categoryAxis(categories: string[]): ApexXAxis {
    return {
      categories,
      labels: { style: { colors: this.textColor, fontSize: '11px' }, rotate: 0, hideOverlappingLabels: true },
      axisBorder: { color: this.gridColor },
      axisTicks: { color: this.gridColor },
    };
  }

  valueAxis(title?: string): ApexYAxis {
    return {
      title: title ? { text: title, style: { color: this.textColor, fontSize: '11px' } } : undefined,
      labels: {
        style: { colors: this.textColor, fontSize: '11px' },
        formatter: (value: number) => this.compactNumber(value),
      },
    };
  }

  /** 12500 reads as "12.5k" on an axis; the exact figure still shows in the tooltip. */
  compactNumber(value: number): string {
    if (value === null || value === undefined || Number.isNaN(value)) {
      return '0';
    }
    const absolute = Math.abs(value);
    if (absolute >= 10_000_000) return `${(value / 10_000_000).toFixed(1)}Cr`;
    if (absolute >= 100_000) return `${(value / 100_000).toFixed(1)}L`;
    if (absolute >= 1_000) return `${(value / 1_000).toFixed(1)}k`;
    return `${Math.round(value)}`;
  }

  private cssVar(name: string, fallback: string): string {
    const value = getComputedStyle(document.querySelector(`.${OPS_STYLE_SCOPE_CLASS}`) ?? document.documentElement).getPropertyValue(name).trim();
    return value || fallback;
  }
}
