import { Component, EventEmitter, Output, inject } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouThemeService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { filter, map, startWith } from 'rxjs/operators';
import { User } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { SHELL_I18N } from '../shell.constants';
import { findNavItemForUrl } from '../nav-items.utils';

/**
 * The shell's top bar: the current screen's title (the label of the menu link matching the URL), the mobile menu
 * button, theme toggle, language switcher, the signed-in user's name and "Log out" (confirmed first). Logging out
 * here is an explicit sign-out, so it revokes the session at UAM.
 */
@Component({
  selector: 'app-header',
  templateUrl: './header.html',
  styleUrl: './header.scss',
  standalone: false,
})
export class Header {
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly translate = inject(TranslateService);

  readonly theme = inject(RouThemeService);
  readonly branding = inject(BrandingService).branding;
  /** Translation keys of the shell (a getter, so the template always reads the shared constant). */
  get i18n(): typeof SHELL_I18N {
    return SHELL_I18N;
  }

  readonly user$: Observable<User | null> = this.auth.user$;

  @Output() readonly menuClick = new EventEmitter<void>();

  /** Translation key of the current screen's title, or null to show the brand name. */
  readonly titleKey$: Observable<string | null> = this.router.events.pipe(
    filter((e) => e instanceof NavigationEnd),
    map(() => this.router.url),
    startWith(this.router.url),
    map((url) => findNavItemForUrl(url)?.labelKey ?? null),
  );

  displayName(user: User | null): string {
    return user?.name || user?.email || '';
  }

  initial(user: User | null): string {
    return this.displayName(user).charAt(0).toUpperCase();
  }

  /** Asks first, then signs out (revoking the session at UAM) and opens the login page. */
  logout(): void {
    const t = (key: string) => this.translate.instant(key, { appName: this.branding.appName });
    this.dialog
      .confirm({
        title: t(SHELL_I18N.logoutConfirmTitle),
        message: t(SHELL_I18N.logoutConfirmMessage),
        icon: 'bi-box-arrow-right',
        variant: 'danger',
        confirmText: t(SHELL_I18N.logout),
        cancelText: t(SHELL_I18N.cancel),
      })
      .subscribe((confirmed) => {
        if (confirmed) {
          this.auth.logout();
        }
      });
  }
}
