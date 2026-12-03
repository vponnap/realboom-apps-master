import { describe, expect, it } from 'vitest';

import {
  AnalyticsDemographicBucket,
  AnalyticsFunnelStage,
  AnalyticsRevenueBreakdown,
} from '../shared/models/models';
import {
  FUNNEL_STAGE_COLUMNS,
  INSIGHTS_PRESETS,
  INSIGHTS_DEFAULT_PRESET_INDEX,
  INSIGHTS_TABS,
  buildGatewayHealthColumns,
  buildStateBalanceColumns,
  translateColumns,
} from './insights.constants';

const t = (key: string, params?: Record<string, unknown>) => (params ? `${key}:${JSON.stringify(params)}` : key);

describe('insights constants', () => {
  it('has a default preset that exists, and tabs gated by privileges', () => {
    expect(INSIGHTS_PRESETS[INSIGHTS_DEFAULT_PRESET_INDEX]).toBeDefined();
    expect(INSIGHTS_TABS.every((tab) => tab.privileges.length > 0)).toBe(true);
  });

  it('funnel columns show conversion, drop-off and totals as percentages', () => {
    const stage = { label: 'Signup', count: 10, conversionFromPrevious: 80, conversionFromStart: 40 } as AnalyticsFunnelStage;
    const columns = translateColumns(FUNNEL_STAGE_COLUMNS, t);
    expect(columns[0].label).toContain('funnel.columns.stage');
    expect(columns[2].render!(stage)).toBe('80%');
    expect(columns[3].render!(stage)).toBe('20%');
    expect(columns[4].render!(stage)).toBe('40%');
    expect(columns[3].render!({ ...stage, conversionFromPrevious: null })).toBe('—');
  });

  it('gateway health columns format money in the response currency and the success rate', () => {
    const columns = buildGatewayHealthColumns('INR');
    const row = { key: 'RAZORPAY', gross: 1500, refunded: 500, net: 1000, succeeded: 3, failed: 1, successRate: 75 } as AnalyticsRevenueBreakdown;
    expect(columns.map((c) => c.key)).toEqual(['key', 'gross', 'refunded', 'net', 'succeeded', 'failed', 'successRate']);
    expect(columns[1].render!(row)).toBe('₹1,500.00');
    expect(columns[2].render!(row)).toBe('₹500.00');
    expect(columns[3].render!(row)).toBe('₹1,000.00');
    expect(columns[6].render!(row)).toBe('75%');
  });

  it('state balance column states the men-per-woman ratio', () => {
    const columns = buildStateBalanceColumns(t);
    const balance = columns[4].render!;
    expect(columns.map((c) => c.key)).toEqual(['key', 'total', 'male', 'female', 'key']);
    expect(balance({ key: 'TS', total: 3, male: 3, female: 2 } as AnalyticsDemographicBucket)).toContain('"ratio":"1.5"');
    expect(balance({ key: 'TS', total: 3, male: 3, female: 0 } as AnalyticsDemographicBucket)).toContain('"men":3');
    expect(balance({ key: 'TS', total: 0, male: 0, female: 0 } as AnalyticsDemographicBucket)).toBe('—');
  });
});
