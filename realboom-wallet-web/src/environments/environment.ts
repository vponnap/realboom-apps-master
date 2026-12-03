/**
 * RealBoom Wallet web -- production (default build configuration).
 * Gateway host copied from Rider_Web's matching environment file. Every API call goes through the
 * Rider_ApiGateway; the wallet service is reached on its /api/v1/wallet route.
 */
export const environment = {
  production: true,
  gatewayUrl: 'https://rider.thebridaldesire.com/api',
  uamApiUrl: 'https://rider.thebridaldesire.com/api/v1/uam',
  walletApiUrl: 'https://rider.thebridaldesire.com/api/v1/wallet',
  // Per-deployment branding (app name, logo, tagline) fetched at startup by BrandingService.
  // Opens the task-based Wallet home as the default landing. Off: users land on their first screen, exactly as before.
  // The Wallet home screen itself is always reachable at /home.
  walletHome: false,
  configFile: 'assets/config/default/default.json',
};
