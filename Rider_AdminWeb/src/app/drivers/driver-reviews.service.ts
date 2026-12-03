import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../environments/environment';
import { DRIVER_ONBOARDING_TYPE_CODE, DRIVER_REVIEWS_PATH } from './drivers.constants';
import { Driver, DriverReview, OpenReviewItem } from './drivers.models';

/**
 * The drivers whose onboarding review is open in Rider_WorkflowService, read through the onboarding service's
 * open-reviews list (one call: it already joins each open workflow task to its submission).
 */
@Injectable({ providedIn: 'root' })
export class DriverReviewsService {
  private readonly http = inject(HttpClient);

  /**
   * Open DRIVER reviews. The onboarding service answers `{ status, data }` (not the Workflow `{ status, object }`
   * envelope). A failure is an empty list: this is a hint beside the drivers list and must never take it down.
   */
  openDriverReviews(): Observable<OpenReviewItem[]> {
    return this.http.get<{ status?: boolean; data?: OpenReviewItem[] }>(`${environment.onboardingApiUrl}${DRIVER_REVIEWS_PATH}`).pipe(
      map((res) => (res?.status === false ? [] : res?.data ?? []).filter((item) => item.typeCode === DRIVER_ONBOARDING_TYPE_CODE)),
      catchError(() => of([] as OpenReviewItem[])),
    );
  }
}

export function reviewOf(item: OpenReviewItem): DriverReview {
  return { stepName: item.stepName ?? '', reference: item.reference ?? '', submissionId: item.submissionId ?? '' };
}

/** The list row of an applicant whose review is open but who has no driver account yet (it is created on approval). */
export function reviewToDriver(item: OpenReviewItem): Driver {
  const answers = item.answers ?? {};
  const text = (key: string): string | undefined => {
    const value = answers[key];
    return value === undefined || value === null || value === '' ? undefined : String(value);
  };
  return {
    fullName: text('fullName'),
    phone: text('mobile'),
    email: text('email'),
    vehicle_type: text('vehicleType'),
    vehicle_number: text('vehicleRegistrationNumber'),
    status: 'UNDER_REVIEW',
    bgv_status: 'pending',
    review: reviewOf(item),
    reviewOnly: true,
  };
}
