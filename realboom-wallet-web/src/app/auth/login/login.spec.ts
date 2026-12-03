import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PERMISSION_PRIVILEGES } from 'rou-shared-lib';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { LOGOUT_REASON_MESSAGE_KEYS, UAM_PATHS } from '../../core/constants/auth.constants';
import { AuthService } from '../../core/services/auth.service';
import { Login } from './login';

const LOGIN_URL = `${environment.uamApiUrl}${UAM_PATHS.login}`;
const LOGOUT_URL = `${environment.uamApiUrl}${UAM_PATHS.logout}`;
const PRIVILEGES_URL = `${environment.uamApiUrl}${UAM_PATHS.myPrivileges}`;

describe('Login', () => {
  let fixture: ComponentFixture<Login>;
  let component: Login;
  let http: HttpTestingController;
  let router: Router;

  function setUp(queryParams: Record<string, string> = {}): void {
    localStorage.clear();
    TestBed.configureTestingModule({
      declarations: [Login],
      imports: [ReactiveFormsModule, TranslateModule.forRoot()],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(queryParams) } } },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(Login);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function el(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function signIn(): void {
    component.form.patchValue({ username: 'agent1', password: 'secret' });
    component.submit();
  }

  function acceptCredentials(permissions: readonly string[]): void {
    http.expectOne(LOGIN_URL).flush({
      success: true,
      responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt', role: 'AGENT' },
    });
    http.expectOne(PRIVILEGES_URL).flush({ success: true, responseObject: { roles: [], permissions, privilegeIds: [] } });
    fixture.detectChanges();
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  it('does not submit an empty form and shows the required messages', () => {
    setUp();
    component.submit();
    fixture.detectChanges();
    http.expectNone(LOGIN_URL);
    expect(el().querySelectorAll('.field-error').length).toBe(2);
  });

  it('shows the authenticator step on mfaRequired and resubmits with the 6-digit code', () => {
    setUp();
    signIn();
    http.expectOne(LOGIN_URL).flush({ success: true, responseObject: { mfaRequired: true, mfaType: 'TOTP' } });
    fixture.detectChanges();

    expect(component.step).toBe('mfa');
    expect(el().querySelector('#login-totp')).not.toBeNull();
    expect(el().querySelector('#login-password')).toBeNull();

    component.form.patchValue({ totpCode: '12ab' });
    component.submit();
    http.expectNone(LOGIN_URL); // not six digits

    component.form.patchValue({ totpCode: '123456' });
    component.submit();
    const req = http.expectOne(LOGIN_URL);
    expect(req.request.body.requestObject).toEqual({ username: 'agent1', password: 'secret', totpCode: '123456' });
    req.flush({ success: false, message: 'Invalid code' });
    fixture.detectChanges();
    expect(el().querySelector('[data-testid="login-error"]')?.textContent).toContain('Invalid code');
    expect(component.loading).toBe(false);
  });

  it('on access denied discards the session locally without calling UAM logout', () => {
    setUp();
    signIn();
    acceptCredentials(['BOOKING_LIST']);

    http.expectNone(LOGOUT_URL);
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(false);
    expect(component.notice?.key).toBe(LOGOUT_REASON_MESSAGE_KEYS.access_denied);
    expect(el().querySelector('[data-testid="login-notice"]')).not.toBeNull();
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('on passwordChangeRequired shows the change-in-main-portal message, keeps no session and does not log out at UAM', () => {
    setUp();
    signIn();
    http.expectOne(LOGIN_URL).flush({
      success: true,
      responseObject: { userId: 'u1', accessToken: 'at', refreshToken: 'rt', forcePasswordChange: true },
    });
    fixture.detectChanges();

    http.expectNone(LOGOUT_URL);
    expect(localStorage.getItem('access_token')).toBeNull();
    expect(component.notice?.key).toBe(LOGOUT_REASON_MESSAGE_KEYS.password_change);
    expect(el().querySelector('[data-testid="login-notice"]')?.textContent).toContain(
      LOGOUT_REASON_MESSAGE_KEYS.password_change,
    );
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('navigates a user with wallet access to their landing area', () => {
    setUp();
    signIn();
    acceptCredentials(ROU_PERMISSION_PRIVILEGES['view_agent_wallet']);

    expect(router.navigateByUrl).toHaveBeenCalledWith('/agent');
    expect(component.notice).toBeNull();
    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(true);
  });

  it('shows the message for a ?reason= sign-out code and ignores unknown codes', () => {
    setUp({ reason: 'session_expired' });
    expect(component.notice).toEqual({ key: LOGOUT_REASON_MESSAGE_KEYS.session_expired, tone: 'info' });
    TestBed.resetTestingModule();

    setUp({ reason: 'nonsense' });
    expect(component.notice).toBeNull();
  });

  it('toggles the password visibility', () => {
    setUp();
    const input = el().querySelector<HTMLInputElement>('#login-password')!;
    expect(input.type).toBe('password');
    el().querySelector<HTMLButtonElement>('.input-suffix-btn')!.click();
    fixture.detectChanges();
    expect(input.type).toBe('text');
  });
});
