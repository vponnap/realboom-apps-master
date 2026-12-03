import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';

import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth-service';

/**
 * Standalone local development only. Inside Rider_Web the host's own interceptor already puts the
 * session's Bearer token on every request, so the federated remote registers no interceptor.
 * Stand-alone there is no host, so this adds the same stored UAM token - to matrimonial-api and UAM calls
 * only, never to another origin - unless the request already carries one.
 */
export const authInterceptorFn: HttpInterceptorFn = (req, next) => {
  const ours = req.url.startsWith(environment.apiUrl) || req.url.startsWith(environment.uamApiUrl);
  if (!ours || req.headers.has('Authorization')) {
    return next(req);
  }
  const token = inject(AuthService).getToken();
  return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req);
};
