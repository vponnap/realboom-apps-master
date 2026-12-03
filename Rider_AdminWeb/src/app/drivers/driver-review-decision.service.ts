import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, from, throwError } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import { environment } from '../../environments/environment';
import { ApiService } from '../shared/services/api-service';
import { OnboardingEnvelope } from './driver-onboarding/onboarding-schema.models';
import { DRIVER_REVIEWS_PATH, DRIVER_REVIEW_DECISION_SEGMENTS, DRIVER_SUBMISSIONS_PATH } from './drivers.constants';
import { Driver, DriverDetail, DriverReviewDecision, ReviewSubmission } from './drivers.models';
import { DriversViewService } from './drivers-view.service';

/**
 * What the KYC review dialog reads and sends. An open onboarding review is decided through Rider_OnboardingService, which
 * completes the workflow task (approve, reject, or return to the applicant); a driver account with no open review is decided
 * with the driver's own approve / reject.
 */
@Injectable({ providedIn: 'root' })
export class DriverReviewDecisionService {
  private readonly http = inject(HttpClient);
  private readonly api = inject(ApiService);
  private readonly view = inject(DriversViewService);
  private readonly onboarding = environment.onboardingApiUrl;

  /** The submission under review: what the applicant entered and the documents they uploaded. */
  submission(submissionId: string): Observable<ReviewSubmission> {
    return this.http
      .get<OnboardingEnvelope<ReviewSubmission>>(`${this.onboarding}${DRIVER_SUBMISSIONS_PATH}/${encodeURIComponent(submissionId)}`)
      .pipe(map((envelope) => unwrap(envelope)));
  }

  /** One uploaded document of the submission, streamed from the document store through the onboarding service. */
  document(submissionId: string, fieldKey: string): Observable<Blob> {
    return this.http
      .get(`${this.onboarding}${DRIVER_SUBMISSIONS_PATH}/${encodeURIComponent(submissionId)}/documents/${encodeURIComponent(fieldKey)}`,
        { responseType: 'blob' })
      .pipe(
        // An error body arrives as a Blob too: read it so the reviewer sees the service's own reason.
        catchError((err: HttpErrorResponse) => from(blobMessage(err)).pipe(
          switchMap((message) => throwError(() => ({ error: { detail: message, message } }))),
        )),
      );
  }

  /** The driver account (profile and documents) when there is no open review to read. */
  driver(driverId: string): Observable<DriverDetail> {
    return this.api.get<DriverDetail | Driver>(`/admin/drivers/${encodeURIComponent(driverId)}`)
      .pipe(map((raw) => this.view.normalizeDriverDetail(raw)));
  }

  /** Decides an open review; a reject or a return carries the note the applicant (or the record) gets. */
  decideReview(submissionId: string, decision: DriverReviewDecision, note: string): Observable<void> {
    const url = `${this.onboarding}${DRIVER_REVIEWS_PATH}/${encodeURIComponent(submissionId)}/${DRIVER_REVIEW_DECISION_SEGMENTS[decision]}`;
    const body = decision === 'APPROVED' ? {} : { reason: note.trim() };
    return this.http.post<OnboardingEnvelope<unknown>>(url, body).pipe(map((envelope) => {
      if (envelope && envelope.status === false) throw new Error(envelope.message || 'Onboarding request failed');
    }));
  }

  /** Approves or rejects a driver account that has no open review (the driver's own calls). */
  decideDriver(driverId: string, decision: Exclude<DriverReviewDecision, 'RETURNED'>, note: string): Observable<unknown> {
    const id = encodeURIComponent(driverId);
    return decision === 'APPROVED'
      ? this.api.post<unknown>(`/admin/drivers/${id}/approve`)
      : this.api.post<unknown>(`/admin/drivers/${id}/reject`, { reason: note.trim() });
  }
}

function unwrap<T>(envelope: OnboardingEnvelope<T>): T {
  if (!envelope?.status || envelope.data === undefined || envelope.data === null) {
    throw new Error(envelope?.message || 'Onboarding request failed');
  }
  return envelope.data;
}

async function blobMessage(err: HttpErrorResponse): Promise<string> {
  const body: unknown = err?.error;
  if (body instanceof Blob) {
    try {
      const parsed = JSON.parse(await body.text()) as { message?: string; detail?: string };
      return parsed.detail || parsed.message || err.message;
    } catch {
      return err.message;
    }
  }
  return err?.message ?? '';
}
