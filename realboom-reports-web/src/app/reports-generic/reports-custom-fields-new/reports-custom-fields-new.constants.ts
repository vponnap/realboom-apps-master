import { REPORTS_HOST_BASE } from '../../core/constants/reports-access.constants';

/** The custom field form, inside the mount prefix of Rider_Web (the id is appended). */
export const CUSTOM_FIELD_FORM_ROUTE_PREFIX = REPORTS_HOST_BASE + '/reports-custom-fields/';

/** Translation keys of the toasts the custom field screens raise. */
export const CUSTOM_FIELD_TOAST_KEYS = {
  apiFailed: 'reports.customFields.toasts.apiFailed',
  retrieve: 'reports.customFields.toasts.retrieve',
  updateSuccessful: 'reports.customFields.toasts.updateSuccessful',
  savedSuccessfully: 'reports.customFields.toasts.savedSuccessfully',
  productNamesFailed: 'reports.customFields.toasts.productNamesFailed',
  collectionsFailed: 'reports.customFields.toasts.collectionsFailed',
  fieldsFailed: 'reports.customFields.toasts.fieldsFailed',
  fieldsRetrieved: 'reports.customFields.toasts.fieldsRetrieved',
  unexpectedError: 'reports.customFields.toasts.unexpectedError',
} as const;
