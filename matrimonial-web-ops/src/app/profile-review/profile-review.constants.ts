import { RouCommonTableColumn } from 'rou-shared-lib';

import { EMPTY_CELL } from '../shared/constants/table-cell.constants';
import { OpsProfile, ReviewStatus } from '../shared/models/models';
import { ageFromDateOfBirth } from '../shared/utils/dates';
import { cellText } from '../shared/utils/table-cells';

/** Resolves a translation key (TranslateService.instant) - a function type so these constants stay framework-free. */
export type ProfileReviewTranslate = (key: string, params?: Record<string, unknown>) => string;

export const PROFILE_REVIEW_NS = 'matrimonyOps.profileReview';

/** Translation keys for the review status codes; the code itself is what the API speaks. */
export const REVIEW_STATUS_LABEL_KEYS: Record<ReviewStatus, string> = {
  PENDING_REVIEW: `${PROFILE_REVIEW_NS}.reviewStatus.PENDING_REVIEW`,
  APPROVED: `${PROFILE_REVIEW_NS}.reviewStatus.APPROVED`,
  REJECTED: `${PROFILE_REVIEW_NS}.reviewStatus.REJECTED`,
};

export const PROFILE_REVIEW_EMPTY_MESSAGE_KEY = `${PROFILE_REVIEW_NS}.empty`;
export const PROFILE_REVIEW_LOAD_FAILED_KEY = `${PROFILE_REVIEW_NS}.loadFailed`;

/** Translation keys for the approve/reject confirmation flows (shared by the list row actions and the detail dialog). */
export const PROFILE_REVIEW_CONFIRM_KEYS = {
  approve: {
    title: `${PROFILE_REVIEW_NS}.confirm.approve.title`,
    message: `${PROFILE_REVIEW_NS}.confirm.approve.message`,
    confirmLabel: `${PROFILE_REVIEW_NS}.confirm.approve.confirmLabel`,
    notesLabel: `${PROFILE_REVIEW_NS}.confirm.approve.notesLabel`,
  },
  reject: {
    title: `${PROFILE_REVIEW_NS}.confirm.reject.title`,
    message: `${PROFILE_REVIEW_NS}.confirm.reject.message`,
    confirmLabel: `${PROFILE_REVIEW_NS}.confirm.reject.confirmLabel`,
    notesLabel: `${PROFILE_REVIEW_NS}.confirm.reject.notesLabel`,
  },
} as const;

export const PROFILE_REVIEW_TOAST_KEYS = {
  approved: `${PROFILE_REVIEW_NS}.toast.approved`,
  rejected: `${PROFILE_REVIEW_NS}.toast.rejected`,
  approveFailed: `${PROFILE_REVIEW_NS}.toast.approveFailed`,
  rejectFailed: `${PROFILE_REVIEW_NS}.toast.rejectFailed`,
  detailFailed: `${PROFILE_REVIEW_NS}.toast.detailFailed`,
} as const;

/**
 * Translates an enum/status code through `<prefix>.<CODE>`; when the catalogue has no entry for the
 * code (a new backend value) the raw code is shown instead of the key.
 */
export function translateCode(t: ProfileReviewTranslate, prefix: string, code: string): string {
  const key = `${prefix}.${code}`;
  const label = t(key);
  return label === key ? code : label;
}

export function createProfileReviewColumns(t: ProfileReviewTranslate): RouCommonTableColumn<OpsProfile>[] {
  return [
    { key: 'fullName', label: t(`${PROFILE_REVIEW_NS}.columns.name`) },
    {
      key: 'dateOfBirth',
      label: t(`${PROFILE_REVIEW_NS}.columns.ageGender`),
      render: (profile) =>
        t(`${PROFILE_REVIEW_NS}.ageGender`, {
          age: ageFromDateOfBirth(profile.dateOfBirth),
          gender: t(`${PROFILE_REVIEW_NS}.gender.${profile.gender === 'FEMALE' ? 'FEMALE' : 'MALE'}`),
        }),
    },
    {
      key: 'city',
      label: t(`${PROFILE_REVIEW_NS}.columns.location`),
      render: (profile) => [profile.city, profile.state].filter((part) => !!part).join(', ') || EMPTY_CELL,
    },
    {
      key: 'community',
      label: t(`${PROFILE_REVIEW_NS}.columns.community`),
      render: (profile) => cellText(profile.community),
    },
    {
      key: 'reviewStatus',
      label: t(`${PROFILE_REVIEW_NS}.columns.status`),
      render: (profile) => {
        const key = REVIEW_STATUS_LABEL_KEYS[profile.reviewStatus];
        return key ? t(key) : profile.reviewStatus;
      },
    },
  ];
}

/** Privilege codes (privilege.json) that unlock the actions on the profile review screen and its detail dialog. */
export const PROFILE_REVIEW_PRIVILEGES = {
  approve: 'MATRIMONY_PROFILE_APPROVE',
  reject: 'MATRIMONY_PROFILE_REJECT',
  /** Payment history shown in the detail dialog (GET /ops/payments/profile/{profileId}). */
  paymentsList: 'MATRIMONY_PAYMENT_PROFILE_LIST',
} as const;

/** Any one of these makes the row-actions column worth showing. */
export const PROFILE_REVIEW_ROW_ACTION_PRIVILEGES: readonly string[] = [
  PROFILE_REVIEW_PRIVILEGES.approve,
  PROFILE_REVIEW_PRIVILEGES.reject,
];
