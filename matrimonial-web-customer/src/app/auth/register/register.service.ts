import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { APPLICATION_CODE, APPLICATION_CODE_HEADER } from '../../core/constants/auth.constants';
import { UamEnvelope } from '../../core/models/auth.models';
import { ONBOARDING_BASE_PATH, SELF_REGISTER_PATHS } from './register.constants';
import {
  OnboardingEnvelope,
  RegisterAnswers,
  RegisterProgress,
  RegisterSchema,
  RegisterSubmission,
  VerificationResult,
} from './register.models';

/** The schema as the onboarding service sends it. */
interface SchemaResponse {
  version: number;
  definition?: { steps?: RegisterSchema['steps'] };
}

/**
 * The sign-up calls, in the order they are made: read the published form, create a submission, prove the email, store the answers
 * (with the proof) and submit. Nothing here ever carries a password: the member chooses it afterwards with the one-time code the
 * platform emails when the account is ready (AuthService.resetPassword).
 */
@Injectable({ providedIn: 'root' })
export class RegisterService {
  private readonly http = inject(HttpClient);
  private readonly onboarding = `${environment.gatewayUrl}${ONBOARDING_BASE_PATH}`;
  private progress: RegisterProgress | null = null;

  /** What the screens carry from one step to the next (null before the form was filled in). */
  get current(): RegisterProgress | null {
    return this.progress;
  }

  start(progress: RegisterProgress): void {
    this.progress = progress;
  }

  reset(): void {
    this.progress = null;
  }

  /** The published sign-up form. */
  schema(): Observable<RegisterSchema> {
    return this.http.get<OnboardingEnvelope<SchemaResponse>>(`${this.onboarding}/active-schema`).pipe(
      map((response) => this.read(response)),
      map((schema) => ({ version: schema.version, steps: schema.definition?.steps ?? [] })),
    );
  }

  /** Opens the applicant's submission; the organization code is only sent when the deployment names one. */
  createSubmission(organizationCode?: string): Observable<RegisterSubmission> {
    return this.http
      .post<OnboardingEnvelope<RegisterSubmission>>(`${this.onboarding}/submissions`, organizationCode ? { organizationCode } : {})
      .pipe(map((response) => this.read(response)));
  }

  /** Stores the answers (all of them: the server keeps what it is sent). */
  saveAnswers(submissionId: string, answers: RegisterAnswers): Observable<RegisterSubmission> {
    return this.http
      .patch<OnboardingEnvelope<RegisterSubmission>>(`${this.onboarding}/submissions/${encodeURIComponent(submissionId)}`, { answers })
      .pipe(map((response) => this.read(response)));
  }

  submit(submissionId: string): Observable<RegisterSubmission> {
    return this.http
      .post<OnboardingEnvelope<RegisterSubmission>>(`${this.onboarding}/submissions/${encodeURIComponent(submissionId)}/submit`, {})
      .pipe(map((response) => this.read(response)));
  }

  /** Emails a one-time code to the address. The answer is the same whether or not the address already has an account. */
  sendEmailCode(email: string): Observable<number | null> {
    const body = { requestObject: { email, applicationCode: APPLICATION_CODE } };
    return this.http
      .post<UamEnvelope<{ resendAfterSeconds?: number }>>(`${environment.uamApiUrl}${SELF_REGISTER_PATHS.sendOtp}`, body, this.options())
      .pipe(map((response) => response.responseObject?.resendAfterSeconds ?? null));
  }

  /** Checks the code; the answer is the proof the submission must carry. */
  verifyEmailCode(email: string, otp: string): Observable<string> {
    const body = { requestObject: { email, otp, applicationCode: APPLICATION_CODE } };
    return this.http
      .post<UamEnvelope<VerificationResult>>(`${environment.uamApiUrl}${SELF_REGISTER_PATHS.verifyOtp}`, body, this.options())
      .pipe(
        switchMap((response) => {
          const token = response.responseObject?.verificationToken;
          return token ? [token] : throwError(() => ({ error: { message: response.message ?? '', errorCode: 'OTP_INVALID' } }));
        }),
      );
  }

  private options(): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ [APPLICATION_CODE_HEADER]: APPLICATION_CODE }) };
  }

  /** The envelope's data, or a failure shaped like an HTTP error so the screens read both the same way. */
  private read<T>(response: OnboardingEnvelope<T>): T {
    if (response.status === false || response.data === undefined || response.data === null) {
      throw { error: { message: response.message ?? '', errorCode: response.errorCode } };
    }
    return response.data;
  }
}
