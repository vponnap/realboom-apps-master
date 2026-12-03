import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs/operators';
import { SHELL_I18N } from './shell.constants';

/**
 * The signed-in shell (ported, simplified, from Rider_Web layout): sidebar, header and the routed screen. On wide
 * screens the sidebar can collapse to an icon rail; on small screens it is an off-canvas drawer opened from the
 * header's menu button and closed on navigation.
 */
@Component({
  selector: 'app-layout',
  templateUrl: './layout.html',
  styleUrl: './layout.scss',
  standalone: false,
})
export class Layout implements OnInit {
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly i18n = SHELL_I18N;
  collapsed = false;
  mobileOpen = false;

  ngOnInit(): void {
    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => (this.mobileOpen = false));
  }

  toggleSidebar(): void {
    this.collapsed = !this.collapsed;
  }

  openMobile(): void {
    this.mobileOpen = true;
  }

  closeMobile(): void {
    this.mobileOpen = false;
  }
}
