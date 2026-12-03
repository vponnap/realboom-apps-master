import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { environment } from '../../../environments/environment';
import {
  ACCESS_TOKEN_STORAGE_KEY,
  APPLICATION_CODE_HEADER,
  APPLICATION_CODE_STORAGE_KEY,
  LOGOUT_REASONS,
  REFRESH_TOKEN_STORAGE_KEY,
} from '../constants/auth.constants';
import { AuthService } from './auth.service';

const UAM = environment.uamApiUrl;
const SESSION = { userId: 'u1', accessToken: 'at', refreshToken: 'rt', fullName: 'Asha', role: 'CUSTOMER' };

describe('AuthService flows', () => {
  let auth: AuthService;
  let http: HttpTestingController;
  const router = { createUrlTree: vi.fn((c: unknown[], e: unknown) => ({ c, e })), navigateByUrl: vi.fn() };

  beforeEach(() => {
    localStorage.clear();
    router.createUrlTree.mockClear();
    router.navigateByUrl.mockClear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: Router, useValue: router }],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => vi.restoreAllMocks());

  it('signs in with email and password and stores the session', () => {
    let outcome: unknown;
    auth.loginWithPassword('a@b.com', 'secret').subscribe((o) => (outcome = o));
    const req = http.expectOne(`${UAM}/identity/auth/login`);
    expect(req.request.body).toEqual({ requestObject: { username: 'a@b.com', password: 'secret', totpCode: undefined } });
    req.flush({ success: true, responseObject: SESSION });
    expect(outcome).toMatchObject({ kind: 'signedIn', user: { id: 'u1', name: 'Asha', role: 'CUSTOMER' } });
    expect(auth.currentUser?.id).toBe('u1');
    expect(auth.isAuthenticated()).toBe(true);
  });

  it('password login reports an MFA challenge with its type and message', () => {
    let outcome: unknown;
    auth.loginWithPassword('a@b.com', 'secret', '').subscribe((o) => (outcome = o));
    http.expectOne(`${UAM}/identity/auth/login`).flush({
      success: true,
      responseObject: { mfaRequired: true, mfaType: 'TOTP', message: 'Enter code' },
    });
    expect(outcome).toEqual({ kind: 'mfaRequired', mfaType: 'TOTP', message: 'Enter code' });
  });

  it('resetPassword sends the email, code and new password for a member and completes on success', () => {
    let done = false;
    auth.resetPassword('a@b.com', '123456', 'LongEnough#1').subscribe(() => (done = true));
    const req = http.expectOne(`${UAM}/identity/auth/reset-password`);
    expect(req.request.body).toEqual({ requestObject: { email: 'a@b.com', otp: '123456', newPassword: 'LongEnough#1', userType: 'CUSTOMER' } });
    req.flush({ success: true, responseObject: {} });
    expect(done).toBe(true);
  });

  it('resetPassword turns a success:false answer into UAM\'s own message', () => {
    let failure: unknown;
    auth.resetPassword('a@b.com', '000000', 'LongEnough#1').subscribe({ error: (e) => (failure = e) });
    http.expectOne(`${UAM}/identity/auth/reset-password`).flush({ success: false, message: 'Invalid or expired OTP.' });
    expect(failure).toEqual({ error: { detail: 'Invalid or expired OTP.', message: 'Invalid or expired OTP.' } });
  });

  it('verifyOtp sends the authenticator code when given', () => {
    auth.verifyOtp('phone', '+91', '123456', '654321').subscribe();
    const req = http.expectOne(`${UAM}/identity/auth/phone/verify-otp`);
    expect(req.request.body.requestObject.totpCode).toBe('654321');
    req.flush({ success: true, responseObject: SESSION });
  });

  it('fills the user from a username/roles/token style response', () => {
    auth.verifyOtp('email', 'a@b.com', '1').subscribe();
    http.expectOne(`${UAM}/identity/auth/email/verify-otp`).flush({
      success: true,
      responseObject: { userId: 'u2', token: 'legacy', username: 'asha', roles: ['R1'], userType: 'CUSTOMER', forcePasswordChange: true },
    });
    expect(auth.currentUser).toEqual({
      id: 'u2', email: 'asha', name: 'asha', role: 'R1', userType: 'CUSTOMER', mustChangePassword: true,
    });
  });

  it('defaults the role when the response names none', () => {
    auth.verifyOtp('email', 'a@b.com', '1').subscribe();
    http.expectOne(`${UAM}/identity/auth/email/verify-otp`).flush({
      success: true,
      responseObject: { userId: 'u3', accessToken: 'at' },
    });
    expect(auth.currentUser?.role).toBe('CUSTOMER');
  });

  it('fails when the sign-in response has no token', () => {
    let error: unknown;
    auth.verifyOtp('email', 'a@b.com', '1').subscribe({ error: (e) => (error = e) });
    http.expectOne(`${UAM}/identity/auth/email/verify-otp`).flush({ success: true, responseObject: { userId: 'u3' } });
    expect((error as Error).message).toMatch(/access token/);
    expect(auth.isAuthenticated()).toBe(false);
  });

  it('turns an empty envelope without a message into a failure with an empty message', () => {
    let error: unknown;
    auth.sendOtp('email', 'a@b.com').subscribe({ error: (e) => (error = e) });
    http.expectOne(`${UAM}/identity/auth/email/send-otp`).flush({ success: true });
    expect(error).toEqual({ error: { detail: '', message: '' } });
  });

  it('refresh fails at once without a refresh token', () => {
    let error: unknown;
    auth.refresh().subscribe({ error: (e) => (error = e) });
    expect((error as Error).message).toBe('No refresh token available');
    http.expectNone(`${UAM}/identity/auth/refresh`);
  });

  it('refresh rotates the tokens and shares one call between concurrent callers', () => {
    localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, 'old');
    const tokens: string[] = [];
    auth.refreshAccessToken().subscribe((t) => tokens.push(t));
    auth.refreshAccessToken().subscribe((t) => tokens.push(t));
    const req = http.expectOne(`${UAM}/identity/auth/refresh`);
    expect(req.request.body).toEqual({ requestObject: { refreshToken: 'old' } });
    req.flush({ success: true, responseObject: { ...SESSION, accessToken: 'new', refreshToken: 'newer' } });
    expect(tokens).toEqual(['new', 'new']);
    expect(localStorage.getItem(ACCESS_TOKEN_STORAGE_KEY)).toBe('new');
    // The in-flight slot is released afterwards, so a later refresh makes a new call.
    auth.refreshAccessToken().subscribe();
    http.expectOne(`${UAM}/identity/auth/refresh`).flush({ success: true, responseObject: SESSION });
  });

  it('uses the legacy token field when the refresh answer has no accessToken', () => {
    localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, 'old');
    let token = '';
    auth.refreshAccessToken().subscribe((t) => (token = t));
    http.expectOne(`${UAM}/identity/auth/refresh`).flush({ success: true, responseObject: { userId: 'u', token: 'legacy' } });
    expect(token).toBe('legacy');
  });

  it('rejects an MFA challenge on refresh', () => {
    localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, 'old');
    let error: unknown;
    auth.refresh().subscribe({ error: (e) => (error = e) });
    http.expectOne(`${UAM}/identity/auth/refresh`).flush({ success: true, responseObject: { mfaRequired: true } });
    expect((error as Error).message).toMatch(/MFA/);
  });

  it('logout revokes the session at UAM, clears it and opens the login page with the reason', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
    auth.logout(LOGOUT_REASONS.idle);
    const req = http.expectOne(`${UAM}/identity/auth/logout`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer at');
    expect(req.request.headers.get(APPLICATION_CODE_HEADER)).toBeTruthy();
    req.flush({}, { status: 500, statusText: 'x' });
    expect(localStorage.getItem(ACCESS_TOKEN_STORAGE_KEY)).toBeNull();
    expect(router.createUrlTree).toHaveBeenCalledWith(['/login'], { queryParams: { reason: 'idle' } });
    expect(router.navigateByUrl).toHaveBeenCalled();
  });

  it('logout without a token still calls UAM, with no bearer', () => {
    auth.logout();
    const req = http.expectOne(`${UAM}/identity/auth/logout`);
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
    expect(router.createUrlTree).toHaveBeenCalledWith(['/login'], {});
  });

  it('clearSession forgets the session without calling UAM', () => {
    localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
    auth.clearSession();
    expect(localStorage.getItem(ACCESS_TOKEN_STORAGE_KEY)).toBeNull();
    http.expectNone(`${UAM}/identity/auth/logout`);
  });

  it('uses the remembered application code when it is one of the deployment\'s', () => {
    localStorage.setItem(APPLICATION_CODE_STORAGE_KEY, environment.applicationCodes[0]);
    auth.sendOtp('email', 'a@b.com').subscribe();
    const req = http.expectOne(`${UAM}/identity/auth/email/send-otp`);
    expect(req.request.headers.get(APPLICATION_CODE_HEADER)).toBe(environment.applicationCodes[0]);
    req.flush({ success: true, responseObject: {} });
  });

  it('falls back to the preferred code when storage throws', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    auth.verifyOtp('email', 'a@b.com', '1').subscribe();
    const req = http.expectOne(`${UAM}/identity/auth/email/verify-otp`);
    expect(req.request.headers.get(APPLICATION_CODE_HEADER)).toBe(environment.applicationCodes[0]);
    req.flush({ success: true, responseObject: SESSION });
  });

  it('exposes the signed-in user as a stream', () => {
    const seen: unknown[] = [];
    auth.user$.subscribe((u) => seen.push(u));
    auth.verifyOtp('email', 'a@b.com', '1').subscribe();
    http.expectOne(`${UAM}/identity/auth/email/verify-otp`).flush({ success: true, responseObject: SESSION });
    expect(seen).toHaveLength(2);
  });

  it('changePassword sends the current and new password and clears the must-change flag', () => {
    auth.loginWithPassword('a@b.com', 'Temp#1234abcd').subscribe();
    http.expectOne(`${UAM}/identity/auth/login`).flush({ success: true, responseObject: { ...SESSION, forcePasswordChange: true } });
    expect(auth.currentUser?.mustChangePassword).toBe(true);

    let done = false;
    auth.changePassword('Temp#1234abcd', 'Brand#New5678').subscribe(() => (done = true));
    const req = http.expectOne(`${UAM}/identity/account/change-password`);
    expect(req.request.body).toEqual({ requestObject: { oldPassword: 'Temp#1234abcd', newPassword: 'Brand#New5678' } });
    req.flush({ success: true, message: 'Password changed' });

    expect(done).toBe(true);
    expect(auth.currentUser?.mustChangePassword).toBe(false);
  });

  it('changePassword keeps the flag and shows UAM\'s reason when the current password is wrong', () => {
    auth.loginWithPassword('a@b.com', 'Temp#1234abcd').subscribe();
    http.expectOne(`${UAM}/identity/auth/login`).flush({ success: true, responseObject: { ...SESSION, forcePasswordChange: true } });

    let failure: unknown;
    auth.changePassword('wrong', 'Brand#New5678').subscribe({ error: (e) => (failure = e) });
    http.expectOne(`${UAM}/identity/account/change-password`).flush({ success: false, message: 'Current password is incorrect' });

    expect(failure).toEqual({ error: { detail: 'Current password is incorrect', message: 'Current password is incorrect' } });
    expect(auth.currentUser?.mustChangePassword).toBe(true);
  });
});
