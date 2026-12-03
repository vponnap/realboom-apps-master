import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';

/**
 * Presence-only check against the shared 'access_token' key -- IMS has no session/login of its
 * own to validate against (see auth-interceptor.ts). Only relevant when this app bootstraps
 * standalone; the host's own auth guard already gates /inventory/** when federated.
 */
export const authGuard: CanActivateFn = () => {
  const router = inject(Router);
  if (localStorage.getItem('access_token')) {
    return true;
  }
  router.navigate(['/dashboard']);
  return false;
};
