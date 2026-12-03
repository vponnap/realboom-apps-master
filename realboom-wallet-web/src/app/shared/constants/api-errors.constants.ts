/** HTTP status -> translation key (adminShared.errors.*) for the generic, user-facing text. */
export const HTTP_STATUS_ERROR_KEYS: Readonly<Record<number, string>> = {
  0: 'walletAdminShared.errors.network',
  400: 'walletAdminShared.errors.badRequest',
  401: 'walletAdminShared.errors.unauthorized',
  403: 'walletAdminShared.errors.forbidden',
  404: 'walletAdminShared.errors.notFound',
  409: 'walletAdminShared.errors.conflict',
  422: 'walletAdminShared.errors.badRequest',
  429: 'walletAdminShared.errors.rateLimited',
  500: 'walletAdminShared.errors.server',
  502: 'walletAdminShared.errors.unavailable',
  503: 'walletAdminShared.errors.unavailable',
  504: 'walletAdminShared.errors.unavailable',
};

/** Service `errorCode` -> translation key; checked before the HTTP status. */
export const ERROR_CODE_KEYS: Readonly<Record<string, string>> = {
  VALIDATION_ERROR: 'walletAdminShared.errors.validation',
};

export const FALLBACK_ERROR_KEY = 'walletAdminShared.errors.unknown';

/**
 * Statuses whose server message is a deliberate business message ("Booking is already refunded") and is
 * shown as-is; for anything else the translated generic text is shown. API data is never translated.
 */
export const SERVER_MESSAGE_STATUSES: readonly number[] = [400, 404, 409, 422, 200];
