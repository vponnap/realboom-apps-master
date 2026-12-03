import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_PERMISSION_PRIVILEGES, RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { REPORTS_HOST_DENIED_PATH, REPORTS_NO_ACCESS_KEY } from '../../remote-entry/reports-remote.constants';
import { ROUTE_PERMISSION_DATA_KEY } from '../constants/reports-access.constants';

/**
 * Lets the user in when the privileges Rider_Web saved at sign-in open the screen behind `data.permission`
 * (ROU_PERMISSION_PRIVILEGES). Otherwise it names the missing privileges in a toast and sends the user to the host's
 * landing page. When no privileges are saved (an older session) the screen opens, as everywhere else in the platform:
 * the gateway stays the real gate. Rider_Web has already waited for the privileges before it mounts this portal.
 */
export const permissionGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const permission = route.data[ROUTE_PERMISSION_DATA_KEY] as string | undefined;
  if (!permission) {
    return true;
  }
  const decision = inject(RouPrivilegeAccessService).canOpen(permission, ROU_PERMISSION_PRIVILEGES);
  if (decision !== false) {
    return true;
  }
  const needed = ROU_PERMISSION_PRIVILEGES[permission] ?? [];
  inject(RouNotificationService).error(
    inject(TranslateService).instant(REPORTS_NO_ACCESS_KEY, { codes: needed.join(', ') || permission }),
  );
  return inject(Router).createUrlTree([REPORTS_HOST_DENIED_PATH]);
};
