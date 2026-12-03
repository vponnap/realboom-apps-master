/** One field of the published sign-up form (Rider_OnboardingService schema). API data: its label is shown as sent. */
export interface RegisterField {
  key: string;
  label: string;
  type: 'TEXT' | 'NUMBER' | 'DATE' | 'SELECT' | 'CHECKBOX' | 'DOCUMENT' | 'PHONE' | 'EMAIL' | 'CURRENCY';
  required?: boolean;
  options?: string[];
  pattern?: string;
  patternErrorMessage?: string;
  minValue?: number;
  maxValue?: number;
  minLength?: number;
  maxLength?: number;
}

export interface RegisterStep {
  key: string;
  title: string;
  fields: RegisterField[];
}

export interface RegisterSchema {
  version: number;
  steps: RegisterStep[];
}

/** Rider_OnboardingService response envelope. */
export interface OnboardingEnvelope<T> {
  status: boolean;
  data?: T;
  message?: string;
  errorCode?: string;
}

/** The part of a submission this app reads. */
export interface RegisterSubmission {
  id: string;
  status: string;
  rejectionReason?: string | null;
}

/** The answers of the form: a text, a number or a yes/no per field key. */
export type RegisterAnswers = Record<string, string | number | boolean>;

/** The email-code check's answer. */
export interface VerificationResult {
  verificationToken: string;
}

/** What the sign-up screens keep between steps (memory only: a refresh starts the form again). */
export interface RegisterProgress {
  submissionId: string;
  email: string;
  answers: RegisterAnswers;
}
