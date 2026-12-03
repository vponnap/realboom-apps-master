import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../shared/ui/ui.constants';
import { DriverReviewDecision } from './drivers.models';

/** Columns of the drivers list (`adminDrivers.table.*`); each cell's text is built by the component. */
export const DRIVER_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'nameAndPhone', labelKey: 'adminDrivers.table.nameAndPhone' },
  { key: 'vehicle', labelKey: 'adminDrivers.table.vehicle' },
  { key: 'vendor', labelKey: 'adminDrivers.table.vendor' },
  { key: 'bgv', labelKey: 'adminDrivers.table.bgv' },
  { key: 'status', labelKey: 'adminDrivers.table.status' },
];

/** The review-step column, shown on the KYC Pending tab only (`adminDrivers.table.reviewStep`). */
export const DRIVER_REVIEW_COLUMN = { key: 'reviewStep', labelKey: 'adminDrivers.table.reviewStep' } as const;

/** Onboarding type of a driver, and the onboarding service's open-reviews list (privilege ONBOARDING_ADMIN_REVIEW_LIST). */
export const DRIVER_ONBOARDING_TYPE_CODE = 'DRIVER';
export const DRIVER_REVIEWS_PATH = '/admin/onboarding-reviews';
export const DRIVER_REVIEWS_PRIVILEGE = 'ONBOARDING_ADMIN_REVIEW_LIST';
/** Where an open review is worked: the Workflow screen's task list (an applicant with no driver account has no driver page). */
export const DRIVER_REVIEW_TASKS_URL = '/workflow/tasks';

/** Headline tiles above the drivers list, in order. */
export type DriverStatId = 'total' | 'kycPending' | 'active' | 'suspended';
export const DRIVER_STAT_CARDS: readonly { id: DriverStatId; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { id: 'total', labelKey: 'adminDrivers.stats.total', icon: 'bi-person-badge-fill', tone: 'blue' },
  { id: 'kycPending', labelKey: 'adminDrivers.stats.kycPending', icon: 'bi-clock-history', tone: 'orange' },
  { id: 'active', labelKey: 'adminDrivers.stats.activeThisPage', icon: 'bi-check-circle-fill', tone: 'green' },
  { id: 'suspended', labelKey: 'adminDrivers.stats.suspendedThisPage', icon: 'bi-slash-circle-fill', tone: 'purple' },
];

/**
 * Translation-key maps for the Drivers screen. Values are `adminDrivers.*` keys (see
 * src/assets/i18n/{lang}.json); API enum codes stay untouched and are only mapped to a display key.
 */

/** Driver document categories in Rider_DMS (owner = driver id): the four Rider_DispatchService /
 *  AdminAPI DriverDocumentType uses plus the two admin driver onboarding files. */
export const DRIVER_DMS_CATEGORIES: ReadonlyArray<{ category: string; labelKey: string }> = [
  { category: 'driver-license', labelKey: 'adminDrivers.docs.drivingLicence' },
  { category: 'driver-rc', labelKey: 'adminDrivers.docs.rc' },
  { category: 'driver-insurance', labelKey: 'adminDrivers.docs.insurance' },
  { category: 'driver-profile_photo', labelKey: 'adminDrivers.docs.profilePhoto' },
  { category: 'driver-aadhaar', labelKey: 'adminDrivers.docs.aadhaar' },
  { category: 'driver-pan', labelKey: 'adminDrivers.docs.pan' },
];

/** Upper-cased driver / KYC status code -> display label key. */
export const DRIVER_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  REGISTERED: 'adminDrivers.status.registered',
  DOCS_UPLOADED: 'adminDrivers.status.docsUploaded',
  UNDER_REVIEW: 'adminDrivers.status.underReview',
  DOCS_REJECTED: 'adminDrivers.status.docsRejected',
  DOCS_VERIFIED: 'adminDrivers.status.docsVerified',
  BGV_IN_PROGRESS: 'adminDrivers.status.bgvInProgress',
  ACTIVE: 'adminDrivers.status.active',
  SUSPENDED: 'adminDrivers.status.suspended',
  REJECTED: 'adminDrivers.status.rejected',
  INACTIVE: 'adminDrivers.status.inactive',
  DEPOSIT_PENDING: 'adminDrivers.status.depositPending',
  AUTO_APPROVED: 'adminDrivers.status.autoApproved',
  PENDING: 'adminDrivers.status.pending',
};

/** Lower-cased BGV status code -> display label key. */
export const BGV_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  cleared: 'adminDrivers.bgv.cleared',
  completed: 'adminDrivers.bgv.completed',
  pending: 'adminDrivers.bgv.pending',
  unknown: 'adminDrivers.bgv.unknown',
};

/**
 * Badge colour per lower-cased BGV status: cleared by an admin or completed by onboarding (every review step approved) is
 * done; unknown means onboarding could not be asked just now. Anything else is still to do.
 */
export const BGV_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  cleared: 'success',
  completed: 'success',
  unknown: 'neutral',
};

/** Lower-cased document status code -> display label key. */
export const DOC_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  uploaded: 'adminDrivers.docStatus.uploaded',
  pending: 'adminDrivers.docStatus.pending',
};

/** Normalised (lower-case, underscores) document type -> display label key. */
export const DOC_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  adhar: 'adminDrivers.docs.aadhaar',
  aadhar: 'adminDrivers.docs.aadhaar',
  aadhaar: 'adminDrivers.docs.aadhaar',
  pan: 'adminDrivers.docs.pan',
  licence: 'adminDrivers.docs.drivingLicence',
  license: 'adminDrivers.docs.drivingLicence',
  driving_licence: 'adminDrivers.docs.drivingLicence',
  driving_license: 'adminDrivers.docs.drivingLicence',
  driver_license: 'adminDrivers.docs.drivingLicence',
  rc: 'adminDrivers.docs.rc',
  insurance: 'adminDrivers.docs.insurance',
  profile_pic: 'adminDrivers.docs.profilePhoto',
  profile_photo: 'adminDrivers.docs.profilePhoto',
};

/** Name of the route parameter carrying the driver id on the driver page. */
export const DRIVER_DETAIL_ID_PARAM = 'id';

/** Text shown for a value the API did not return. */
export const DRIVER_NO_VALUE = '—';

/** Reason recorded when a driver is suspended from the admin screens. */
export const DRIVER_SUSPEND_REASON = 'Suspended from admin panel';

/** Rows requested per page on the drivers list by default. */
export const DRIVER_DEFAULT_PAGE_SIZE = 20;

/** Badge colour per upper-cased driver / KYC status. Unknown codes fall back to neutral. */
export const DRIVER_STATUS_TONES: Readonly<Record<string, StatusTone>> = {
  REGISTERED: 'neutral',
  DOCS_UPLOADED: 'info',
  UNDER_REVIEW: 'warning',
  DOCS_REJECTED: 'danger',
  DOCS_VERIFIED: 'info',
  BGV_IN_PROGRESS: 'warning',
  DEPOSIT_PENDING: 'warning',
  PENDING: 'warning',
  ACTIVE: 'success',
  AUTO_APPROVED: 'success',
  SUSPENDED: 'danger',
  REJECTED: 'danger',
  INACTIVE: 'neutral',
};

/** Statuses that count as "waiting for a KYC decision". */
export const DRIVER_KYC_PENDING_STATUSES: ReadonlySet<string> = new Set(['UNDER_REVIEW', 'DOCS_UPLOADED']);

/** Width of the KYC review dialog opened from the KYC Pending tab. */
export const DRIVER_REVIEW_DIALOG_WIDTH = '860px';

/** The onboarding service's admin submission detail (answers and documents) and its review decision calls, under onboardingApiUrl. */
export const DRIVER_SUBMISSIONS_PATH = '/admin/onboarding-submissions';

/** The call each decision makes on an open review (`/admin/onboarding-reviews/{submissionId}/<segment>`). */
export const DRIVER_REVIEW_DECISION_SEGMENTS: Readonly<Record<DriverReviewDecision, string>> = {
  APPROVED: 'approve',
  REJECTED: 'reject',
  RETURNED: 'return',
};

/** The privilege behind each decision on an open review (privilege.json; "return" sits under the onboarding admin wildcard). */
export const DRIVER_REVIEW_DECISION_PRIVILEGES: Readonly<Record<DriverReviewDecision, string>> = {
  APPROVED: 'ONBOARDING_ADMIN_REVIEW_APPROVE',
  REJECTED: 'ONBOARDING_ADMIN_REVIEW_REJECT',
  RETURNED: 'RIDER_ONBOARDING_ADMIN_ACCESS',
};

/** A driver account with no open review is decided with the driver's own approve / reject (no "return" there). */
export const DRIVER_ACCOUNT_DECISION_PRIVILEGES: Readonly<Partial<Record<DriverReviewDecision, string>>> = {
  APPROVED: 'ADMIN_DRIVER_APPROVE',
  REJECTED: 'ADMIN_DRIVER_REJECT',
};

/** Decisions in the order they are offered. */
export const DRIVER_REVIEW_DECISIONS: readonly DriverReviewDecision[] = ['APPROVED', 'RETURNED', 'REJECTED'];

/** Decisions that need a note: the applicant (or the record) must say why. */
export const DRIVER_DECISIONS_NEEDING_NOTE: ReadonlySet<DriverReviewDecision> = new Set(['REJECTED', 'RETURNED']);

/** Answers shown before the reviewer expands the list. */
export const DRIVER_REVIEW_ANSWER_PREVIEW = 8;

/** How long a document's temporary address stays valid after it was opened in a new tab. */
export const DRIVER_DOCUMENT_URL_LIFETIME_MS = 60_000;

/**
 * Linking an existing driver (one approved before franchises) to a franchise from the driver page (Rider_FranchiseService
 * `/admin/{franchiseId}/drivers`). The picker lists the organization's active ride franchises through the onboarding
 * service's franchise options (the same list staff onboarding uses).
 */
export const DRIVER_FRANCHISE_LINK_PRIVILEGES = {
  link: 'FRANCHISE_ADMIN_DRIVER_CREATE',
  unlink: 'FRANCHISE_ADMIN_DRIVER_DELETE',
  options: 'DRIVER_ONBOARDING_FRANCHISE_LIST',
} as const;

/** HTTP statuses the link answers with their own message: the driver rides for another franchise / is not in that franchise. */
export const DRIVER_FRANCHISE_LINK_STATUS = { otherFranchise: 409, notInFranchise: 404 } as const;

/** The franchise service's admin drivers path of one franchise. */
export const driverFranchiseDriversPath = (franchiseId: string): string =>
  `/admin/${encodeURIComponent(franchiseId)}/drivers`;
