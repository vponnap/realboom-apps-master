import { inject } from '@angular/core';
import { CanActivateFn, Router, ActivatedRouteSnapshot } from '@angular/router';
import { AuthService } from '../shared/services/auth-service';

export const permissionGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const permission = route.data['permission'] as string;

  if (!permission || auth.canAccess(permission)) {
    return true;
  }
  return router.createUrlTree(['/dashboard']);
};
