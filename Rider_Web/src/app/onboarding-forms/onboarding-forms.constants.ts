import { FieldType, SchemaStatus } from './onboarding-forms.models';

/** Badge classes come from the global theme (rou-shared-lib styles). */
export const STATUS_BADGE_CLASS: Record<SchemaStatus, string> = {
  DRAFT: 'badge-gray',
  PUBLISHED: 'badge-success',
  ARCHIVED: 'badge-danger',
};

export const FIELD_TYPES: FieldType[] = [
  'TEXT', 'NUMBER', 'DATE', 'SELECT', 'CHECKBOX', 'DOCUMENT', 'PHONE', 'EMAIL', 'CURRENCY',
];

export const FIELD_TYPE_ICONS: Record<FieldType, string> = {
  TEXT: 'bi-fonts',
  NUMBER: 'bi-123',
  DATE: 'bi-calendar3',
  SELECT: 'bi-list-ul',
  CHECKBOX: 'bi-check-square',
  DOCUMENT: 'bi-file-earmark-text',
  PHONE: 'bi-telephone',
  EMAIL: 'bi-envelope',
  CURRENCY: 'bi-currency-rupee',
};

export const FALLBACK_FIELD_TYPE_ICON = 'bi-question-circle';

/** Type codes the backend's DefaultOnboardingSeeder seeds a built-in default definition for. */
export const TYPES_WITH_DEFAULT_DEFINITION: readonly string[] = ['CUSTOMER', 'DRIVER'];

/** Onboarding type code and field/step key shape: starts with a letter, then letters/digits/underscores. */
export const IDENTIFIER_PATTERN = /^[a-zA-Z][a-zA-Z0-9_]*$/;

export const STEP_KEY_PREFIX = 'step_';

export const DATE_LOCALE_FALLBACK = 'en';

/** Privileges (privilege.json names) that allow changing a type's review requirement; any one is enough. */
export const REQUIRES_REVIEW_PRIVILEGES: readonly string[] = ['ONBOARDING_ADMIN_TYPE_REQUIRES_REVIEW_UPDATE', 'RIDER_ONBOARDING_ADMIN_ACCESS'];

/** Longest custom pattern a field may have; the onboarding service enforces the same limit. */
export const MAX_FIELD_PATTERN_LENGTH = 500;
