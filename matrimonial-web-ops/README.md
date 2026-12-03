# MatrimonialWebOps

This project was generated using [Angular CLI](https://github.com/angular/angular-cli) version 21.2.18.

## Development server

To start a local development server, run:

```bash
ng serve
```

Once the server is running, open your browser and navigate to `http://localhost:4200/`. The application will automatically reload whenever you modify any of the source files.

## Code scaffolding

Angular CLI includes powerful code scaffolding tools. To generate a new component, run:

```bash
ng generate component component-name
```

For a complete list of available schematics (such as `components`, `directives`, or `pipes`), run:

```bash
ng generate --help
```

## Building

To build the project run:

```bash
ng build
```

This will compile your project and store the build artifacts in the `dist/` directory. By default, the production build optimizes your application for performance and speed.

## Running unit tests

To execute unit tests with the [Vitest](https://vitest.dev/) test runner, use the following command:

```bash
ng test
```

## Running end-to-end tests

For end-to-end (e2e) testing, run:

```bash
ng e2e
```

Angular CLI does not come with an end-to-end testing framework by default. You can choose one that suits your needs.

## Additional Resources

For more information on using the Angular CLI, including detailed command references, visit the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.

## Running inside Rider_Web (native federation)

The portal is a native-federation remote: name `railcab-matrimony`, exposed `./MatrimonyRoutes` (`MatrimonyRemoteEntryModule`,
`src/app/remote-entry/`), mounted by Rider_Web at `/matrimony`. Rider_Web owns sign-in and the session; the portal reads the
host's `access_token` / `user_data` from localStorage and has no login, sidebar or header of its own.

- Build: `npm install` (needs `rou-shared-lib-0.0.1.tgz`, built by `Rider-angular-common/build.sh`), then `npx ng build`
  -> `dist/matrimonial-web-ops/browser/remoteEntry.json`. Deploy that folder and list its URL in Rider_Web's
  `public/federation.manifest.json` under `railcab-matrimony`.
- Standalone local development: `npm start` (port 4202). With no host, put a UAM access token (with the PASUPU_KUMKUMA_MATRIMONY_APP
  application) under `access_token` and the user record (`{"id","email","role"}`) under `user_data` in localStorage.
- Colours come from the shared theme (`rou-shared-lib` `[data-theme]` tokens); choose the theme in Rider_Web's profile page.
