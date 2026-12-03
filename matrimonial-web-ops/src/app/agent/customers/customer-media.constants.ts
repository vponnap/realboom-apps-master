const NS = 'matrimonyOps.agent.customerMedia';

/** Privileges (exact names in privilege.json) behind the actions of the screen. */
export const CUSTOMER_MEDIA_PRIVILEGES = {
  photo: 'MATRIMONY_AGENT_CUSTOMER_PHOTO_CREATE',
  horoscope: 'MATRIMONY_AGENT_CUSTOMER_HOROSCOPE_CREATE',
  preference: 'MATRIMONY_AGENT_CUSTOMER_PREFERENCE_UPDATE',
} as const;

/** Query parameter that preselects the customer (set by the add-customer result). */
export const MEDIA_CUSTOMER_QUERY_PARAM = 'customer';

/** What the file pickers accept. */
export const PHOTO_ACCEPT = 'image/jpeg,image/png,image/webp';
export const HOROSCOPE_ACCEPT = 'application/pdf,image/jpeg,image/png';

/** Youngest age a preference may start at, as the API requires. */
export const MIN_PARTNER_AGE = 18;

export const CUSTOMER_MEDIA_KEYS = {
  chooseCustomer: `${NS}.errors.chooseCustomer`,
  chooseFile: `${NS}.errors.chooseFile`,
  ages: `${NS}.errors.ages`,
  failed: `${NS}.errors.failed`,
  photoAdded: `${NS}.toast.photoAdded`,
  duplicatePhoto: `${NS}.toast.duplicatePhoto`,
  horoscopeAdded: `${NS}.toast.horoscopeAdded`,
  preferenceSaved: `${NS}.toast.preferenceSaved`,
} as const;
