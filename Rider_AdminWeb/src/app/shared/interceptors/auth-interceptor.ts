import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { carriesPlatformToken, platformOrigins } from './auth-interceptor.helpers';

// Where the person's access token may be sent: this site and the platform's own servers, never a third party (see carriesPlatformToken).
const PLATFORM_ORIGINS = platformOrigins(environment, window.location.origin);

export const authInterceptorFn: HttpInterceptorFn = (req, next) => {
  const router = inject(Router);
  const token = localStorage.getItem('access_token');

  const authReq = token && carriesPlatformToken(req.url, PLATFORM_ORIGINS)
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;

  return next(authReq).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && token) {
        const url = req.url;
        const isAuthRoute = url.includes('/auth/login') || url.includes('/auth/refresh');
        const isAdminApiRequest = url.startsWith(environment.apiUrl);
        if (!isAuthRoute && isAdminApiRequest) {
          localStorage.removeItem('access_token');
          localStorage.removeItem('user_data');
          router.navigate(['/auth/login']);
        }
      }
      return throwError(() => err);
    }),
  );
};
