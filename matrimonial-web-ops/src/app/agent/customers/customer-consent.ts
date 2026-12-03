import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';

import { AgentReferral, ApiErrorEnvelope } from '../../shared/models/models';
import { ToastService } from '../../shared/services/toast-service';
import { FranchiseMatrimonyService } from '../franchise/franchise-matrimony.service';
import {
  CONSENT_CUSTOMER_QUERY_PARAM, CONSENT_METHOD_KEYS, CONSENT_PURPOSES, CONSENT_PURPOSE_KEYS, CUSTOMER_CONSENT_KEYS,
  CUSTOMER_CONSENT_PRIVILEGES, DEFAULT_CONSENT_PURPOSES,
} from './customer-consent.constants';
import { ConsentPurpose, CustomerConsent } from './customer-consent.models';
import { CustomerConsentService } from './customer-consent.service';

/**
 * A customer's consent (DPDP Act 2023) to what the agent does for them: a code texted to the customer's own mobile and read
 * back, or a scanned signed form. Consents already given are listed and can be withdrawn.
 */
@Component({
  selector: 'app-customer-consent',
  standalone: false,
  templateUrl: './customer-consent.html',
})
export class CustomerConsentPage implements OnInit {
  private readonly service = inject(CustomerConsentService);
  private readonly customersService = inject(FranchiseMatrimonyService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  readonly privileges = CUSTOMER_CONSENT_PRIVILEGES;
  readonly purposes = CONSENT_PURPOSES;

  customers: AgentReferral[] = [];
  userId = '';
  consents: CustomerConsent[] = [];
  selected = new Set<ConsentPurpose>(DEFAULT_CONSENT_PURPOSES);
  loading = false;
  sending = false;
  recording = false;

  readonly otpForm = this.fb.nonNullable.group({ code: '' });
  readonly formForm = this.fb.nonNullable.group({ evidenceDocumentId: '' });

  ngOnInit(): void {
    this.customersService.customers().subscribe({
      next: (page) => {
        this.customers = page.content;
        const preselected = this.route.snapshot.queryParamMap.get(CONSENT_CUSTOMER_QUERY_PARAM);
        if (preselected) {
          this.userId = preselected;
          this.selectCustomer();
        }
      },
      error: () => (this.customers = []),
    });
  }

  customerLabel(customer: AgentReferral): string {
    return customer.fullName ?? customer.email ?? customer.referredUserId;
  }

  purposeKey(purpose: ConsentPurpose): string {
    return CONSENT_PURPOSE_KEYS[purpose] ?? purpose;
  }

  methodKey(consent: CustomerConsent): string {
    return CONSENT_METHOD_KEYS[consent.method] ?? consent.method;
  }

  isSelected(purpose: ConsentPurpose): boolean {
    return this.selected.has(purpose);
  }

  toggle(purpose: ConsentPurpose, checked: boolean): void {
    if (checked) {
      this.selected.add(purpose);
    } else {
      this.selected.delete(purpose);
    }
  }

  selectCustomer(): void {
    this.consents = [];
    this.otpForm.reset({ code: '' });
    this.formForm.reset({ evidenceDocumentId: '' });
    if (!this.userId) {
      return;
    }
    this.loading = true;
    this.service.list(this.userId).subscribe({
      next: (consents) => {
        this.loading = false;
        this.consents = consents;
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(CUSTOMER_CONSENT_KEYS.loadFailed));
      },
    });
  }

  sendCode(): void {
    if (!this.requireCustomer() || this.sending) {
      return;
    }
    this.sending = true;
    this.service.sendOtp(this.userId).subscribe({
      next: () => {
        this.sending = false;
        this.toast.success(this.translate.instant(CUSTOMER_CONSENT_KEYS.codeSent));
      },
      error: (err: HttpErrorResponse) => {
        this.sending = false;
        this.toast.error(this.message(err));
      },
    });
  }

  verifyCode(): void {
    if (!this.requireCustomer() || !this.requirePurposes()) {
      return;
    }
    const code = this.otpForm.getRawValue().code.trim();
    if (!code) {
      this.toast.error(this.translate.instant(CUSTOMER_CONSENT_KEYS.enterCode));
      return;
    }
    this.record(this.service.verifyOtp(this.userId, { code, purposes: [...this.selected] }));
  }

  recordSignedForm(): void {
    if (!this.requireCustomer() || !this.requirePurposes()) {
      return;
    }
    const evidenceDocumentId = this.formForm.getRawValue().evidenceDocumentId.trim();
    if (!evidenceDocumentId) {
      this.toast.error(this.translate.instant(CUSTOMER_CONSENT_KEYS.enterEvidence));
      return;
    }
    this.record(this.service.signedForm(this.userId, { evidenceDocumentId, purposes: [...this.selected] }));
  }

  withdraw(consent: CustomerConsent): void {
    this.service.withdraw(this.userId, consent.purpose).subscribe({
      next: () => {
        this.toast.success(this.translate.instant(CUSTOMER_CONSENT_KEYS.withdrawn));
        this.selectCustomer();
      },
      error: (err: HttpErrorResponse) => this.toast.error(this.message(err)),
    });
  }

  private record(call: ReturnType<CustomerConsentService['verifyOtp']>): void {
    if (this.recording) {
      return;
    }
    this.recording = true;
    call.subscribe({
      next: () => {
        this.recording = false;
        this.toast.success(this.translate.instant(CUSTOMER_CONSENT_KEYS.recorded));
        this.otpForm.reset({ code: '' });
        this.formForm.reset({ evidenceDocumentId: '' });
        this.selectCustomer();
      },
      error: (err: HttpErrorResponse) => {
        this.recording = false;
        this.toast.error(this.message(err));
      },
    });
  }

  private requireCustomer(): boolean {
    if (!this.userId) {
      this.toast.error(this.translate.instant(CUSTOMER_CONSENT_KEYS.chooseCustomer));
      return false;
    }
    return true;
  }

  private requirePurposes(): boolean {
    if (this.selected.size === 0) {
      this.toast.error(this.translate.instant(CUSTOMER_CONSENT_KEYS.choosePurpose));
      return false;
    }
    return true;
  }

  private message(err: HttpErrorResponse): string {
    const envelope = err.error as ApiErrorEnvelope | undefined;
    return envelope?.message || this.translate.instant(CUSTOMER_CONSENT_KEYS.failed);
  }
}
