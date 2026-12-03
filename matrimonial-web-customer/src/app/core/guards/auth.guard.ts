import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { CHANGE_PASSWORD_PATH } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';

/** Route data flag of the one screen a member with a temporary password may open: the one where they replace it. */
export const ALLOW_TEMPORARY_PASSWORD = 'allowTemporaryPassword';

/**
 * Lets a signed-in user through; anyone else goes to the login page. A member who signed in with a temporary password may open
 * only the change-password screen (inside the normal shell, so the app does not look like they were signed out) until they have
 * chosen their own password; every other page sends them there.
 */
export const authGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  if (!auth.isAuthenticated()) {
    return auth.loginUrl();
  }
  const mustChange = !!auth.currentUser?.mustChangePassword;
  return mustChange && !route.data?.[ALLOW_TEMPORARY_PASSWORD] ? inject(Router).parseUrl(CHANGE_PASSWORD_PATH) : true;
};
