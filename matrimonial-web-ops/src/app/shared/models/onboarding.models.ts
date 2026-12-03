import { RouOnboardingStep } from 'rou-shared-lib';

/** Envelope Rider_OnboardingService wraps every answer in. */
export interface OnboardingEnvelope<T> {
  status: boolean;
  data?: T;
  message?: string;
  errorCode?: string;
}

/** The published form for an onboarding type, as `GET /onboarding/{type}/active-schema` returns it. */
export interface OnboardingSchema {
  id: string;
  typeCode: string;
  version: number;
  status: string;
  definition?: { steps?: RouOnboardingStep[] };
}
