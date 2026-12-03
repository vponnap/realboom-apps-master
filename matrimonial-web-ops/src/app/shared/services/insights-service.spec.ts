import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { InsightsService } from './insights-service';

describe('InsightsService', () => {
  const get = vi.fn();
  let service: InsightsService;
  const range = { from: new Date('2026-01-01T00:00:00Z'), to: new Date('2026-01-31T00:00:00Z') };
  const isoRange = { from: '2026-01-01T00:00:00.000Z', to: '2026-01-31T00:00:00.000Z' };

  beforeEach(() => {
    get.mockReset().mockReturnValue(of({}));
    service = new InsightsService({ get } as never);
  });

  it('timeSeries sends the range and interval', () => {
    service.timeSeries(range, 'DAY' as never).subscribe();
    expect(get).toHaveBeenCalledWith('/ops/analytics/timeseries', { ...isoRange, interval: 'DAY' });
  });

  it('funnel, opsPerformance and revenue send the range as ISO strings', () => {
    service.funnel(range).subscribe();
    service.opsPerformance(range).subscribe();
    service.revenue(range).subscribe();
    expect(get).toHaveBeenNthCalledWith(1, '/ops/analytics/funnel', isoRange);
    expect(get).toHaveBeenNthCalledWith(2, '/ops/analytics/ops-performance', isoRange);
    expect(get).toHaveBeenNthCalledWith(3, '/ops/analytics/revenue', isoRange);
  });

  it('demographics has no range', () => {
    service.demographics().subscribe();
    expect(get).toHaveBeenCalledWith('/ops/analytics/demographics');
  });
});
