export const environment = {
  production: false,
  apiUrl: 'http://localhost:8080/api',
  uamApiUrl: 'http://localhost:9003/api/v1/uam',
  searchApiUrl: 'http://localhost:9116/api/v1/search',
  onboardingApiUrl: 'http://localhost:9101/api/v1/onboarding',
  /** The application codes of this deployment in UAM; staff add customers to the first one (list more to serve several applications). */
  applicationCodes: ['PASUPU_KUMKUMA_MATRIMONY_APP'],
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
