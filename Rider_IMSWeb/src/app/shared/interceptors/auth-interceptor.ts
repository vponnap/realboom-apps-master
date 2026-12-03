import { HttpInterceptorFn } from '@angular/common/http';

/**
 * Only exercised when this app bootstraps standalone (its own AppModule, port 4202) -- when
 * loaded as the 'railcab-ims' federation remote under the host's /inventory/** routes, the host
 * (RailCabWeb) already attaches the bearer token via its own root-provided HttpClient
 * interceptor, since @angular/common is shared as a federation singleton.
 *
 * IMS itself owns no login/refresh endpoint (it's a pure OAuth2 resource server validating JWTs
 * issued by the Keycloak 'railcab' realm -- see SecurityConfig), so unlike AdminWeb's
 * auth-interceptor there is no token-refresh flow here: this just attaches whatever token is
 * already in storage under the same 'access_token' key the host/UAM login flow uses.
 */
export const authInterceptorFn: HttpInterceptorFn = (req, next) => {
  const token = localStorage.getItem('access_token');
  const authReq = token
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;
  return next(authReq);
};
