import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs/operators';
import { LOGOUT_REASONS } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';
import { WalletAccessService } from '../services/wallet-access.service';
import { deniedPath } from '../utils/wallet-host';

/**
 * Lets in anyone who may use any part of this portal (an agent, a head, or an administrator): for screens that are
 * not behind one permission, such as the Wallet home, whose cards are each limited to what the person may open.
 */
export const portalGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const access = inject(WalletAccessService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) {
    return auth.loginUrl();
  }
  return auth.ensurePrivileges().pipe(
    map(() => {
      if (access.isAllowed()) {
        return true;
      }
      const host = deniedPath();
      if (host) {
        return router.parseUrl(host);
      }
      auth.clearSession();
      return auth.loginUrl(LOGOUT_REASONS.accessDenied);
    }),
  );
};
