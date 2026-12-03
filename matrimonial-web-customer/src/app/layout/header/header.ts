import { Component, ElementRef, EventEmitter, HostListener, OnInit, Output, inject } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_THEME_CATALOG, RouAppDialogService, RouThemeId, RouThemeService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { filter, map, startWith } from 'rxjs/operators';
import { User } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { UNREAD_BADGE_MAX } from '../../features/notifications/notifications.constants';
import { NotificationsService } from '../../features/notifications/notifications.service';
import { SHELL_I18N } from '../shell.constants';
import { findNavItemForUrl, navItemLabelKey } from '../nav-items.utils';
import { EngagementPolicyService } from '../../core/services/engagement-policy.service';

/**
 * The shell's top bar: the current screen's title (the label of the menu link matching the URL), the mobile menu
 * button, a colour-theme picker, the notification bell, the language switcher and the member's profile menu (profile,
 * settings, plans, dark mode and "Log out", confirmed first). Logging out here is an explicit sign-out, so it revokes
 * the session at UAM.
 */
@Component({
  selector: 'app-header',
  templateUrl: './header.html',
  styleUrl: './header.scss',
  standalone: false,
})
export class Header implements OnInit {
  private readonly router = inject(Router);
  private readonly engagement = inject(EngagementPolicyService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(RouAppDialogService);
  private readonly translate = inject(TranslateService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  private readonly notifications = inject(NotificationsService);

  readonly theme = inject(RouThemeService);
  /** The colour themes of the shared library, offered in the picker. */
  readonly themes = ROU_THEME_CATALOG;
  /** Unread notifications, for the bell. */
  readonly unread$: Observable<number> = this.notifications.unread$;
  readonly branding = inject(BrandingService).branding;
  /** Translation keys of the shell (a getter, so the template always reads the shared constant). */
  get i18n(): typeof SHELL_I18N {
    return SHELL_I18N;
  }

  readonly user$: Observable<User | null> = this.auth.user$;

  @Output() readonly menuClick = new EventEmitter<void>();

  themeMenuOpen = false;
  userMenuOpen = false;

  /** Translation key of the current screen's title, or null to show the brand name. */
  readonly titleKey$: Observable<string | null> = this.router.events.pipe(
    filter((e) => e instanceof NavigationEnd),
    map(() => this.router.url),
    startWith(this.router.url),
    map((url) => {
      const item = findNavItemForUrl(url);
      return item ? navItemLabelKey(item, this.engagement.policy()) : null;
    }),
  );

  ngOnInit(): void {
    this.notifications.start();
  }

  /** The bell's badge text: the count, "99+" beyond the cap. */
  badge(count: number): string {
    return count > UNREAD_BADGE_MAX ? `${UNREAD_BADGE_MAX}+` : String(count);
  }

  displayName(user: User | null): string {
    return user?.name || user?.email || '';
  }

  initial(user: User | null): string {
    return this.displayName(user).charAt(0).toUpperCase();
  }

  trackTheme(_: number, theme: { id: string }): string {
    return theme.id;
  }

  toggleThemeMenu(): void {
    this.themeMenuOpen = !this.themeMenuOpen;
    this.userMenuOpen = false;
  }

  toggleUserMenu(): void {
    this.userMenuOpen = !this.userMenuOpen;
    this.themeMenuOpen = false;
  }

  selectTheme(id: RouThemeId): void {
    this.theme.setTheme(id);
    this.themeMenuOpen = false;
  }

  closeMenus(): void {
    this.themeMenuOpen = false;
    this.userMenuOpen = false;
  }

  /** A click anywhere outside the header closes the open menu. */
  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    if ((this.themeMenuOpen || this.userMenuOpen) && !this.host.nativeElement.contains(event.target as Node)) {
      this.closeMenus();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeMenus();
  }

  /** Asks first, then signs out (revoking the session at UAM) and opens the login page. */
  logout(): void {
    this.closeMenus();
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
