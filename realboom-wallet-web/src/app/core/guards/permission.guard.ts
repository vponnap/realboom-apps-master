import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs/operators';
import { LOGOUT_REASONS } from '../constants/auth.constants';
import { ROUTE_PERMISSION_DATA_KEY } from '../constants/wallet-access.constants';
import { AuthService } from '../services/auth.service';
import { PrivilegeService } from '../services/privilege.service';
import { deniedPath } from '../utils/wallet-host';
import { WalletAccessService } from '../services/wallet-access.service';

/**
 * Lets the user in when they may open the screen behind route `data.permission` (waiting for the privileges on a
 * direct load). Otherwise sends them to their own landing area, or, when they may use no part of this portal,
 * discards their session locally (no UAM logout) and opens the login page. A landing route ('/admin', '/agent') must not itself carry a permission, or a
 * user denied it would be sent back to it.
 */
export const permissionGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const privileges = inject(PrivilegeService);
  const access = inject(WalletAccessService);
  const router = inject(Router);
  const permission = route.data[ROUTE_PERMISSION_DATA_KEY] as string | undefined;

  if (!auth.isAuthenticated()) {
    return auth.loginUrl();
  }
  return auth.ensurePrivileges().pipe(
    map(() => {
      if (!permission || privileges.canAccess(permission)) {
        return true;
      }
      const landing = access.landingPath();
      if (landing) {
        return router.parseUrl(landing);
      }
      // Inside Rider_Web the session is shared with every other screen: never discard it, just leave the portal.
      const host = deniedPath();
      if (host) {
        return router.parseUrl(host);
      }
      // Discard the tokens locally only: UAM logout would also sign the user out of their other apps.
      auth.clearSession();
      return auth.loginUrl(LOGOUT_REASONS.accessDenied);
    }),
  );
};
