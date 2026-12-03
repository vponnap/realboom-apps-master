import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import {
  AnalyticsDemographicsResponse,
  AnalyticsFunnelResponse,
  AnalyticsInterval,
  AnalyticsOpsPerformanceResponse,
  AnalyticsRevenueResponse,
  AnalyticsTimeSeriesResponse,
} from '../models/models';
import { ApiService } from './api-service';

/** A closed date range as the Insights screen holds it, before it becomes query params. */
export interface InsightsRange {
  from: Date;
  to: Date;
}

/**
 * The `/ops/analytics/**` range endpoints. Thin on purpose: the API already returns
 * chart-shaped payloads (one shared axis, one array per series), so there is nothing to
 * reshape here - only the range-to-ISO conversion every call needs.
 */
@Injectable({ providedIn: 'root' })
export class InsightsService {
  constructor(private readonly api: ApiService) {}

  timeSeries(range: InsightsRange, interval: AnalyticsInterval): Observable<AnalyticsTimeSeriesResponse> {
    return this.api.get<AnalyticsTimeSeriesResponse>('/ops/analytics/timeseries', {
      ...this.rangeParams(range),
      interval,
    });
  }

  funnel(range: InsightsRange): Observable<AnalyticsFunnelResponse> {
    return this.api.get<AnalyticsFunnelResponse>('/ops/analytics/funnel', this.rangeParams(range));
  }

  opsPerformance(range: InsightsRange): Observable<AnalyticsOpsPerformanceResponse> {
    return this.api.get<AnalyticsOpsPerformanceResponse>(
      '/ops/analytics/ops-performance',
      this.rangeParams(range),
    );
  }

  revenue(range: InsightsRange): Observable<AnalyticsRevenueResponse> {
    return this.api.get<AnalyticsRevenueResponse>('/ops/analytics/revenue', this.rangeParams(range));
  }

  /** No range: demographics describe who is on the platform now, not a flow of events. */
  demographics(): Observable<AnalyticsDemographicsResponse> {
    return this.api.get<AnalyticsDemographicsResponse>('/ops/analytics/demographics');
  }

  private rangeParams(range: InsightsRange): Record<string, string> {
    return { from: range.from.toISOString(), to: range.to.toISOString() };
  }
}
