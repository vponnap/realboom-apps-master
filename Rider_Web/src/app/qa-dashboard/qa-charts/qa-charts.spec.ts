import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';

import { QA_STATUS_COLORS } from '../qa-dashboard.constants';
import { release } from '../qa-dashboard.fixtures';
import { QaDonutChart } from './qa-donut-chart';
import { QaLineSeries } from './qa-charts.models';
import { QaLineChart } from './qa-line-chart';
import { QaReleaseChart } from './qa-release-chart';

function setup<T extends object>(component: new () => T, inputs: Partial<T>): { fixture: ComponentFixture<T>; instance: T; el: HTMLElement } {
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({ declarations: [component], imports: [TranslateModule.forRoot()] });
  const fixture = TestBed.createComponent(component);
  const instance = fixture.componentInstance;
  Object.assign(instance, inputs);
  (instance as unknown as { ngOnChanges(): void }).ngOnChanges();
  fixture.detectChanges();
  return { fixture, instance, el: fixture.nativeElement as HTMLElement };
}

describe('QaReleaseChart', () => {
  const releases = [release('QA_REG_OCT25_R1', { passed: 5, failed: 4, skipped: 1 }), release('QA_REG_OCT26_R2')];

  it('draws one stacked bar per release with a legend of the three statuses', () => {
    const { el } = setup(QaReleaseChart, { releases });
    expect(el.querySelectorAll('.qa-bar')).toHaveLength(2);
    expect(el.querySelectorAll('.qa-legend li')).toHaveLength(3);
    const fills = Array.from(el.querySelectorAll('.qa-bar__segment')).map((r) => r.getAttribute('fill'));
    expect(fills).toContain(QA_STATUS_COLORS.PASSED);
    expect(fills).toContain(QA_STATUS_COLORS.FAILED);
    expect(fills).toContain(QA_STATUS_COLORS.SKIPPED);
    expect(el.querySelector('svg')?.getAttribute('role')).toBe('img');
  });

  it('gives the numbers of a bar when it is pointed at, and a hint otherwise', () => {
    const { fixture, instance, el } = setup(QaReleaseChart, { releases });
    expect(el.querySelector('.qa-chart__tooltip')?.textContent).toContain('qaDashboard.charts.hoverHint');
    (el.querySelector('.qa-bar') as SVGGElement).dispatchEvent(new Event('mouseenter'));
    fixture.detectChanges();
    expect(instance.hovered?.release).toBe('QA_REG_OCT25_R1');
    expect(el.querySelector('.qa-chart__tooltip')?.textContent).toContain('QA_REG_OCT25_R1');
    (el.querySelector('.qa-bar') as SVGGElement).dispatchEvent(new Event('mouseleave'));
    fixture.detectChanges();
    expect(instance.hovered).toBeNull();
  });

  it('counts a status that is not in a bar as zero', () => {
    const { instance } = setup(QaReleaseChart, { releases: [release('R', { passed: 3, failed: 0, skipped: 0 })] });
    expect(instance.countOf(instance.bars[0], 'PASSED')).toBe(3);
    expect(instance.countOf(instance.bars[0], 'FAILED')).toBe(0);
  });

  it('shows the same numbers as a table on request', () => {
    const { fixture, el } = setup(QaReleaseChart, { releases });
    (el.querySelector('.qa-chart__toggle') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelector('svg')).toBeNull();
    const rows = Array.from(el.querySelectorAll('tbody tr')).map((tr) => Array.from(tr.querySelectorAll('td')).map((td) => td.textContent?.trim()));
    expect(rows[0]).toEqual(['QA_REG_OCT25_R1', '5', '4', '1']);
    (el.querySelector('.qa-chart__toggle') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelector('svg')).not.toBeNull();
  });

  it('says there is nothing to show when there are no releases', () => {
    const { el } = setup(QaReleaseChart, { releases: [] });
    expect(el.querySelector('.qa-state')?.textContent).toContain('qaDashboard.charts.empty');
    expect(el.querySelector('svg')).toBeNull();
  });
});

describe('QaDonutChart', () => {
  it('shows the pass share in the middle and the counts in the legend', () => {
    const { el, instance } = setup(QaDonutChart, { totals: { passed: 7, failed: 2, skipped: 1 } });
    expect(instance.successText).toBe('70');
    expect(el.querySelector('.qa-donut__value')?.textContent).toContain('70%');
    expect(el.querySelectorAll('path')).toHaveLength(3);
    const legend = Array.from(el.querySelectorAll('.qa-legend li strong')).map((s) => s.textContent);
    expect(legend).toEqual(['7', '2', '1']);
    expect(el.querySelector('svg')?.getAttribute('aria-label')).toContain('qaDashboard.charts.donutLabel');
  });

  it('counts each status', () => {
    const { instance } = setup(QaDonutChart, { totals: { passed: 7, failed: 2, skipped: 1 } });
    expect(instance.countOf('PASSED')).toBe(7);
    expect(instance.countOf('FAILED')).toBe(2);
    expect(instance.countOf('SKIPPED')).toBe(1);
  });

  it('shows the counts as a table on request', () => {
    const { fixture, el } = setup(QaDonutChart, { totals: { passed: 7, failed: 2, skipped: 1 } });
    (el.querySelector('.qa-chart__toggle') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelectorAll('tbody tr')).toHaveLength(3);
  });

  it('says there is nothing to show when nothing ran', () => {
    const { el, instance } = setup(QaDonutChart, { totals: { passed: 0, failed: 0, skipped: 0 } });
    expect(instance.slices).toEqual([]);
    expect(instance.successText).toBe('0');
    expect(el.querySelector('.qa-state')).not.toBeNull();
    expect(el.querySelector('.qa-chart__toggle')).toBeNull();
  });
});

describe('QaLineChart', () => {
  const series: QaLineSeries[] = [
    { key: 'PASSED', labelKey: 'qaDashboard.status.PASSED', color: QA_STATUS_COLORS.PASSED, values: [{ label: 'd1', value: 5 }, { label: 'd2', value: 7 }] },
    { key: 'FAILED', labelKey: 'qaDashboard.status.FAILED', color: QA_STATUS_COLORS.FAILED, values: [{ label: 'd1', value: 4 }, { label: 'd2', value: 2 }] },
  ];

  it('draws one line per series on a shared scale, with a legend', () => {
    const { el, instance } = setup(QaLineChart, { series, labelKey: 'qaDashboard.overview.trendTitle' });
    expect(el.querySelectorAll('polyline')).toHaveLength(2);
    expect(el.querySelectorAll('circle')).toHaveLength(4);
    expect(el.querySelectorAll('.qa-legend li')).toHaveLength(2);
    // 7 is the largest value of both series, so it is the highest point.
    const ys = instance.lines.flatMap((l) => l.points.map((p) => p.y));
    expect(Math.min(...ys)).toBe(instance.lines[0].points[1].y);
    expect(instance.isEmpty).toBe(false);
  });

  it('gives the value of a point when it is pointed at', () => {
    const { fixture, instance, el } = setup(QaLineChart, { series });
    (el.querySelector('circle') as SVGCircleElement).dispatchEvent(new Event('mouseenter'));
    fixture.detectChanges();
    expect(instance.hovered?.point.label).toBe('d1');
    expect(el.querySelector('.qa-chart__tooltip')?.textContent).toContain('d1');
    (el.querySelector('circle') as SVGCircleElement).dispatchEvent(new Event('mouseleave'));
    fixture.detectChanges();
    expect(instance.hovered).toBeNull();
  });

  it('shows the values as a table on request, with a blank where a series is shorter', () => {
    const uneven: QaLineSeries[] = [series[0], { ...series[1], values: [{ label: 'd1', value: 4 }] }];
    const { fixture, instance, el } = setup(QaLineChart, { series: uneven });
    (el.querySelector('.qa-chart__toggle') as HTMLButtonElement).click();
    fixture.detectChanges();
    const rows = Array.from(el.querySelectorAll('tbody tr')).map((tr) => Array.from(tr.querySelectorAll('td')).map((td) => td.textContent?.trim()));
    expect(rows).toEqual([['d1', '5', '4'], ['d2', '7', '']]);
    expect(instance.valueAt(instance.lines[1], 1)).toBeNull();
  });

  it('says there is nothing to show when the series have no values', () => {
    const { el, instance } = setup(QaLineChart, { series: [{ ...series[0], values: [] }] });
    expect(instance.isEmpty).toBe(true);
    expect(el.querySelector('.qa-state')).not.toBeNull();
    expect(el.querySelector('svg')).toBeNull();
  });

  it('keeps the legend order by series key', () => {
    const { instance } = setup(QaLineChart, { series });
    expect(instance.trackByKey(0, instance.lines[1])).toBe('FAILED');
  });
});
