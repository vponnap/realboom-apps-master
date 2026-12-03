import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { HOME_PATH } from '../constants/auth.constants';
import { AuthService } from '../services/auth.service';

/** For the login page: a member who is already signed in goes straight to their home page. */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated() ? router.parseUrl(HOME_PATH) : true;
};
