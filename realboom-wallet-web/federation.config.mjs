import { withNativeFederation, shareAll } from '@angular-architects/native-federation-v4/config';

// Remote name and exposed key ('./WalletRoutes') are named by Rider_Web's call site in
// src/app/app-routing-module.ts: loadRemoteModule('railcab-wallet', './WalletRoutes').
// The exposed WalletRemoteEntryModule (src/app/remote-entry/) holds the agent and admin wallet screens.
export default withNativeFederation({
  name: 'railcab-wallet',

  exposes: {
    './WalletRoutes': './src/app/remote-entry/wallet-remote-entry-module.ts',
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

  features: {
    denseChunking: true,
  },
});
