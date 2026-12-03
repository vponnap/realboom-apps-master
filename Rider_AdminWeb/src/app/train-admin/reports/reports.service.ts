import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { CSV_FALLBACK_NAMES, REPORTS_PATH } from './reports.constants';
import { ClassDistribution, CsvReportKind, PerformanceReport, ReportQuery, TdrReport } from './reports.models';
import { toParams } from './reports.utils';

const REPORTS_URL = `${TRAIN_ADMIN_URL}/reports`;

/** Synchronous train reports (privileges TRAIN_ADMIN_REPORT_TDR_READ / _PERFORMANCE_READ / _CLASS_DISTRIBUTION_READ). */
@Injectable({ providedIn: 'root' })
export class TrainReportsService {
  private readonly api = inject(EnvelopeHttpService);

  tdr(q: ReportQuery): Observable<TdrReport> {
    return this.api.get<TdrReport>('train', `${REPORTS_URL}/${REPORTS_PATH.tdr}`, toParams(q));
  }

  performance(q: ReportQuery): Observable<PerformanceReport> {
    return this.api.get<PerformanceReport>('train', `${REPORTS_URL}/${REPORTS_PATH.performance}`, toParams(q));
  }

  classDistribution(q: ReportQuery): Observable<ClassDistribution> {
    return this.api.get<ClassDistribution>('train', `${REPORTS_URL}/${REPORTS_PATH.classDistribution}`, toParams(q));
  }

  /** Downloads the CSV of a report; emits the saved file name. */
  downloadCsv(kind: CsvReportKind, q: ReportQuery): Observable<string> {
    return this.api.download(`${REPORTS_URL}/${REPORTS_PATH[kind]}`, CSV_FALLBACK_NAMES[kind], toParams(q, 'csv'));
  }
}
