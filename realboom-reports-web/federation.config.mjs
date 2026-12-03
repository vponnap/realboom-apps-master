import { withNativeFederation, shareAll } from '@angular-architects/native-federation-v4/config';

// Remote name and exposed key ('./ReportsRoutes') are named by Rider_Web's call site in
// src/app/app-routing-module.ts: loadRemoteModule('railcab-reports', './ReportsRoutes').
// The exposed ReportsRemoteEntryModule (src/app/remote-entry/) holds the reports portal screens.
export default withNativeFederation({
  name: 'railcab-reports',

  exposes: {
    './ReportsRoutes': './src/app/remote-entry/reports-remote-entry-module.ts',
  },

  shared: {
    ...shareAll(
      { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package' },
      {
        overrides: {
          // Same as Rider_Web's federation.config.mjs: @angular/core must be a full singleton (including
          // secondaries) across host and remote, or Angular throws on "multiple instances of Angular".
          '@angular/core': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
          '@angular/platform-browser': { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package', includeSecondaries: { keepAll: true } },
        },
      },
    ),
  },

  // luckysheet / luckyexcel (spreadsheet preview) are UMD/global builds and cron-validator is CommonJS, all used only by this
  // remote: shared, they lose their named exports when the remote runs inside Rider_Web ("does not provide an export named
  // 'isValidCron'"). Skipping them bundles them into the remote instead.
  skip: ['luckysheet', 'luckyexcel', 'cron-validator'],

  features: {
    denseChunking: true,
  },
});
