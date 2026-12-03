import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { ACCESS_TOKEN_STORAGE_KEY, APPLICATION_CODE, APPLICATION_CODE_HEADER } from '../constants/auth.constants';
import { AuthService } from './auth.service';

const UAM = environment.uamApiUrl;

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: Router, useValue: { createUrlTree: vi.fn(), navigateByUrl: vi.fn() } }],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  it('asks UAM to send a code, naming the member user type and the matrimony application', () => {
    let result: unknown;
    auth.sendOtp('phone', '+919876543210').subscribe((r) => (result = r));

    const req = http.expectOne(`${UAM}/identity/auth/phone/send-otp`);
    expect(req.request.headers.get(APPLICATION_CODE_HEADER)).toBe(APPLICATION_CODE);
    expect(req.request.body).toEqual({ requestObject: { phone: '+919876543210', userType: 'CUSTOMER' } });
    req.flush({ success: true, responseObject: { resendAfterSeconds: 45 } });
    expect(result).toEqual({ resendAfterSeconds: 45 });
  });

  it('stores the session when the code is right', () => {
    let outcome: unknown;
    auth.verifyOtp('email', 'a@b.com', '123456').subscribe((o) => (outcome = o));

    http.expectOne(`${UAM}/identity/auth/email/verify-otp`).flush({
      success: true,
      responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt', fullName: 'Asha', role: 'CUSTOMER' },
    });

    expect(outcome).toMatchObject({ kind: 'signedIn', user: { id: 'u1', name: 'Asha' } });
    expect(localStorage.getItem(ACCESS_TOKEN_STORAGE_KEY)).toBe('at');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('asks for the authenticator code when the account has MFA, and stores nothing yet', () => {
    let outcome: unknown;
    auth.verifyOtp('phone', '+919876543210', '123456').subscribe((o) => (outcome = o));

    http.expectOne(`${UAM}/identity/auth/phone/verify-otp`).flush({ success: true, responseObject: { mfaRequired: true } });

    expect(outcome).toMatchObject({ kind: 'mfaRequired' });
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('turns a refusal into a failure carrying UAM\'s own message', () => {
    let error: unknown;
    auth.verifyOtp('phone', '+919876543210', '000000').subscribe({ error: (e) => (error = e) });

    http.expectOne(`${UAM}/identity/auth/phone/verify-otp`).flush({ success: false, message: 'Invalid or expired code' });

    expect(error).toEqual({ error: { detail: 'Invalid or expired code', message: 'Invalid or expired code' } });
  });

  it('signs a member onboarded under another listed code in with it, and remembers that code', () => {
    const codes = ['PREFERRED', 'OTHER'];
    const config = environment as { applicationCodes: string[] };
    const original = config.applicationCodes;
    config.applicationCodes = codes;
    onTestFinished(() => { config.applicationCodes = original; });
    let outcome: unknown;
    auth.verifyOtp('email', 'a@b.com', '123456').subscribe((o) => (outcome = o));

    const first = http.expectOne(`${UAM}/identity/auth/email/verify-otp`);
    expect(first.request.headers.get(APPLICATION_CODE_HEADER)).toBe(codes[0]);
    first.flush({ success: false, message: 'You do not have access to this application' }, { status: 403, statusText: 'Forbidden' });

    const second = http.expectOne(`${UAM}/identity/auth/email/verify-otp`);
    expect(second.request.headers.get(APPLICATION_CODE_HEADER)).toBe(codes[1]);
    second.flush({ success: true, responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt', fullName: 'Asha', role: 'CUSTOMER' } });

    expect(outcome).toMatchObject({ kind: 'signedIn' });
    expect(localStorage.getItem('application_code')).toBe(codes[1]);
  });

  it('does not try another code for a different refusal', () => {
    let error: unknown;
    auth.verifyOtp('email', 'a@b.com', '000000').subscribe({ error: (e) => (error = e) });

    http.expectOne(`${UAM}/identity/auth/email/verify-otp`)
      .flush({ success: false, message: 'Invalid code' }, { status: 403, statusText: 'Forbidden' });

    expect(error).toBeTruthy();
    http.expectNone(`${UAM}/identity/auth/email/verify-otp`);
  });
});
