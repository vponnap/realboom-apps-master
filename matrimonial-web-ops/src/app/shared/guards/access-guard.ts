import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateChildFn, Router, UrlTree } from '@angular/router';
import { ROU_PERMISSION_PRIVILEGES, RouPrivilegeAccessService } from 'rou-shared-lib';

import { AuthService, SESSION_ENDED_ROUTE } from '../services/auth-service';
import { PORTAL_LANDINGS, ROUTE_PERMISSION_DATA_KEY } from './access.constants';

/** URL segments of the route that carries this guard, e.g. ['matrimony'] when the host mounts the portal there. */
function guardedBaseSegments(childRoute: ActivatedRouteSnapshot): string[] {
  const owner = childRoute.pathFromRoot.find((route) =>
    route.routeConfig?.canActivateChild?.includes(accessGuard),
  );
  return (owner ?? childRoute.root).pathFromRoot.flatMap((route) => route.url.map((s) => s.path));
}

/**
 * Child-route guard for the portal's content routes. Access is decided by privileges only, never by role names: a route
 * carrying `data.permission` (a screen key of ROU_PERMISSION_PRIVILEGES, the same key as the host menu) opens when the
 * user holds one of that screen's privileges; a route without one (a section parent, the user's own settings) is open to
 * any signed-in user. Someone without the privilege goes to the first landing they may open (HQ dashboard, then the
 * agent desk). When the saved privileges cannot decide (none saved yet, or an unmapped key) the screen opens and the
 * server decides, as it does for real on every call: this guard is a UX convenience only.
 * Redirects are built from the guarded route's own position, so they work under any host prefix.
 */
export const accessGuard: CanActivateChildFn = (childRoute): boolean | UrlTree => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const access = inject(RouPrivilegeAccessService);

  if (!auth.isAuthenticated()) {
    return router.createUrlTree([inject(SESSION_ENDED_ROUTE)]);
  }
  const permission = childRoute.routeConfig?.data?.[ROUTE_PERMISSION_DATA_KEY] as string | undefined;
  if (!permission || access.canOpen(permission, ROU_PERMISSION_PRIVILEGES) !== false) {
    return true;
  }
  const landing = PORTAL_LANDINGS.find((choice) => access.canOpen(choice.permission, ROU_PERMISSION_PRIVILEGES) === true);
  return landing
    ? router.createUrlTree(['/', ...guardedBaseSegments(childRoute), landing.path])
    : router.createUrlTree([inject(SESSION_ENDED_ROUTE)]);
};
