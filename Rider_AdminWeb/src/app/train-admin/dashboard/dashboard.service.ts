import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { DashboardChart, DashboardPeriod, DashboardSummary } from './dashboard.models';

const DASHBOARD_URL = `${TRAIN_ADMIN_URL}/dashboard`;

/** Reads the train dashboard endpoints (privileges TRAIN_ADMIN_DASHBOARD_SUMMARY_READ / _CHART_READ). */
@Injectable({ providedIn: 'root' })
export class TrainDashboardService {
  private readonly api = inject(EnvelopeHttpService);

  summary(): Observable<DashboardSummary> {
    return this.api.get<DashboardSummary>('train', `${DASHBOARD_URL}/summary`);
  }

  chart(period: DashboardPeriod): Observable<DashboardChart> {
    return this.api.get<DashboardChart>('train', `${DASHBOARD_URL}/chart`, { period });
  }
}
