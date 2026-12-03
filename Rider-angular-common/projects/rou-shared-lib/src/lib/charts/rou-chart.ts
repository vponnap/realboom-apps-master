import { ChangeDetectionStrategy, ChangeDetectorRef, Component, ElementRef, Input, NgZone, OnChanges, OnDestroy, OnInit, inject } from '@angular/core';
import type { ApexOptions } from 'apexcharts';
import { ChartComponent } from 'ng-apexcharts';
import { RouChartPalette, RouChartSpec, buildChartOptions, chartIsEmpty, readChartPalette } from './rou-chart.options';

/**
 * One ApexCharts chart in the page's theme: area, line, bar, donut or radial bar from a {@link RouChartSpec}. Colours come from the
 * theme variables and are read again when the theme (or its light/dark mode) changes, so the chart always matches the page around it.
 * Standalone, so an app imports it only in the lazy screen that draws charts and pays for ApexCharts only there. The library has no
 * translation dependency: the text for "no data" is an input.
 */
@Component({
  selector: 'rou-chart',
  standalone: true,
  imports: [ChartComponent],
  templateUrl: './rou-chart.html',
  styleUrl: './rou-chart.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RouChart implements OnInit, OnChanges, OnDestroy {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly zone = inject(NgZone);
  private observer: MutationObserver | null = null;

  @Input({ required: true }) spec!: RouChartSpec;
  /** Shown instead of a chart when there is nothing to draw. */
  @Input() emptyText = '';
  /** Accessible name of the chart (read by a screen reader instead of the drawing). */
  @Input() ariaLabel = '';

  options: ApexOptions | null = null;
  empty = false;
  private palette: RouChartPalette | null = null;

  get height(): number {
    return this.spec?.height ?? (this.spec?.sparkline ? 48 : 280);
  }

  ngOnInit(): void {
    this.palette = readChartPalette();
    this.build();
    // The theme and its mode are attributes of <html>; the comfort setting for motion is one too.
    this.zone.runOutsideAngular(() => {
      this.observer = new MutationObserver(() => {
        this.palette = readChartPalette();
        this.zone.run(() => this.build());
      });
      this.observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme', 'data-theme-mode', 'data-reduced-motion'] });
    });
  }

  ngOnChanges(): void {
    if (this.palette) {
      this.build();
    }
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }

  private build(): void {
    if (!this.spec) {
      return;
    }
    this.empty = chartIsEmpty(this.spec);
    const reduced = document.documentElement.getAttribute('data-reduced-motion') === 'true'
      || !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    this.options = this.empty ? null : buildChartOptions(this.spec, this.palette ?? readChartPalette(), reduced);
    this.cdr.markForCheck();
  }
}
