import { withNativeFederation, shareAll } from '@angular-architects/native-federation-v4/config';

// Remote name and exposed key ('./AdminRoutes') are fixed by Rider_Web's existing
// app-routing-module.ts call site: loadRemoteModule('railcab-admin', './AdminRoutes') — see
// src/app/remote-entry/admin-remote-entry-module.ts for the exposed AdminRemoteEntryModule.
export default withNativeFederation({
  name: 'railcab-admin',

  exposes: {
    './AdminRoutes': './src/app/remote-entry/admin-remote-entry-module.ts',
    './PublicDriverOnboarding': './src/app/drivers/driver-onboarding/public-driver-onboarding-module.ts',
  },

  shared: {
    ...shareAll(
      { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package' },
      {
        overrides: {
          // Matches Rider_Web's own federation.config.mjs — @angular/core must be a full
          // singleton (including secondaries) across host and remote or Angular throws on
          // "multiple instances of Angular" at runtime once both are loaded in one page.
          '@angular/core': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
          '@angular/platform-browser': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
        },
      },
    ),
  },

  // leaflet (live fleet map) is only used by this remote and is a CommonJS/UMD build that cannot be shared as a
  // federation module: shared, it loses its named exports (`L.map`, `L.tileLayer`) when the remote runs inside
  // Rider_Web. Skipping it bundles it into the remote instead.
  skip: ['leaflet'],

  features: {
    denseChunking: true,
  },
});
