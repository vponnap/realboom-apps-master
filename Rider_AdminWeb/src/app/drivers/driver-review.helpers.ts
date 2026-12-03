import {
  DRIVER_ACCOUNT_DECISION_PRIVILEGES, DRIVER_NO_VALUE, DRIVER_REVIEW_DECISIONS, DRIVER_REVIEW_DECISION_PRIVILEGES,
} from './drivers.constants';
import { DriverReviewDecision } from './drivers.models';

/** `fullName` -> `Full name`: the applicant's answers arrive keyed by field name, not by label. */
export function humaniseField(key: string): string {
  const spaced = key.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/[_-]+/g, ' ').trim().toLowerCase();
  return spaced.charAt(0).toUpperCase() + spaced.slice(1);
}

/** An answer as the reviewer reads it: text as is, a list joined, anything structured as compact JSON, empty as a dash. */
export function displayAnswer(value: unknown): string {
  if (value === undefined || value === null || value === '') return DRIVER_NO_VALUE;
  if (Array.isArray(value)) return value.length ? value.map((item) => displayAnswer(item)).join(', ') : DRIVER_NO_VALUE;
  return typeof value === 'object' ? JSON.stringify(value) : String(value);
}

/** A file size for people: 980 B, 12.3 KB, 4.1 MB; a dash when unknown. */
export function formatBytes(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined || bytes < 0) return DRIVER_NO_VALUE;
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

/**
 * The decisions this reviewer may take, in the order they are offered: on an open review approve, return and reject, each
 * with its own privilege; on a driver account without a review only approve and reject (the driver's own calls).
 */
export function allowedDecisions(hasReview: boolean, can: (privilege: string) => boolean): DriverReviewDecision[] {
  const privileges: Partial<Record<DriverReviewDecision, string>> = hasReview ? DRIVER_REVIEW_DECISION_PRIVILEGES : DRIVER_ACCOUNT_DECISION_PRIVILEGES;
  return DRIVER_REVIEW_DECISIONS.filter((decision) => {
    const privilege = privileges[decision];
    return !!privilege && can(privilege);
  });
}
