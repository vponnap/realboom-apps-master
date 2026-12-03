import { withNativeFederation, shareAll } from '@angular-architects/native-federation-v4/config';

// Remote name and exposed key ('./MatrimonyRoutes') are named by Rider_Web's call site in
// src/app/app-routing-module.ts: loadRemoteModule('railcab-matrimony', './MatrimonyRoutes').
// The exposed MatrimonyRemoteEntryModule (src/app/remote-entry/) holds every portal screen under one parent.
export default withNativeFederation({
  name: 'railcab-matrimony',

  exposes: {
    './MatrimonyRoutes': './src/app/remote-entry/matrimony-remote-entry-module.ts',
  },

  shared: {
    ...shareAll(
      { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package' },
      {
        overrides: {
          // Same as Rider_Web's and Rider_AdminWeb's federation.config.mjs: @angular/core must be a full
          // singleton (including secondaries) across host and remote, or Angular throws on "multiple
          // instances of Angular" once both are loaded into one page.
          '@angular/core': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
          '@angular/platform-browser': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
        },
      },
    ),
  },

  features: {
    denseChunking: true,
  },
});
