import { HttpInterceptorFn } from '@angular/common/http';
import { environment } from '../environments/environment';

/** localStorage key Rider_Web saves the access token under (the same key every Rider app reads). */
const HOST_ACCESS_TOKEN_KEY = 'access_token';

/**
 * Local-development only: sends the access token a developer pasted into localStorage to the gateway, which is what
 * Rider_Web's own interceptor does for the remote when it is hosted. Never used in the federated build.
 */
export const devSessionInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.gatewayUrl) || req.headers.has('Authorization')) {
    return next(req);
  }
  const token = localStorage.getItem(HOST_ACCESS_TOKEN_KEY);
  return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req);
};
