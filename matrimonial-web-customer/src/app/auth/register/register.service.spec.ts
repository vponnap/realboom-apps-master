import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { environment } from '../../../environments/environment';
import { APPLICATION_CODE, APPLICATION_CODE_HEADER } from '../../core/constants/auth.constants';
import { RegisterService } from './register.service';

const ONBOARDING = `${environment.gatewayUrl}/v1/onboarding/MATRIMONY_MEMBER`;

describe('RegisterService', () => {
  let service: RegisterService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(RegisterService);
    http = TestBed.inject(HttpTestingController);
  });

  it('reads the published form from the onboarding envelope', () => {
    let steps: unknown;
    service.schema().subscribe((schema) => (steps = schema.steps));
    http.expectOne(`${ONBOARDING}/active-schema`).flush({ status: true, data: { version: 2, definition: { steps: [{ key: 's', title: 'S', fields: [] }] } } });

    expect(steps).toEqual([{ key: 's', title: 'S', fields: [] }]);
  });

  it('opens a submission, naming the organization only when one is given', () => {
    service.createSubmission().subscribe();
    const plain = http.expectOne(`${ONBOARDING}/submissions`);
    expect(plain.request.body).toEqual({});
    plain.flush({ status: true, data: { id: 's1', status: 'IN_PROGRESS' } });

    service.createSubmission('ACME').subscribe();
    const named = http.expectOne(`${ONBOARDING}/submissions`);
    expect(named.request.body).toEqual({ organizationCode: 'ACME' });
    named.flush({ status: true, data: { id: 's2', status: 'IN_PROGRESS' } });
  });

  it('stores the answers and submits the submission it was given', () => {
    service.saveAnswers('s 1', { email: 'a@b.com' }).subscribe();
    const patch = http.expectOne(`${ONBOARDING}/submissions/s%201`);
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({ answers: { email: 'a@b.com' } });
    patch.flush({ status: true, data: { id: 's 1', status: 'IN_PROGRESS' } });

    let status = '';
    service.submit('s 1').subscribe((submission) => (status = submission.status));
    const submit = http.expectOne(`${ONBOARDING}/submissions/s%201/submit`);
    expect(submit.request.method).toBe('POST');
    submit.flush({ status: true, data: { id: 's 1', status: 'APPROVED' } });
    expect(status).toBe('APPROVED');
  });

  it('turns an unsuccessful envelope into an error carrying its code and message', () => {
    let error: unknown;
    service.submit('s1').subscribe({ error: (e) => (error = e) });
    http.expectOne(`${ONBOARDING}/submissions/s1/submit`).flush({ status: false, message: 'Not verified', errorCode: 'EMAIL_NOT_VERIFIED' });

    expect(error).toEqual({ error: { message: 'Not verified', errorCode: 'EMAIL_NOT_VERIFIED' } });
  });

  it('asks for the email code with the application code in the header, and never with a password', () => {
    let seconds: number | null = -1;
    service.sendEmailCode('a@b.com').subscribe((value) => (seconds = value));
    const request = http.expectOne(`${environment.uamApiUrl}/identity/auth/self-register/send-otp`);
    expect(request.request.headers.get(APPLICATION_CODE_HEADER)).toBe(APPLICATION_CODE);
    expect(request.request.body).toEqual({ requestObject: { email: 'a@b.com', applicationCode: APPLICATION_CODE } });
    request.flush({ success: true, responseObject: { sent: true, resendAfterSeconds: 45 } });
    expect(seconds).toBe(45);

    service.sendEmailCode('a@b.com').subscribe((value) => (seconds = value));
    http.expectOne(`${environment.uamApiUrl}/identity/auth/self-register/send-otp`).flush({ success: true });
    expect(seconds).toBeNull();
  });

  it('gives the proof of a verified email, and fails when the answer carries none', () => {
    let token = '';
    service.verifyEmailCode('a@b.com', '123456').subscribe((value) => (token = value));
    const verify = http.expectOne(`${environment.uamApiUrl}/identity/auth/self-register/verify-otp`);
    expect(verify.request.body).toEqual({ requestObject: { email: 'a@b.com', otp: '123456', applicationCode: APPLICATION_CODE } });
    verify.flush({ success: true, responseObject: { verificationToken: 'T0K' } });
    expect(token).toBe('T0K');

    let error: unknown;
    service.verifyEmailCode('a@b.com', '000000').subscribe({ error: (e) => (error = e) });
    http.expectOne(`${environment.uamApiUrl}/identity/auth/self-register/verify-otp`).flush({ success: false, message: 'Wrong code' });
    expect(error).toEqual({ error: { message: 'Wrong code', errorCode: 'OTP_INVALID' } });
  });

  it('keeps the progress between steps in memory only, until it is reset', () => {
    expect(service.current).toBeNull();
    service.start({ submissionId: 's1', email: 'a@b.com', answers: { email: 'a@b.com' } });
    expect(service.current?.submissionId).toBe('s1');
    service.reset();
    expect(service.current).toBeNull();
  });
});
