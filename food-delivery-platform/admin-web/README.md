# Food Delivery Admin Web

Angular 21 operations console for the food delivery platform. It talks to the food backend API and runs in two ways:

- **Inside Rider_Web** (production): as a Native Federation **remote**. Rider_Web loads it with
  `loadRemoteModule('railcab-food', './FoodRoutes').then(m => m.FoodRemoteEntryModule)` and mounts it at `/food`
  (`federation.config.mjs`, `src/app/remote-entry/food-remote-entry-module.ts`). Rider_Web's page, menu and sign-in are used.
- **Standalone** (local development): `npm start` serves it on `http://localhost:4207`, mounted at the root.

## Sign-in

The console has **no sign-in of its own**. It uses the portal's session: it reads the UAM access token that Rider_Web stores in
`localStorage` under the key `access_token` (the same key the other remotes read) and sends it as `Authorization: Bearer <token>`
to the food API, and only to the food API (`environment.apiUrl`). There is no refresh: the host owns the session, and the token
is read again on every call. When the food API answers 401 or 403 the console shows a message and stays where it is.

**Standalone:** nobody signs in, so paste a token once. Sign in to the portal in another tab, copy the value of
`access_token` from its local storage, then in this app's browser console run
`localStorage.setItem('access_token', '<token>')` and reload.

## Run

1. Run the food backend (`food-delivery-platform/backend`) and make sure it accepts the portal's UAM token.
2. `npm install`, then `npm start`.
3. Set the site origin in `src/app/core/environment.ts` (`apiOrigin`). The API path (`/api/v1/food`) is in the same file and is served by
   the backend itself. The Jenkins job writes the real origin at build time through the `API_ORIGIN` Docker build argument.

## Build and test

- `npm run build` builds the app and the federation remote into `dist/admin-web/browser` (`remoteEntry.json` is the remote's manifest).
- `npm test` runs the unit tests (Vitest).

## How it stays out of the host's way

- **Base path:** links and redirects are built from one place (`src/app/core/food-navigation.ts`): `""` standalone, `/food` inside
  Rider_Web (`FOOD_MOUNT_PATH`). Change the mount in Rider_Web and `FOOD_MOUNT_PATH` together.
- **HTTP:** the console's `HttpClient` and interceptors are provided on its top route (`src/app/food.routes.ts`), so Rider_Web's own
  `HttpClient` is untouched and the token never goes to another address.
- **Styles:** every rule is scoped under `.food-admin` (`src/app/shell/food-shell.component.scss`); the fonts are added to the page
  by the console when it opens (`src/app/core/food-fonts.ts`). Inside the host the console fills the window below the host's header.

The sidebar exposes dashboard, restaurant, category, food, customer, order, payment, coupon, review, delivery-partner,
support-ticket, notification, reporting, analytics, audit-log and settings operations. List pages use server-side pagination/search
and support CSV export.
