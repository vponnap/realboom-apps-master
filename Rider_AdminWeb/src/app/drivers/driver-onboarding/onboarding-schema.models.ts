/** Field types Rider_OnboardingService can author (its `FieldType` enum). */
export type OnboardingFieldType =
  | 'TEXT'
  | 'NUMBER'
  | 'DATE'
  | 'SELECT'
  | 'CHECKBOX'
  | 'DOCUMENT'
  | 'PHONE'
  | 'EMAIL'
  | 'CURRENCY';

/** One question of a published onboarding form. */
export interface OnboardingSchemaField {
  key: string;
  label: string;
  type: OnboardingFieldType;
  required: boolean;
  /** SELECT fields: the codes offered (the answer stored is the code). */
  options?: string[];
  /** SELECT fields: display name per option code (e.g. the vehicle type's name); a code without one is shown as itself. */
  optionLabels?: Record<string, string>;
  documentCategory?: string;
  /** DOCUMENT fields: the DMS document type whose file rules the onboarding service applies to the upload. */
  documentType?: string;
  pattern?: string;
  patternErrorMessage?: string;
  minValue?: number;
  maxValue?: number;
  minLength?: number;
  maxLength?: number;
}

export interface OnboardingSchemaStep {
  key: string;
  title: string;
  fields: OnboardingSchemaField[];
}

/** The published form for an onboarding type: `definition.steps` is what the page renders. */
export interface OnboardingSchema {
  id: string;
  typeCode: string;
  version: number;
  status: string;
  definition?: { steps?: OnboardingSchemaStep[] };
}

/** An applicant's saved answers; `status` is the submission lifecycle (IN_PROGRESS, SUBMITTED, ...). */
export interface OnboardingSubmission {
  id: string;
  typeCode: string;
  schemaVersion: number;
  status: string;
  answers: Record<string, unknown>;
  reference?: string;
  rejectionReason?: string;
  returnReason?: string;
  franchiseId?: string | null;
}

/** Answer value held by the form: text, number, boolean, or a DMS document id for DOCUMENT fields. */
export type OnboardingAnswer = string | number | boolean | null;

/** Envelope Rider_OnboardingService wraps every answer in. */
export interface OnboardingEnvelope<T> {
  status: boolean;
  data?: T;
  message?: string;
  errorCode?: string;
}

export interface OnboardingDocumentUpload {
  documentId: string;
}

/** What the active form is fitted to; each part is optional and sent only when known. */
export interface OnboardingSchemaScope {
  organizationCode?: string | null;
  /** City name (e.g. the chosen franchise's city). */
  city?: string | null;
}

/** An active driver franchise of the session's organization (`GET /admin/driver-franchise-options`). */
export interface DriverFranchiseOption {
  franchiseId: string;
  code: string;
  name: string;
  cityId: string | null;
  cityName: string | null;
}

/** A city the picker offers: the cities of the franchise options, once each. */
export interface DriverFranchiseCity {
  cityId: string;
  cityName: string;
}

/** Who is onboarding: staff choose the franchise (or company-run); a franchise owner onboards into their own franchise. */
export type DriverOnboardingMode = 'staff' | 'owner' | 'public';
