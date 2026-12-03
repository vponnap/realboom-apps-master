/** HTTP status -> translation key (adminShared.errors.*) for the generic, user-facing text. */
export const HTTP_STATUS_ERROR_KEYS: Readonly<Record<number, string>> = {
  0: 'adminShared.errors.network',
  400: 'adminShared.errors.badRequest',
  401: 'adminShared.errors.unauthorized',
  403: 'adminShared.errors.forbidden',
  404: 'adminShared.errors.notFound',
  409: 'adminShared.errors.conflict',
  422: 'adminShared.errors.badRequest',
  429: 'adminShared.errors.rateLimited',
  500: 'adminShared.errors.server',
  502: 'adminShared.errors.unavailable',
  503: 'adminShared.errors.unavailable',
  504: 'adminShared.errors.unavailable',
};

/** Service `errorCode` -> translation key; checked before the HTTP status. */
export const ERROR_CODE_KEYS: Readonly<Record<string, string>> = {
  VALIDATION_ERROR: 'adminShared.errors.validation',
};

export const FALLBACK_ERROR_KEY = 'adminShared.errors.unknown';

/**
 * Statuses whose server message is a deliberate business message ("Booking is already refunded") and is
 * shown as-is; for anything else the translated generic text is shown. API data is never translated.
 */
export const SERVER_MESSAGE_STATUSES: readonly number[] = [400, 404, 409, 422, 200];
