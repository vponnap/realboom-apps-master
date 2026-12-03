/**
 * RealBoom Reports web -- realboom deployment.
 * Gateway host copied from Rider_Web's matching environment file. Every API call goes through the
 * Rider_ApiGateway; the reports service is reached on its /api/v1/reports route (see docs/BACKEND_INTEGRATION.md).
 */
export const environment = {
  production: false,
  gatewayUrl: 'https://ops.pasupukumkuma.net/api',
  uamApiUrl: 'https://ops.pasupukumkuma.net/api/v1/uam',
  // Rider_ReportService through the gateway (`<host>/api/v1/reports/...`).
  reportsApiUrl: 'https://ops.pasupukumkuma.net/api/v1/reports',
};
