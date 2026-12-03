import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { ApiErrorEnvelope, SecurityPolicyResponse } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import { SETTINGS_I18N } from './settings.constants';

@Component({
  selector: 'app-settings',
  standalone: false,
  templateUrl: './settings.html',
  styleUrl: './settings.scss',
})
export class Settings implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  policy: SecurityPolicyResponse | null = null;
  policyLoading = true;
  savingPolicy = false;

  readonly policyForm = this.fb.group({
    sessionTimeoutMinutes: [30, [Validators.required, Validators.min(5), Validators.max(120)]],
    passwordRotationDays: [90, [Validators.required, Validators.min(30), Validators.max(365)]],
    forcePasswordChangeOnFirstLogin: [false],
  });

  constructor(
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.loadPolicy();
  }

  loadPolicy(): void {
    this.policyLoading = true;
    this.api.get<SecurityPolicyResponse>('/ops/security-policy').subscribe({
      next: (policy) => {
        this.policy = policy;
        this.policyForm.patchValue({
          sessionTimeoutMinutes: policy.sessionTimeoutMinutes,
          passwordRotationDays: policy.passwordRotationDays,
          forcePasswordChangeOnFirstLogin: policy.forcePasswordChangeOnFirstLogin,
        });
        this.policyLoading = false;
      },
      error: () => {
        this.policyLoading = false;
      },
    });
  }

  /** Mirrors the gateway: saving the policy needs MATRIMONY_SECURITY_POLICY_UPDATE. */
  get canSavePolicy(): boolean {
    return this.access.can('MATRIMONY_SECURITY_POLICY_UPDATE');
  }

  savePolicy(): void {
    if (!this.canSavePolicy || this.policyForm.invalid || this.savingPolicy) {
      this.policyForm.markAllAsTouched();
      return;
    }

    this.savingPolicy = true;
    this.api.put<SecurityPolicyResponse>('/ops/security-policy', this.policyForm.value).subscribe({
      next: (policy) => {
        this.savingPolicy = false;
        this.policy = policy;
        this.toast.success(this.translate.instant(SETTINGS_I18N.updated));
      },
      error: (err: HttpErrorResponse) => {
        this.savingPolicy = false;
        const body = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(body?.message ?? this.translate.instant(SETTINGS_I18N.updateFailed));
      },
    });
  }

  resetPolicyForm(): void {
    if (!this.policy) return;
    this.policyForm.patchValue({
      sessionTimeoutMinutes: this.policy.sessionTimeoutMinutes,
      passwordRotationDays: this.policy.passwordRotationDays,
      forcePasswordChangeOnFirstLogin: this.policy.forcePasswordChangeOnFirstLogin,
    });
  }
}
