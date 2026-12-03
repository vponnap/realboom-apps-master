/**
 * RealBoom Wallet web -- development (ng serve, local gateway on 8999).
 * Gateway host copied from Rider_Web's matching environment file. Every API call goes through the
 * Rider_ApiGateway; the wallet service is reached on its /api/v1/wallet route.
 */
export const environment = {
  production: false,
  gatewayUrl: 'http://localhost:8999/api',
  uamApiUrl: 'http://localhost:8999/api/v1/uam',
  walletApiUrl: 'http://localhost:8999/api/v1/wallet',
  // Per-deployment branding (app name, logo, tagline) fetched at startup by BrandingService.
  // Opens the task-based Wallet home as the default landing. Off: users land on their first screen, exactly as before.
  // The Wallet home screen itself is always reachable at /home.
  walletHome: false,
  configFile: 'assets/config/default/default.json',
};
