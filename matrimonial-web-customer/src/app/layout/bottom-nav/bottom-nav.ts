import { Component, inject } from '@angular/core';
import { EngagementPolicyService } from '../../core/services/engagement-policy.service';
import { visibleNavItems } from '../nav-items.utils';
import { BOTTOM_NAV_ITEMS, NavItem } from '../nav-items.constants';
import { SHELL_I18N } from '../shell.constants';

/**
 * The phone layout's main navigation: the member's five main screens as a tab bar at the bottom of the screen, within thumb
 * reach. It is hidden on wider screens, where the sidebar is the menu.
 */
@Component({
  selector: 'app-bottom-nav',
  templateUrl: './bottom-nav.html',
  styleUrl: './bottom-nav.scss',
  standalone: false,
})
export class BottomNav {
  readonly i18n = SHELL_I18N;
  private readonly engagement = inject(EngagementPolicyService);

  constructor() {
    this.engagement.ensureLoaded();
  }

  get items(): readonly NavItem[] {
    const policy = this.engagement.policy();
    return visibleNavItems(BOTTOM_NAV_ITEMS, policy);
  }

  trackItem(_: number, item: NavItem): string {
    return item.path;
  }
}
