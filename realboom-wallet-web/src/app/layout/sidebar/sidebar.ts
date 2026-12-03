import { ChangeDetectorRef, Component, DestroyRef, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ROU_PRIVILEGES_CHANGED_EVENT } from 'rou-shared-lib';
import { fromEvent, merge } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { PrivilegeService } from '../../core/services/privilege.service';
import { NavItem, NavSection } from '../nav-items.constants';
import { SHELL_I18N } from '../shell.constants';
import { visibleNavSections } from '../nav-items.utils';

/**
 * The shell's menu: the Access, Configuration and Daily operations steps of {@link NAV_SECTIONS}, each link shown only when the
 * user may open its screen (re-checked whenever the privileges or the user change). A UI hint only: every screen
 * is also guarded by permissionGuard and every API call by the gateway.
 */
@Component({
  selector: 'app-sidebar',
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.scss',
  standalone: false,
})
export class Sidebar implements OnInit {
  private readonly privileges = inject(PrivilegeService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly branding = inject(BrandingService).branding;
  readonly i18n = SHELL_I18N;

  @Input() collapsed = false;
  @Input() mobileOpen = false;
  @Output() readonly toggleCollapse = new EventEmitter<void>();
  @Output() readonly closeMobile = new EventEmitter<void>();

  sections: NavSection[] = [];

  /** True when only icons are shown (collapsed on a wide screen; the mobile drawer always shows labels). */
  get rail(): boolean {
    return this.collapsed && !this.mobileOpen;
  }

  ngOnInit(): void {
    this.refresh();
    merge(fromEvent(window, ROU_PRIVILEGES_CHANGED_EVENT), this.auth.user$)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refresh());
  }

  trackSection(_: number, section: NavSection): string {
    return section.id;
  }

  trackItem(_: number, item: NavItem): string {
    return item.path;
  }

  private refresh(): void {
    this.sections = visibleNavSections((permission) => this.privileges.canAccess(permission));
    // Privilege and user changes arrive outside any template event, so tell change detection explicitly.
    this.cdr.markForCheck();
  }
}
