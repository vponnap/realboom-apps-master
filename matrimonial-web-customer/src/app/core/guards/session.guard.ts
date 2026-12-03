import { inject } from '@angular/core';
import { CanActivateFn } from '@angular/router';
import { AuthService } from '../services/auth.service';

/** Needs a session and nothing more (the signed-in shell itself): anyone else goes to the login page. */
export const sessionGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isAuthenticated() ? true : auth.loginUrl();
};
