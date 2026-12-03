import { bootstrapApplication } from "@angular/platform-browser";

// Standalone (local development) entry. Inside Rider_Web this file is not used: the host loads the remote through the
// federation entry (federation.config.mjs -> FoodRemoteEntryModule). zone.js comes from the build's `polyfills`, not an import
// here, so the host's single copy is the one used.
void Promise.all([import("./app/app.component"), import("./app/app.config")]).then(
  ([{ AppComponent }, { appConfig }]) => {
    bootstrapApplication(AppComponent, appConfig).catch((err) => console.error(err));
  },
);
