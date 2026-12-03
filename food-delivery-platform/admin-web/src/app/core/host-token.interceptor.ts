import { HttpInterceptorFn } from "@angular/common/http";
import { HOST_ACCESS_TOKEN_KEY } from "./food-admin.constants";
import { isFoodApiRequest } from "./food-api";

/** The portal's access token (written by Rider_Web at sign-in), or null when there is none or storage is unavailable. */
export function readHostToken(): string | null {
  try {
    return localStorage.getItem(HOST_ACCESS_TOKEN_KEY);
  } catch {
    return null;
  }
}

/**
 * Puts the portal's UAM access token on calls to the food API. Calls to any other address pass through untouched, so the token
 * is never sent anywhere else (the console shares a page with Rider_Web), and a call that already carries an Authorization
 * header keeps it. The host owns the session, so there is no refresh here: when the host signs out or renews, the next call
 * simply reads the new value.
 */
export const hostTokenInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isFoodApiRequest(request.url) || request.headers.has("Authorization")) return next(request);
  const token = readHostToken();
  return next(token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request);
};
