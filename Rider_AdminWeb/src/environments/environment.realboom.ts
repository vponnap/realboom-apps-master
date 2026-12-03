export const environment = {
  production: false,
  apiUrl: 'https://ops.pasupukumkuma.net/api/v1',
  gatewayUrl: 'https://ops.pasupukumkuma.net/api',
  adminApiUrl: 'https://ops.pasupukumkuma.net/api/v1',
  /** Country a phone number without a country code is read in, and the one the phone field starts on (ISO 3166 alpha-2). */
  defaultPhoneCountry: 'IN',
  /** Currency (ISO 4217) money fields start on when an amount names none: the organization's currency for this deployment. */
  defaultCurrency: 'INR',
  wsUrl: 'https://ops.pasupukumkuma.net/api/v1/nms/in-app/ws',
  paymentApiUrl: 'https://ops.pasupukumkuma.net/api/v1/admin/payment',
  // Rider_PricingService through the gateway's rider-pricing route (geo zones live there).
  pricingApiUrl: 'https://ops.pasupukumkuma.net/api/v1/pricing',
  bookingApiUrl: 'https://ops.pasupukumkuma.net/api/bookings/booking',
  onboardingApiUrl: 'https://ops.pasupukumkuma.net/api/v1/onboarding',
  // Rider_TrainService / Rider_WorkflowService / Rider_ConfigService through the gateway (RouteConfig prefixes
  // /api/v1/train|workflow|config; the controller's own first segment follows, e.g. {trainApiUrl}/train/admin/bookings,
  // {workflowApiUrl}/workflow/change-requests, {configApiUrl}/config/settings). Deliberately NOT under apiUrl
  // (/api/v1): the auth interceptor clears the session on any 401 from a URL starting with apiUrl, and a token
  // problem with these services must not log the admin out (see docs/ADMIN_FOUNDATION.md, G22).
  trainApiUrl: 'https://ops.pasupukumkuma.net/api/v1/train',
  workflowApiUrl: 'https://ops.pasupukumkuma.net/api/v1/workflow',
  configApiUrl: 'https://ops.pasupukumkuma.net/api/v1/config',
  // Rider_RideService through the gateway (/api/v1/ride/** -> /api/v1/**), e.g. {rideApiUrl}/sos/search.
  rideApiUrl: 'https://ops.pasupukumkuma.net/api/v1/ride',
  // Rider_LocationService through the gateway (/api/v1/location/**), e.g. {locationApiUrl}/location/drivers/live.
  locationApiUrl: 'https://ops.pasupukumkuma.net/api/v1/location',
  // Rider_CustomerService through the gateway (/api/v1/customer/** -> /api/v1/**), e.g. {customerApiUrl}/admin/customers.
  customerApiUrl: 'https://ops.pasupukumkuma.net/api/v1/customer',
  nmsOrigin: 'https://ops.pasupukumkuma.net',
  nmsBaseUrl: 'https://ops.pasupukumkuma.net/api/v1/nms',
  // Maps: 'google' draws Google Maps once a key is given; with no key, or if Google cannot load, OpenStreetMap is used.
  // The Jenkins build writes the browser key (credential realboom_prod_google_maps_web_key) in here; keep it empty in Git.
  map: { provider: 'google', googleMapsApiKey: '' },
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
