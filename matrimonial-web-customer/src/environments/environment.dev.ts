/**
 * RealBoom Matrimony (customer web) -- dev build configuration (the dev server, https://dev.pasupukumkuma.net).
 * Every API call goes through the Rider_ApiGateway: UAM for sign-in (X-Application-Code: PASUPU_KUMKUMA_MATRIMONY_APP) and
 * matrimonial-api on its /api/v1/matrimony route (the same bases the Flutter app uses).
 */
export const environment = {
  production: false,
  gatewayUrl: 'https://dev.pasupukumkuma.net/api',
  /** Country a phone number without a country code is read in, and the one the phone field starts on (ISO 3166 alpha-2). */
  defaultPhoneCountry: 'IN',
  uamApiUrl: 'https://dev.pasupukumkuma.net/api/v1/uam',
  matrimonyApiUrl: 'https://dev.pasupukumkuma.net/api/v1/matrimony',
  /** Rider_NMS in-app notifications (the bell and the notifications page). */
  nmsApiUrl: 'https://dev.pasupukumkuma.net/api/v1/nms',
  /** Rider_WalletService: the member's credit balance and history. */
  walletApiUrl: 'https://dev.pasupukumkuma.net/api/v1/wallet',
  // Per-deployment branding (app name, logo, tagline) fetched at startup by BrandingService.
  /**
   * The application codes members of this deployment may hold in UAM, preferred first. Sign-in names the first one; a member
   * onboarded under another listed code is refused for it and signed in with the next (the one that worked is remembered).
   */
  applicationCodes: ['PASUPU_KUMKUMA_MATRIMONY_APP'],
  configFile: 'assets/config/realboom/realboom.json',
};
