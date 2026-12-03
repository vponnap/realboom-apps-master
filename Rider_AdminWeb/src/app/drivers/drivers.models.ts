import { RouAmount } from 'rou-shared-lib';

/** Driver shapes returned by the admin drivers API (snake and camel spellings both occur). */
export interface Driver {
  id?: string;
  driver_id?: string;
  fullName?: string;
  name?: string;
  phoneNumber?: string;
  phone_number?: string;
  phone?: string;
  preferredVehicleType?: string;
  vehicle_type?: string;
  vehicle_number?: string;
  currentVehicleId?: string;
  bgv_status?: string;
  status: string;
  approval_status?: string;
  is_kyc_pending?: boolean;
  kyc_status?: string;
  city?: string;
  email?: string;
  created_at?: string;
  createdAt?: string;
  vendor_id?: string;
  vendorId?: string;
  vendor_name?: string;
  vendorName?: string;
  vendorDriver?: boolean;
  /** Where this driver's (or applicant's) onboarding review stands in the workflow, when one is open. */
  review?: DriverReview;
  /** True for an applicant whose review is still open: no driver account exists yet, so there is no driver page. */
  reviewOnly?: boolean;
  documents?: any;
  documents_uploaded?: number;
  totalRides?: number;
  /** { code, value } (money stage 3). */
  totalEarnings?: RouAmount | null;
  rating?: number;
  [key: string]: any;
}

export interface DriverDetail {
  driver?: Driver;
  documents?: Record<string, DocumentInfo>;
  ai_check_results?: Record<string, AiCheckResult>;
  phone_number?: string;
  kyc_status?: string;
  vehicle_type?: string;
  vehicle_number?: string;
}

export interface DocumentInfo {
  url?: string;
  preview_url?: string;
  storage_url?: string;
  status?: string;
  uploaded?: boolean;
}

export interface AiCheckResult {
  valid: boolean;
}

export interface DriversResponse {
  content: Driver[];
  totalElements: number;
}

const KYC_PENDING_STATUSES = new Set(['UNDER_REVIEW', 'DOCS_UPLOADED']);

export function isKycPendingDriver(driver: Driver | undefined): boolean {
  if (!driver) return false;
  const status = (driver.status ?? '').toUpperCase();
  const kycStatus = (driver.kyc_status ?? '').toUpperCase();
  return (
    (driver.approval_status ?? '').toUpperCase() === 'PENDING' ||
    Boolean(driver.is_kyc_pending) ||
    KYC_PENDING_STATUSES.has(status) ||
    KYC_PENDING_STATUSES.has(kycStatus)
  );
}

/** One row of the onboarding service's open-reviews list (only the fields the drivers list uses). */
export interface OpenReviewItem {
  taskId?: string;
  /** The onboarding submission under review: what a decision is sent against. */
  submissionId?: string;
  stepName?: string;
  reference?: string;
  typeCode?: string;
  /** For a driver, the account id (the same id the drivers list uses). */
  subjectId?: string;
  /** What the applicant entered on the form, by field key. */
  answers?: Record<string, unknown>;
}

/** Where a driver's onboarding review stands: the workflow step it is waiting at and the submission's short reference. */
export interface DriverReview {
  stepName: string;
  reference: string;
  /** The submission the review decides; empty when the list did not give one (then the driver's own approve / reject apply). */
  submissionId?: string;
}

/** A decision on a KYC review, as the workflow names it: approve, reject, or send back to the applicant to fix. */
export type DriverReviewDecision = 'APPROVED' | 'REJECTED' | 'RETURNED';

/** One uploaded document of an onboarding submission (Rider_OnboardingService's document reference). */
export interface ReviewDocument {
  fieldKey: string;
  label: string;
  fileName: string | null;
  contentType: string | null;
  sizeBytes: number | null;
  /** false: the answer is not a stored document (an older app's placeholder); null: unknown. */
  stored?: boolean | null;
}

/** The onboarding submission behind an open review, as the admin submission detail returns it. */
export interface ReviewSubmission {
  id: string;
  reference?: string | null;
  status: string;
  answers: Record<string, unknown>;
  createdAt?: string;
  documents?: ReviewDocument[] | null;
}

/** What the review dialog closes with: a decision was saved, or the admin wants the driver's full page. */
export type DriverReviewDialogResult = 'decided' | 'openPage';
