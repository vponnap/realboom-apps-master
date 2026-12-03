import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';

import { AgentReferral, ApiErrorEnvelope } from '../../../shared/models/models';
import { ToastService } from '../../../shared/services/toast-service';
import {
  CONSENT_MODE_OPTIONS, FRANCHISE_MATRIMONY_KEYS, FRANCHISE_MATRIMONY_PRIVILEGES, JOB_SECTOR_OPTIONS,
} from '../franchise-matrimony.constants';
import { emptyBiodataForm, toBiodataForm, toBiodataRequest } from '../franchise-matrimony.helpers';
import { ConsentMode, FranchiseBiodata } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';

/**
 * A customer's franchise biodata (land, job, family, horoscope, what the family expects) and their consent to be shown to other
 * families. The agent fills this in with the customer; no proposal can be made for a customer until consent is recorded.
 */
@Component({
  selector: 'app-agent-biodata',
  standalone: false,
  templateUrl: './agent-biodata.html',
})
export class AgentBiodata implements OnInit {
  private readonly service = inject(FranchiseMatrimonyService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);

  readonly privileges = FRANCHISE_MATRIMONY_PRIVILEGES;
  readonly jobSectors = JOB_SECTOR_OPTIONS;
  readonly consentModes = CONSENT_MODE_OPTIONS;

  customers: AgentReferral[] = [];
  profileId = '';
  biodata: FranchiseBiodata | null = null;
  loading = false;
  saving = false;
  recording = false;

  readonly form = this.fb.nonNullable.group(emptyBiodataForm());
  readonly consentForm = this.fb.nonNullable.group({ mode: '' as ConsentMode | '', evidenceDocumentId: '' });

  ngOnInit(): void {
    this.service.customers().subscribe({
      next: (page) => (this.customers = page.content.filter((customer) => !!customer.profileId)),
      error: () => (this.customers = []),
    });
  }

  customerLabel(customer: AgentReferral): string {
    return customer.fullName ?? customer.email ?? customer.referredUserId;
  }

  /** The customer was picked: read their biodata into the form. */
  selectCustomer(): void {
    this.biodata = null;
    this.form.reset(emptyBiodataForm());
    this.consentForm.reset({ mode: '', evidenceDocumentId: '' });
    if (!this.profileId) {
      return;
    }
    this.loading = true;
    this.service.biodata(this.profileId).subscribe({
      next: (biodata) => {
        this.loading = false;
        this.show(biodata);
      },
      error: () => {
        this.loading = false;
        this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.biodataFailed));
      },
    });
  }

  save(): void {
    if (!this.profileId) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.chooseCustomer));
      return;
    }
    if (this.saving) {
      return;
    }
    this.saving = true;
    this.service.saveBiodata(this.profileId, toBiodataRequest(this.form.getRawValue())).subscribe({
      next: (biodata) => {
        this.saving = false;
        this.show(biodata);
        this.toast.success(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.biodataSaved));
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.toast.error(this.message(err, FRANCHISE_MATRIMONY_KEYS.biodataSaveFailed));
      },
    });
  }

  recordConsent(): void {
    if (!this.profileId) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.chooseCustomer));
      return;
    }
    const value = this.consentForm.getRawValue();
    if (!value.mode) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.chooseConsentMode));
      return;
    }
    if (value.mode === 'SIGNED_FORM' && !value.evidenceDocumentId.trim()) {
      this.toast.error(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.evidenceRequired));
      return;
    }
    if (this.recording) {
      return;
    }
    this.recording = true;
    this.service.recordConsent(this.profileId, { mode: value.mode, evidenceDocumentId: value.evidenceDocumentId.trim() || null }).subscribe({
      next: (biodata) => {
        this.recording = false;
        this.biodata = biodata;
        this.toast.success(this.translate.instant(FRANCHISE_MATRIMONY_KEYS.consentRecorded));
      },
      error: (err: HttpErrorResponse) => {
        this.recording = false;
        this.toast.error(this.message(err, FRANCHISE_MATRIMONY_KEYS.consentFailed));
      },
    });
  }

  private show(biodata: FranchiseBiodata): void {
    this.biodata = biodata;
    this.form.reset(toBiodataForm(biodata));
  }

  private message(err: HttpErrorResponse, fallbackKey: string): string {
    const envelope = err.error as ApiErrorEnvelope | undefined;
    return envelope?.message || this.translate.instant(fallbackKey);
  }
}
