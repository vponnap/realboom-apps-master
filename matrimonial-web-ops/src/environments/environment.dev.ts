export const environment = {
  production: true,
  apiUrl: 'https://ops-dev.pasupukumkuma.net/api/v1/matrimony',
  /** Rider_UAM through the gateway: staff accounts, roles and the directory live there, not in matrimony. */
  uamApiUrl: 'https://ops-dev.pasupukumkuma.net/api/v1/uam',
  /** Rider_SearchAPI through the gateway: list screens read the search index (elastic getall API) from here. */
  searchApiUrl: 'https://ops-dev.pasupukumkuma.net/api/v1/search',
  /** Rider_OnboardingService through the gateway: the onboarding form (schema) the agent's Add customer screen renders. */
  onboardingApiUrl: 'https://ops-dev.pasupukumkuma.net/api/v1/onboarding',
  /** The application codes of this deployment in UAM; staff add customers to the first one (list more to serve several applications). */
  applicationCodes: ['PASUPU_KUMKUMA_MATRIMONY_APP'],
  /** Country a phone number typed without a country code is read in, and the phone field's starting country. */
  defaultPhoneCountry: 'IN',
  /** Currency (ISO 4217) money fields start on when an amount names none: the organization's currency for this deployment. */
  defaultCurrency: 'INR',
  firebase: {
    apiKey: 'AIzaSyBwOLyYBoJi56Bs5DLGDCEfHvAZT1A0g7g',
    authDomain: 'gateway-2a04c.firebaseapp.com',
    projectId: 'gateway-2a04c',
    storageBucket: 'gateway-2a04c.firebasestorage.app',
    messagingSenderId: '60866980833',
    appId: '1:60866980833:web:6edbec16107824d62680a0',
    vapidKey: 'BDl1VxlnyJu4_Pp-b1wQpI44fvl5hjV71ktSHFCXQ1XxU58DgQHVRtr1tLRYTzHWVhMpl7QFhFrPkMGdw_E6IqQ',
  },
};
