import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { PageView } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { REPORT_JOB_ACTIVE_STATUSES, REPORT_JOB_FALLBACK_FILE_NAME } from './report-jobs.constants';
import { ReportJob, SubmitReportJob } from './report-jobs.models';

const JOBS_URL = `${TRAIN_ADMIN_URL}/reports/jobs`;

/** True while the job is still queued or running, so its status can still change. */
export function isActiveJob(job: ReportJob): boolean {
  return REPORT_JOB_ACTIVE_STATUSES.includes(job.status);
}

/**
 * Background train reports (privileges TRAIN_ADMIN_REPORT_JOB_CREATE, _LIST, _READ and _DOWNLOAD): submit a job,
 * list the caller's jobs, and download a finished file.
 */
@Injectable({ providedIn: 'root' })
export class TrainReportJobsService {
  private readonly api = inject(EnvelopeHttpService);

  /** The caller's jobs, newest first, one-based page. */
  list(page: number, pageSize: number): Observable<PageView<ReportJob>> {
    return this.api.getPage<ReportJob>('train', JOBS_URL, page, pageSize);
  }

  /** Queues a job; the server answers 202 with the job to poll. */
  submit(request: SubmitReportJob): Observable<ReportJob> {
    return this.api.post<ReportJob, SubmitReportJob>('train', JOBS_URL, request);
  }

  /** Saves the finished file; emits the saved file name. */
  download(job: ReportJob): Observable<string> {
    return this.api.download(`${JOBS_URL}/${job.id}/download`, job.file_name ?? `${REPORT_JOB_FALLBACK_FILE_NAME}-${job.id}`);
  }
}
