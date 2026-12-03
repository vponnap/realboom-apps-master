import { Component, Input } from '@angular/core';

/** Which of the account centre's screens is open. */
export type AccountCentreTab = 'profile' | 'preferences' | 'account';

/** The tab pills that tie the profile, partner preferences and account settings together as one account centre. */
@Component({
  selector: 'app-account-centre-tabs',
  standalone: false,
  template: `
    <nav class="centre-tabs" [attr.aria-label]="'customerApp.accountCentre.title' | translate">
      <a class="centre-tabs__item" [class.active]="active === 'profile'" routerLink="/profile">
        <i class="bi bi-person-lines-fill" aria-hidden="true"></i>{{ 'customerApp.accountCentre.tabs.profile' | translate }}
      </a>
      <a class="centre-tabs__item" [class.active]="active === 'preferences'" routerLink="/settings/preferences">
        <i class="bi bi-sliders" aria-hidden="true"></i>{{ 'customerApp.accountCentre.tabs.preferences' | translate }}
      </a>
      <a class="centre-tabs__item" [class.active]="active === 'account'" routerLink="/settings">
        <i class="bi bi-shield-lock" aria-hidden="true"></i>{{ 'customerApp.accountCentre.tabs.account' | translate }}
      </a>
    </nav>
  `,
})
export class AccountCentreTabs {
  @Input() active: AccountCentreTab = 'account';
}
