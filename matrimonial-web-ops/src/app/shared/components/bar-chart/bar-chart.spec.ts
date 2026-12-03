import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { beforeEach, describe, expect, it } from 'vitest';

import { BarChart } from './bar-chart';

describe('BarChart', () => {
  let fixture: ComponentFixture<BarChart>;
  let chart: BarChart;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [BarChart], imports: [TranslateModule.forRoot()] });
    fixture = TestBed.createComponent(BarChart);
    chart = fixture.componentInstance;
  });

  it('scales bars against the largest value', () => {
    chart.items = [
      { label: 'A', value: 10 },
      { label: 'B', value: 5 },
    ];
    expect(chart.maxValue).toBe(10);
    expect(chart.pct(10)).toBe(100);
    expect(chart.pct(5)).toBe(50);
  });

  it('never divides by zero and keeps a visible sliver for tiny values', () => {
    expect(chart.maxValue).toBe(1);
    chart.items = [{ label: 'A', value: 0 }];
    expect(chart.pct(0)).toBe(2);
    chart.items = [
      { label: 'A', value: 1000 },
      { label: 'B', value: 1 },
    ];
    expect(chart.pct(1)).toBe(2);
  });

  it('renders a row per item with its width and colour', () => {
    chart.items = [
      { label: 'A', value: 4, color: 'red' },
      { label: 'B', value: 2 },
    ];
    fixture.detectChanges();
    const rows = fixture.nativeElement.querySelectorAll('.bar-row');
    expect(rows).toHaveLength(2);
    expect(rows[0].querySelector('.bar-label').textContent).toBe('A');
    expect(rows[0].querySelector('.bar-value').textContent).toBe('4');
    expect(rows[0].querySelector('.bar-fill').style.width).toBe('100%');
    expect(rows[0].querySelector('.bar-fill').style.background).toBe('red');
    expect(rows[1].querySelector('.bar-fill').style.width).toBe('50%');
  });
});
