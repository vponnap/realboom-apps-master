import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { beforeEach, describe, expect, it } from 'vitest';

import { DonutChart } from './donut-chart';

describe('DonutChart', () => {
  let fixture: ComponentFixture<DonutChart>;
  let chart: DonutChart;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [DonutChart], imports: [TranslateModule.forRoot()] });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { matrimonyOps: { shared: { charts: { total: 'Total', donutAria: '{{label}}: {{total}}' } } } });
    translate.use('en');
    fixture = TestBed.createComponent(DonutChart);
    chart = fixture.componentInstance;
  });

  it('sums segment values', () => {
    chart.segments = [
      { label: 'A', value: 3, color: 'red' },
      { label: 'B', value: 1, color: 'blue' },
    ];
    expect(chart.total).toBe(4);
  });

  it('computes consecutive arcs proportional to each value and drops zero segments', () => {
    chart.segments = [
      { label: 'A', value: 3, color: 'red' },
      { label: 'Z', value: 0, color: 'grey' },
      { label: 'B', value: 1, color: 'blue' },
    ];
    const [a, b] = chart.computedSegments;
    expect(chart.computedSegments).toHaveLength(2);
    const circumference = 2 * Math.PI * 40;
    const [dash, gap] = a.dashArray.split(' ').map(Number);
    expect(dash).toBeCloseTo(0.75 * circumference);
    expect(gap).toBeCloseTo(0.25 * circumference);
    expect(a.dashOffset).toBe(-0);
    expect(b.dashOffset).toBeCloseTo(-0.75 * circumference);
  });

  it('has no segments when the total is zero', () => {
    chart.segments = [{ label: 'A', value: 0, color: 'red' }];
    expect(chart.computedSegments).toEqual([]);
  });

  it('renders the total, the default label and the legend', () => {
    chart.segments = [
      { label: 'Paid', value: 2, color: 'green' },
      { label: 'Free', value: 3, color: 'grey' },
    ];
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.donut-total')?.textContent).toBe('5');
    expect(el.querySelector('.donut-label')?.textContent).toBe('Total');
    expect(el.querySelectorAll('.donut-legend li')).toHaveLength(2);
    expect(el.querySelector('.donut-legend')?.textContent).toContain('Paid');
    expect(el.querySelectorAll('svg circle')).toHaveLength(3);
    expect(el.querySelector('svg')?.getAttribute('aria-label')).toBe('Total: 5');
  });

  it('uses the supplied centre label and shows an empty ring with no data', () => {
    chart.centerLabel = 'Members';
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.donut-label')?.textContent).toBe('Members');
    expect(el.querySelector('.donut-empty-ring')).not.toBeNull();
  });
});
