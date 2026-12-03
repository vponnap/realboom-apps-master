import { Injectable, inject } from '@angular/core';
import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import {
  ADMIN_WALLET_PERMISSION_KEYS,
  APP_ROUTES,
  AGENT_WALLET_PERMISSION_KEYS,
  LANDING_SCREENS,
  WALLET_PORTAL_PERMISSION_KEYS,
} from '../constants/wallet-access.constants';
import { environment } from '../../../environments/environment';
import { walletPath } from '../utils/wallet-host';
import { PrivilegeService } from './privilege.service';
import { SessionStore } from './session-store.service';

/**
 * Who may use this portal at all: agents and wallet administrators only. A user is let in when their privileges
 * are loaded and they hold a code behind any agent key or any `view_wallet_*` key. There are no fixed role names:
 * until the privileges are loaded (or when UAM could not supply them) the answer is "no" (callers wait with
 * PrivilegeService.ensureLoaded first).
 * A UI hint only: the gateway checks every wallet API call.
 */
@Injectable({ providedIn: 'root' })
export class WalletAccessService {
  private readonly privileges = inject(PrivilegeService);
  private readonly session = inject(SessionStore);

  /** True when the user may open the screen behind this wallet permission key. Unknown keys are denied. */
  canOpen(permissionKey: string): boolean {
    if (this.privileges.isLoaded) {
      const required = ROU_PERMISSION_PRIVILEGES[permissionKey];
      return !!required && this.privileges.hasAny(required);
    }
    return false;
  }

  isAgent(): boolean {
    return AGENT_WALLET_PERMISSION_KEYS.some((key) => this.canOpen(key));
  }

  isAdmin(): boolean {
    return ADMIN_WALLET_PERMISSION_KEYS.some((key) => this.canOpen(key));
  }

  /** True when the signed-in user may use this portal. */
  isAllowed(): boolean {
    return this.session.isAuthenticated() && WALLET_PORTAL_PERMISSION_KEYS.some((key) => this.canOpen(key));
  }

  /**
   * Where a signed-in user starts: the first screen in {@link LANDING_SCREENS} they may open (admin screens first,
   * then agent screens), or null when they may open none.
   */
  landingPath(): string | null {
    if (!this.session.isAuthenticated()) return null;
    // With the Wallet home switched on, everyone who may use the portal starts there; it is just links to the same screens.
    if (environment.walletHome && this.isAllowed()) return walletPath(`/${APP_ROUTES.home}`);
    const screen = LANDING_SCREENS.find((s) => this.canOpen(s.permission));
    return screen ? walletPath(screen.path) : null;
  }
}
