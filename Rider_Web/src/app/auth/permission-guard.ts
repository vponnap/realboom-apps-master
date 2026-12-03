import { inject } from '@angular/core';
import { CanActivateFn, Router, ActivatedRouteSnapshot } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { map } from 'rxjs/operators';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';

/**
 * Lets the user in when they hold a privilege behind {@code data.permission}; otherwise sends them home and says which
 * privilege the screen needs, so a missing grant is something a person can see rather than a silent redirect.
 */
export const permissionGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const notify = inject(NotificationService);
  const translate = inject(TranslateService);
  const permission = route.data['permission'] as string;

  if (!permission) {
    return true;
  }
  // On a direct load the privileges may not have arrived yet; wait for them rather than deciding too early.
  return auth.ensurePrivileges().pipe(
    map(() => {
      if (auth.canAccess(permission)) {
        return true;
      }
      const needed = ROU_PERMISSION_PRIVILEGES[permission] ?? [];
      notify.error(translate.instant('shared.errors.noAccess', { codes: needed.join(', ') || permission }));
      return router.createUrlTree(['/today']);
    }),
  );
};
