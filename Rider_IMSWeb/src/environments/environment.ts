export const environment = {
  production: true,
  // Same deployment host pattern as AdminWeb's environment.ts (35.154.15.238), IMS's own port
  // (Rider_IMS application.properties: server.port=9008, context-path=/api/ims) --
  // unconfirmed on this host until IMS is actually deployed there, adjust once known.
  imsApiUrl: 'http://35.154.15.238:9008/api/ims',
};
