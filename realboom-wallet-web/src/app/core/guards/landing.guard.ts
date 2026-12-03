import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs/operators';
import { LOGOUT_REASONS } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { deniedPath } from '../utils/wallet-host';
import { WalletAccessService } from '../services/wallet-access.service';

/**
 * For the empty path: never activates, it redirects. A signed-in user goes to their landing area (admin or agent);
 * a signed-in user with no wallet access has their session discarded locally; anyone else goes to the login page.
 */
export const landingGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const access = inject(WalletAccessService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) {
    return auth.loginUrl();
  }
  return auth.ensurePrivileges().pipe(
    map(() => {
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
