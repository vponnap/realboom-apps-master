import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs/operators';
import { LOGOUT_REASONS } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { WalletAccessService } from '../services/wallet-access.service';

/**
 * For the login page: an already signed-in user with wallet access goes straight to their landing area. A signed-in
 * user without access has their session discarded locally (no UAM logout) and sees the
 * login page with the access-denied reason.
 */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const access = inject(WalletAccessService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) {
    return true;
  }
  return auth.ensurePrivileges().pipe(
    map(() => {
      const landing = access.landingPath();
      if (landing) {
        return router.parseUrl(landing);
      }
      // Discard the tokens locally only: UAM logout would also sign the user out of their other apps.
      auth.clearSession();
      return auth.loginUrl(LOGOUT_REASONS.accessDenied);
    }),
  );
};
