import { HttpErrorResponse, HttpInterceptorFn } from "@angular/common/http";
import { inject } from "@angular/core";
import { MatSnackBar } from "@angular/material/snack-bar";
import { catchError, throwError } from "rxjs";
import { FOOD_ACCESS_DENIED_MESSAGE } from "./food-admin.constants";
import { isFoodApiRequest } from "./food-api";

/**
 * Shows a message for a failed call to the food API. A 401 or 403 means the food API does not accept the portal's session: the
 * message says so and the console stays where it is (it never signs the user out or moves the host). Failures of any other
 * call are left to whoever made it.
 */
export const errorInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isFoodApiRequest(request.url)) return next(request);
  const snack = inject(MatSnackBar);
  return next(request).pipe(
    catchError((error: HttpErrorResponse) => {
      const denied = error.status === 401 || error.status === 403;
      snack.open(
        denied
          ? FOOD_ACCESS_DENIED_MESSAGE
          : error.status === 429
            ? "Too many requests. Please retry shortly."
            : (error.error?.message ?? "The request could not be completed."),
        "Dismiss",
        { duration: denied ? 10000 : 5000 },
      );
      return throwError(() => error);
    }),
  );
};
