import { Component } from '@angular/core';

import { HOST_ACCESS_TOKEN_KEY, HOST_USER_KEY } from '../shared/services/host-session.constants';

/**
 * Standalone (local development) only: the portal has no sign-in, so without a Rider_Web session in
 * localStorage there is nothing to show. Inside Rider_Web this screen is never mounted.
 */
@Component({
  selector: 'app-session-required',
  standalone: false,
  template: `
    <main class="session-required">
      <h1>{{ 'matrimonyOps.shared.sessionRequired.title' | translate }}</h1>
      <p>{{ 'matrimonyOps.shared.sessionRequired.intro' | translate }}</p>
      <ul>
        <li>
          {{ 'matrimonyOps.shared.sessionRequired.tokenKey' | translate }} <code>{{ tokenKey }}</code>
        </li>
        <li>
          {{ 'matrimonyOps.shared.sessionRequired.userKey' | translate }} <code>{{ userKey }}</code>
        </li>
      </ul>
      <p>{{ 'matrimonyOps.shared.sessionRequired.outro' | translate }}</p>
    </main>
  `,
  styles: `
    .session-required {
      max-width: 560px;
      margin: 15vh auto;
      padding: 0 16px;
    }
  `,
})
export class SessionRequired {
  readonly tokenKey = HOST_ACCESS_TOKEN_KEY;
  readonly userKey = HOST_USER_KEY;
}
