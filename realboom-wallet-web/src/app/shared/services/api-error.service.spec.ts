import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService } from 'rou-shared-lib';
import { vi } from 'vitest';
import { FALLBACK_ERROR_KEY } from '../constants/api-errors.constants';
import { ApiErrorService } from './api-error.service';

describe('ApiErrorService', () => {
  const notifier = { error: vi.fn() };
  let service: ApiErrorService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        { provide: TranslateService, useValue: { instant: (key: string) => `t(${key})` } },
        { provide: RouNotificationService, useValue: notifier },
      ],
    });
    service = TestBed.inject(ApiErrorService);
  });
  afterEach(() => {
    notifier.error.mockClear();
    TestBed.resetTestingModule();
  });

  it('normalises our own error, an HttpErrorResponse and anything else', () => {
    const ours = { message: 'm', status: 400 };
    expect(service.toError(ours)).toBe(ours);
    expect(service.toError(new HttpErrorResponse({ status: 409, error: { message: 'dup' } }))).toMatchObject({ status: 409, message: 'dup' });
    expect(service.toError(new Error('boom'))).toEqual({ message: 'boom', status: 0 });
    expect(service.toError('weird')).toEqual({ message: '', status: 0 });
  });

  it('lists field errors, or none', () => {
    expect(service.fieldErrorsFor({ message: 'm', status: 422, fieldErrors: [{ field: 'a', message: 'b' }] })).toEqual([{ field: 'a', message: 'b' }]);
    expect(service.fieldErrorsFor(new Error('x'))).toEqual([]);
  });

  it('shows a deliberate server business message as sent', () => {
    expect(service.messageFor({ message: 'Insufficient float', status: 409 })).toBe('Insufficient float');
    expect(service.messageFor({ message: 'Not here', status: 404 })).toBe('Not here');
  });

  it('translates validation failures instead of showing the server text', () => {
    expect(service.messageFor({ message: 'bad', status: 422, errorCode: 'VALIDATION_ERROR' })).toMatch(/^t\(/);
    expect(service.messageFor({ message: 'bad', status: 400, fieldErrors: [{ field: 'a', message: 'b' }] })).toMatch(/^t\(/);
  });

  it('translates server failures and network errors, and uses the screen fallback for unknown ones', () => {
    expect(service.messageFor({ message: 'stack trace', status: 503 })).toMatch(/^t\(/);
    expect(service.messageFor({ message: '', status: 0 })).toMatch(/^t\(/);
    expect(service.messageFor({ message: 'x', status: 418 }, 'screen.loadError')).toBe('t(screen.loadError)');
    expect(service.messageFor({ message: '', status: 418 })).toBe(`t(${FALLBACK_ERROR_KEY})`);
    expect(service.messageFor({ message: 'x', status: 599 })).toMatch(/^t\(/);
  });

  it('toasts the message it returns', () => {
    const shown = service.notify({ message: 'Frozen', status: 409 });
    expect(shown).toBe('Frozen');
    expect(notifier.error).toHaveBeenCalledWith('Frozen');
    expect(service.notify({ message: 'x', status: 418 }, 'screen.err')).toBe('t(screen.err)');
  });
});
