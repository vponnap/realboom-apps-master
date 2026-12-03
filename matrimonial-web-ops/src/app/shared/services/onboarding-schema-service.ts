import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { RouOnboardingStep } from 'rou-shared-lib';
import { Observable, map } from 'rxjs';

import { environment } from '../../../environments/environment';
import { OnboardingEnvelope, OnboardingSchema } from '../models/onboarding.models';

/** The service answered, but there is no usable form (not published, or it has no steps). */
export class OnboardingSchemaEmptyError extends Error {
  constructor(message?: string) {
    super(message ?? 'No active onboarding schema');
    this.name = 'OnboardingSchemaEmptyError';
  }
}

/**
 * Reads a published onboarding form from Rider_OnboardingService (through the gateway). The runtime
 * `active-schema` leaf is public, so no extra headers are needed; the answer is `{ status, data, message }`.
 */
@Injectable({ providedIn: 'root' })
export class OnboardingSchemaService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.onboardingApiUrl;

  /** The steps of the active form for an onboarding type; an unpublished or empty form is an error. */
  getActiveSteps(type: string): Observable<RouOnboardingStep[]> {
    return this.http.get<OnboardingEnvelope<OnboardingSchema>>(`${this.base}/${type}/active-schema`).pipe(
      map((envelope) => {
        const steps = envelope.data?.definition?.steps ?? [];
        if (!envelope.status || steps.length === 0) {
          throw new OnboardingSchemaEmptyError(envelope.message);
        }
        return steps;
      }),
    );
  }
}
