import { withNativeFederation, shareAll } from '@angular-architects/native-federation-v4/config';

// Remote name and exposed key ('./FoodRoutes') are what Rider_Web's app-routing-module.ts names:
// loadRemoteModule('railcab-food', './FoodRoutes').then(m => m.FoodRemoteEntryModule)
// (see src/app/remote-entry/food-remote-entry-module.ts).
export default withNativeFederation({
  name: 'railcab-food',

  exposes: {
    './FoodRoutes': './src/app/remote-entry/food-remote-entry-module.ts',
  },

  shared: {
    ...shareAll(
      { singleton: true, strictVersion: true, requiredVersion: 'auto', build: 'package' },
      {
        overrides: {
          // Same overrides as Rider_Web's own federation.config.mjs: @angular/core and @angular/platform-browser must be
          // full singletons (including secondaries) across host and remote.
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
