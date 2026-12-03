import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { Toast, ToastService } from './toast-service';
import { ApiErrorService } from './api-error.service';
import { ERROR_CODE_KEYS, FALLBACK_ERROR_KEY, HTTP_STATUS_ERROR_KEYS } from '../constants/api-errors.constants';
import { UnwrappedError } from '../models/api-envelopes.models';

describe('ApiErrorService', () => {
  let service: ApiErrorService;
  let toasts: Toast[];

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    const translate = TestBed.inject(TranslateService);
    // Every key translates to "T(key)" so the assertions read the key that was chosen.
    const keys = [...Object.values(HTTP_STATUS_ERROR_KEYS), ...Object.values(ERROR_CODE_KEYS), FALLBACK_ERROR_KEY, 'adminShared.errors.custom'];
    translate.setTranslation('en', Object.fromEntries(keys.map((k) => [k, `T(${k})`])));
    translate.use('en');
    service = TestBed.inject(ApiErrorService);
    toasts = [];
    TestBed.inject(ToastService).toasts$.subscribe((t) => (toasts = t));
  });

  const err = (e: Partial<UnwrappedError>): UnwrappedError => ({ message: '', status: 0, ...e });

  it('shows a deliberate server business message as sent (400/404/409 and success:false with 200)', () => {
    expect(service.messageFor(err({ status: 409, message: 'Booking already refunded' }))).toBe('Booking already refunded');
    expect(service.messageFor(err({ status: 200, message: 'Nothing to sync' }))).toBe('Nothing to sync');
  });

  it('maps statuses to translated generic texts when there is no usable server message', () => {
    expect(service.messageFor(err({ status: 0 }))).toBe('T(adminShared.errors.network)');
    expect(service.messageFor(err({ status: 401, message: 'Unauthorized' }))).toBe('T(adminShared.errors.unauthorized)');
    expect(service.messageFor(err({ status: 403, message: 'Forbidden' }))).toBe('T(adminShared.errors.forbidden)');
    expect(service.messageFor(err({ status: 404 }))).toBe('T(adminShared.errors.notFound)');
    expect(service.messageFor(err({ status: 429 }))).toBe('T(adminShared.errors.rateLimited)');
    expect(service.messageFor(err({ status: 500, message: 'NullPointerException at x' }))).toBe('T(adminShared.errors.server)');
    expect(service.messageFor(err({ status: 503 }))).toBe('T(adminShared.errors.unavailable)');
    expect(service.messageFor(err({ status: 599 }))).toBe('T(adminShared.errors.server)');
  });

  it('uses the validation text (not the English server text) for validation failures', () => {
    const validation = err({ status: 400, message: 'Validation failed', errorCode: 'VALIDATION_ERROR', fieldErrors: [{ field: 'a', message: 'b' }] });
    expect(service.messageFor(validation)).toBe('T(adminShared.errors.validation)');
    expect(service.fieldErrorsFor(validation)).toEqual([{ field: 'a', message: 'b' }]);
    expect(service.fieldErrorsFor(new Error('x'))).toEqual([]);
  });

  it('uses the screen-specific fallback key for an unmapped status', () => {
    expect(service.messageFor(err({ status: 418 }), 'adminShared.errors.custom')).toBe('T(adminShared.errors.custom)');
    expect(service.messageFor(err({ status: 418 }))).toBe(`T(${FALLBACK_ERROR_KEY})`);
  });

  it('normalises an HttpErrorResponse and a plain Error', () => {
    const http = new HttpErrorResponse({ status: 404, error: { success: false, message: 'Booking 9 not found' } });
    expect(service.messageFor(http)).toBe('Booking 9 not found');
    expect(service.toError(new Error('boom'))).toEqual({ message: 'boom', status: 0 });
  });

  it('notify raises an error toast with the same text and returns it', () => {
    const shown = service.notify(err({ status: 403 }));
    expect(shown).toBe('T(adminShared.errors.forbidden)');
    expect(toasts.map((t) => ({ type: t.type, message: t.message }))).toEqual([{ type: 'error', message: 'T(adminShared.errors.forbidden)' }]);
  });
});
