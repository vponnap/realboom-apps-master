/**
 * RealBoom Wallet web -- realboom deployment.
 * Gateway host: the staff portal's address, the same as Rider_Web's and AdminWeb's realboom environment (this app runs inside that portal as a federated remote, so its calls are same-origin and pass the portal's security policy). Every API call goes through the
 * Rider_ApiGateway; the wallet service is reached on its /api/v1/wallet route.
 */
export const environment = {
  production: false,
  gatewayUrl: 'https://ops.pasupukumkuma.net/api',
  uamApiUrl: 'https://ops.pasupukumkuma.net/api/v1/uam',
  walletApiUrl: 'https://ops.pasupukumkuma.net/api/v1/wallet',
  // Per-deployment branding (app name, logo, tagline) fetched at startup by BrandingService.
  // Opens the task-based Wallet home as the default landing. Off: users land on their first screen, exactly as before.
  // The Wallet home screen itself is always reachable at /home.
  walletHome: true,
  configFile: 'assets/config/realboom/realboom.json',
};
