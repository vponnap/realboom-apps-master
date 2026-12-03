import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { ERROR_CODE_KEYS, FALLBACK_ERROR_KEY, HTTP_STATUS_ERROR_KEYS, SERVER_MESSAGE_STATUSES } from '../constants/api-errors.constants';
import { FieldError, UnwrappedError } from '../models/api-envelopes.models';
import { isUnwrappedError, toUnwrappedError } from '../utils/envelope.util';
import { RouNotificationService } from 'rou-shared-lib';

/**
 * Turns whatever a screen's `error:` handler receives (an {@link UnwrappedError} from EnvelopeHttpService, an
 * HttpErrorResponse from another client, anything else) into a translated, user-facing text and a toast.
 *
 * Text rules: a deliberate server business message (HTTP 400/404/409/422, or `success:false` answered with 200)
 * is shown as sent -- API data is never translated; everything else (network, 401/403, 429, 5xx, validation
 * lists, unknown) gets the translated `walletAdminShared.errors.*` text. Pass `fallbackKey` for a screen-specific
 * "could not load X" message that replaces the generic unknown text.
 */
@Injectable({ providedIn: 'root' })
export class ApiErrorService {
  private readonly translate = inject(TranslateService);
  private readonly notifier = inject(RouNotificationService);

  /** Normalises any thrown value. */
  toError(err: unknown): UnwrappedError {
    if (isUnwrappedError(err)) return err;
    if (err instanceof HttpErrorResponse) return toUnwrappedError(err.status, err.error);
    return { message: err instanceof Error ? err.message : '', status: 0 };
  }

  /** Field-level validation failures to bind onto a form, if the service sent any. */
  fieldErrorsFor(err: unknown): FieldError[] {
    return this.toError(err).fieldErrors ?? [];
  }

  /** The translated (or server business) message for `err`. */
  messageFor(err: unknown, fallbackKey: string = FALLBACK_ERROR_KEY): string {
    const e = this.toError(err);
    const isValidation = e.errorCode === 'VALIDATION_ERROR' || (e.fieldErrors?.length ?? 0) > 0;
    if (!isValidation && e.message && SERVER_MESSAGE_STATUSES.includes(e.status)) return e.message;

    const key =
      (e.errorCode ? ERROR_CODE_KEYS[e.errorCode] : undefined) ??
      HTTP_STATUS_ERROR_KEYS[e.status] ??
      (e.status >= 500 ? HTTP_STATUS_ERROR_KEYS[500] : undefined) ??
      fallbackKey;
    return this.translate.instant(key);
  }

  /** Shows the error as a toast and returns the text shown. */
  notify(err: unknown, fallbackKey: string = FALLBACK_ERROR_KEY): string {
    const message = this.messageFor(err, fallbackKey);
    this.notifier.error(message);
    return message;
  }
}
