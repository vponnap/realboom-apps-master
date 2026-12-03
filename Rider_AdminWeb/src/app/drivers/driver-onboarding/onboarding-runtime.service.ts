import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  ACTIVE_SCHEMA_CITY_PARAM,
  ACTIVE_SCHEMA_ORGANIZATION_PARAM,
  ADMIN_DRIVER_SUBMISSIONS_PATH,
  DRIVER_FRANCHISE_OPTIONS_PATH,
  FRANCHISE_DRIVER_SUBMISSIONS_PATH,
} from './driver-onboarding.constants';
import {
  DriverFranchiseOption,
  OnboardingSchemaScope,
  OnboardingAnswer,
  OnboardingDocumentUpload,
  OnboardingEnvelope,
  OnboardingSchema,
  OnboardingSubmission,
} from './onboarding-schema.models';

/**
 * Rider_OnboardingService's runtime API (`/api/v1/onboarding/{type}/...`): the published form, a submission, its
 * answers, document uploads and the final submit. The same calls the driver app makes, so the admin portal renders
 * whatever form Onboarding Forms published. Every answer is wrapped in `{ status, data, message }`.
 */
@Injectable({ providedIn: 'root' })
export class OnboardingRuntimeService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.onboardingApiUrl;

  /**
   * The published form. `organizationCode` and `city` (a city name) are optional: the service then fits the form to them
   * (for DRIVER, the vehicle types offered in that city); each is sent only when given.
   */
  getActiveSchema(type: string, scope: OnboardingSchemaScope = {}): Observable<OnboardingSchema> {
    let params = new HttpParams();
    if (scope.organizationCode) params = params.set(ACTIVE_SCHEMA_ORGANIZATION_PARAM, scope.organizationCode);
    if (scope.city) params = params.set(ACTIVE_SCHEMA_CITY_PARAM, scope.city);
    return this.http.get<OnboardingEnvelope<OnboardingSchema>>(`${this.base}/${type}/active-schema`, { params }).pipe(map(open));
  }

  createSubmission(type: string): Observable<OnboardingSubmission> {
    return this.http.post<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}/${type}/submissions`, {}).pipe(map(open));
  }

  getSubmission(type: string, id: string): Observable<OnboardingSubmission> {
    return this.http.get<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}/${type}/submissions/${encodeURIComponent(id)}`).pipe(map(open));
  }

  /** Active driver franchises of the session's organization, for the staff franchise picker (DRIVER_ONBOARDING_FRANCHISE_LIST). */
  getDriverFranchiseOptions(): Observable<DriverFranchiseOption[]> {
    return this.http
      .get<OnboardingEnvelope<DriverFranchiseOption[]>>(`${this.base}${DRIVER_FRANCHISE_OPTIONS_PATH}`)
      .pipe(map(open));
  }

  /**
   * Staff create a driver submission in the session's organization, in a franchise or company-run when `franchiseId` is null
   * (DRIVER_ONBOARDING_SUBMISSION_CREATE). Answers, documents and submit then go through the runtime calls by id.
   */
  createAdminDriverSubmission(franchiseId: string | null): Observable<OnboardingSubmission> {
    const body = franchiseId ? { franchiseId } : {};
    return this.http.post<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}${ADMIN_DRIVER_SUBMISSIONS_PATH}`, body).pipe(map(open));
  }

  /** A franchise owner creates a driver submission in their own franchise (FRANCHISE_DRIVER_ONBOARDING_CREATE; 404 when not theirs). */
  createFranchiseDriverSubmission(franchiseId: string): Observable<OnboardingSubmission> {
    return this.http
      .post<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}${FRANCHISE_DRIVER_SUBMISSIONS_PATH}`, { franchiseId })
      .pipe(map(open));
  }

  patchAnswers(type: string, submissionId: string, answers: Record<string, OnboardingAnswer>): Observable<OnboardingSubmission> {
    return this.http
      .patch<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}/${type}/submissions/${submissionId}`, { answers })
      .pipe(map(open));
  }

  /** Sends the file for one DOCUMENT field; the service stores it in the document store and returns its id. */
  uploadDocument(type: string, submissionId: string, fieldKey: string, file: File): Observable<string> {
    const form = new FormData();
    form.append('fieldKey', fieldKey);
    form.append('file', file, file.name);
    return this.http
      .post<OnboardingEnvelope<OnboardingDocumentUpload>>(`${this.base}/${type}/submissions/${submissionId}/documents`, form)
      .pipe(map((res) => open(res).documentId));
  }

  submit(type: string, submissionId: string): Observable<OnboardingSubmission> {
    return this.http
      .post<OnboardingEnvelope<OnboardingSubmission>>(`${this.base}/${type}/submissions/${submissionId}/submit`, {})
      .pipe(map(open));
  }
}

/** Opens the envelope; `status:false` answered with 200 is thrown with the service's message. */
function open<T>(envelope: OnboardingEnvelope<T>): T {
  if (!envelope?.status || envelope.data === undefined || envelope.data === null) {
    throw new Error(envelope?.message || 'Onboarding request failed');
  }
  return envelope.data;
}
