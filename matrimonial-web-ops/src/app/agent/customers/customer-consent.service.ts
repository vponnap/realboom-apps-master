import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../shared/services/api-service';
import {
  ConsentOtpVerifyRequest, ConsentPurpose, ConsentSignedFormRequest, CustomerConsent,
} from './customer-consent.models';

const BASE = '/agent/customers';

/** The calls behind the consent screen: a customer's consents, a code texted to their mobile, a signed form, a withdrawal. */
@Injectable({ providedIn: 'root' })
export class CustomerConsentService {
  private readonly api = inject(ApiService);

  list(userId: string): Observable<CustomerConsent[]> {
    return this.api.get<CustomerConsent[]>(`${BASE}/${encodeURIComponent(userId)}/consents`);
  }

  /** Texts a code to the customer's own mobile (the number stored when the customer was created). */
  sendOtp(userId: string): Observable<void> {
    return this.api.post<void>(`${BASE}/${encodeURIComponent(userId)}/consent/otp`, {});
  }

  verifyOtp(userId: string, request: ConsentOtpVerifyRequest): Observable<CustomerConsent[]> {
    return this.api.post<CustomerConsent[]>(`${BASE}/${encodeURIComponent(userId)}/consent/otp/verify`, request);
  }

  signedForm(userId: string, request: ConsentSignedFormRequest): Observable<CustomerConsent[]> {
    return this.api.post<CustomerConsent[]>(`${BASE}/${encodeURIComponent(userId)}/consent/signed-form`, request);
  }

  withdraw(userId: string, purpose: ConsentPurpose): Observable<CustomerConsent> {
    return this.api.delete<CustomerConsent>(`${BASE}/${encodeURIComponent(userId)}/consents/${encodeURIComponent(purpose)}`);
  }
}
