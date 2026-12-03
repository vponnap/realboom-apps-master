import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';

import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, rouAmountCode, rouAmountOrNull, rouAmountValue } from 'rou-shared-lib';

import {
  ApiErrorEnvelope,
  OperationalSettingsResponse,
  PaymentGatewayType,
} from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import {
  BYTES_PER_MB,
  OPERATIONAL_SETTINGS_TABS,
  PAYMENT_GATEWAY_OPTIONS,
  SETTINGS_SAVED_KEY,
  SETTINGS_SAVE_FAILED_KEY,
  SETTINGS_UPDATE_PRIVILEGES,
  SettingsGroup,
} from './operational-settings.constants';

/**
 * Every business tunable OperationalSettingsService exposes - previously only
 * reachable via direct API calls, no ops-portal UI at all. One GET loads the
 * full row; each card below saves independently through its own PUT endpoint
 * (matching the backend's own grouping), so changing one group never risks
 * accidentally resubmitting stale values for another.
 */
@Component({
  selector: 'app-operational-settings',
  standalone: false,
  templateUrl: './operational-settings.html',
  styleUrl: './operational-settings.scss',
})
export class OperationalSettingsPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  /** Update privilege that unlocks the save of each card; the template gates the buttons with it. */
  readonly updatePrivilege = SETTINGS_UPDATE_PRIVILEGES;

  settings: OperationalSettingsResponse | null = null;
  loading = true;

  readonly tabs = OPERATIONAL_SETTINGS_TABS;
  activeTab: SettingsGroup = 'weights';

  saving: Record<SettingsGroup, boolean> = {
    weights: false,
    interest: false,
    boost: false,
    rateLimits: false,
    paymentGateway: false,
    accountLimits: false,
    moderation: false,
    onboarding: false,
  };

  readonly paymentGatewayOptions = PAYMENT_GATEWAY_OPTIONS;

  readonly weightsForm = this.fb.group({
    weightAge: [0, [Validators.required, Validators.min(0)]],
    weightLocation: [0, [Validators.required, Validators.min(0)]],
    weightCommunity: [0, [Validators.required, Validators.min(0)]],
    weightEducationProfession: [0, [Validators.required, Validators.min(0)]],
    weightHeight: [0, [Validators.required, Validators.min(0)]],
    weightMaritalStatus: [0, [Validators.required, Validators.min(0)]],
    weightIncome: [0, [Validators.required, Validators.min(0)]],
    topN: [10, [Validators.required, Validators.min(1)]],
    candidatePoolSize: [200, [Validators.required, Validators.min(1)]],
  });

  readonly interestForm = this.fb.group({
    resendCooldownDays: [30, [Validators.required, Validators.min(1)]],
    freeDailyLimit: [5, [Validators.required, Validators.min(0)]],
  });

  readonly boostForm = this.fb.group({
    durationHours: [24, [Validators.required, Validators.min(1)]],
  });

  readonly rateLimitForm = this.fb.group({
    registerIpCapacity: [5, [Validators.required, Validators.min(1)]],
    registerIpWindowMinutes: [60, [Validators.required, Validators.min(1)]],
    registerEmailCapacity: [3, [Validators.required, Validators.min(1)]],
    registerEmailWindowMinutes: [60, [Validators.required, Validators.min(1)]],
    loginIpCapacity: [10, [Validators.required, Validators.min(1)]],
    loginIpWindowMinutes: [15, [Validators.required, Validators.min(1)]],
    loginEmailCapacity: [5, [Validators.required, Validators.min(1)]],
    loginEmailWindowMinutes: [15, [Validators.required, Validators.min(1)]],
    phoneOtpCapacity: [5, [Validators.required, Validators.min(1)]],
    phoneOtpWindowMinutes: [60, [Validators.required, Validators.min(1)]],
  });

  readonly paymentGatewayForm = this.fb.group({
    activeProvider: ['DEV_LOGGING' as PaymentGatewayType, Validators.required],
  });

  readonly accountLimitsForm = this.fb.group({
    phoneOtpExpiryMinutes: [10, [Validators.required, Validators.min(1)]],
    // Kept in MB in the form (a raw byte count isn't human-readable) -
    // converted to/from maxPhotoSizeBytes at the API boundary, see
    // patchAllForms()/submit().
    maxPhotoSizeMb: [5, [Validators.required, Validators.min(1)]],
    maxPhotosPerProfile: [6, [Validators.required, Validators.min(1)]],
    maxProfilesPerDigestRun: [500, [Validators.required, Validators.min(1)]],
  });

  readonly onboardingForm = this.fb.group({
    onboardingFeeAmount: [0, [Validators.required, Validators.min(0)]],
    onboardingFeeCurrency: ['INR', [Validators.required, Validators.pattern(/^[A-Z]{3}$/)]],
    agentReferralRewardCredits: [1, [Validators.required, Validators.min(0), Validators.max(1000)]],
    customerReferralRewardCredits: [0, [Validators.required, Validators.min(0), Validators.max(1000)]],
  });

  readonly moderationForm = this.fb.group({
    autoApproveProfiles: [false],
  });

  constructor(
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.load();
  }

  selectTab(tab: SettingsGroup): void {
    this.activeTab = tab;
  }

  load(): void {
    this.loading = true;
    this.api.get<OperationalSettingsResponse>('/ops/settings').subscribe({
      next: (settings) => {
        this.settings = settings;
        this.patchAllForms(settings);
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      },
    });
  }

  saveWeights(): void {
    this.submit('weights', this.weightsForm, '/ops/settings/matching-weights', this.weightsForm.value);
  }

  saveInterest(): void {
    this.submit('interest', this.interestForm, '/ops/settings/interest', this.interestForm.value);
  }

  saveBoost(): void {
    this.submit('boost', this.boostForm, '/ops/settings/boost', this.boostForm.value);
  }

  saveRateLimits(): void {
    this.submit('rateLimits', this.rateLimitForm, '/ops/settings/rate-limits', this.rateLimitForm.value);
  }

  savePaymentGateway(): void {
    this.submit(
      'paymentGateway',
      this.paymentGatewayForm,
      '/ops/settings/payment-gateway',
      this.paymentGatewayForm.value,
    );
  }

  saveAccountLimits(): void {
    const raw = this.accountLimitsForm.value;
    this.submit('accountLimits', this.accountLimitsForm, '/ops/settings/account-limits', {
      phoneOtpExpiryMinutes: raw.phoneOtpExpiryMinutes,
      maxPhotoSizeBytes: Math.round((raw.maxPhotoSizeMb ?? 0) * BYTES_PER_MB),
      maxPhotosPerProfile: raw.maxPhotosPerProfile,
      maxProfilesPerDigestRun: raw.maxProfilesPerDigestRun,
    });
  }

  saveOnboarding(): void {
    const raw = this.onboardingForm.value;
    this.submit('onboarding', this.onboardingForm, '/ops/settings/onboarding-fee', {
      amount: rouAmountOrNull(raw.onboardingFeeAmount, raw.onboardingFeeCurrency),
      agentReferralRewardCredits: raw.agentReferralRewardCredits,
      customerReferralRewardCredits: raw.customerReferralRewardCredits,
    });
  }

  saveModeration(): void {
    this.submit('moderation', this.moderationForm, '/ops/settings/profile-moderation', {
      autoApproveProfiles: this.moderationForm.value.autoApproveProfiles ?? false,
    });
  }

  /** Reverts every card back to the last successfully loaded/saved values - simplest correct behavior since patchValue never disturbs a card the user hasn't touched. */
  resetAll(): void {
    if (this.settings) this.patchAllForms(this.settings);
  }

  private submit(
    group: SettingsGroup,
    form: { invalid: boolean; markAllAsTouched: () => void },
    path: string,
    body: unknown,
  ): void {
    if (!this.access.can(SETTINGS_UPDATE_PRIVILEGES[group])) return;
    if (form.invalid || this.saving[group]) {
      form.markAllAsTouched();
      return;
    }
    this.saving[group] = true;
    this.api.put<OperationalSettingsResponse>(path, body).subscribe({
      next: (settings) => {
        this.saving[group] = false;
        this.settings = settings;
        this.toast.success(this.translate.instant(SETTINGS_SAVED_KEY));
      },
      error: (err: HttpErrorResponse) => {
        this.saving[group] = false;
        const body = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(body?.message ?? this.translate.instant(SETTINGS_SAVE_FAILED_KEY));
      },
    });
  }

  private patchAllForms(settings: OperationalSettingsResponse): void {
    this.weightsForm.patchValue({
      weightAge: settings.matchWeightAge,
      weightLocation: settings.matchWeightLocation,
      weightCommunity: settings.matchWeightCommunity,
      weightEducationProfession: settings.matchWeightEducationProfession,
      weightHeight: settings.matchWeightHeight,
      weightMaritalStatus: settings.matchWeightMaritalStatus,
      weightIncome: settings.matchWeightIncome,
      topN: settings.matchTopN,
      candidatePoolSize: settings.matchCandidatePoolSize,
    });
    this.interestForm.patchValue({
      resendCooldownDays: settings.interestResendCooldownDays,
      freeDailyLimit: settings.interestFreeDailyLimit,
    });
    this.boostForm.patchValue({ durationHours: settings.boostDurationHours });
    this.rateLimitForm.patchValue({
      registerIpCapacity: settings.rateLimitRegisterIpCapacity,
      registerIpWindowMinutes: settings.rateLimitRegisterIpWindowMinutes,
      registerEmailCapacity: settings.rateLimitRegisterEmailCapacity,
      registerEmailWindowMinutes: settings.rateLimitRegisterEmailWindowMinutes,
      loginIpCapacity: settings.rateLimitLoginIpCapacity,
      loginIpWindowMinutes: settings.rateLimitLoginIpWindowMinutes,
      loginEmailCapacity: settings.rateLimitLoginEmailCapacity,
      loginEmailWindowMinutes: settings.rateLimitLoginEmailWindowMinutes,
      phoneOtpCapacity: settings.rateLimitPhoneOtpCapacity,
      phoneOtpWindowMinutes: settings.rateLimitPhoneOtpWindowMinutes,
    });
    this.paymentGatewayForm.patchValue({ activeProvider: settings.activePaymentGatewayProvider });
    this.moderationForm.patchValue({
      autoApproveProfiles: settings.autoApproveProfiles,
    });
    this.onboardingForm.patchValue({
      onboardingFeeAmount: rouAmountValue(settings.onboardingFeeAmount),
      onboardingFeeCurrency: rouAmountCode(settings.onboardingFeeAmount, this.onboardingForm.controls.onboardingFeeCurrency.value),
      agentReferralRewardCredits: settings.agentReferralRewardCredits,
      customerReferralRewardCredits: settings.customerReferralRewardCredits,
    });
    this.accountLimitsForm.patchValue({
      phoneOtpExpiryMinutes: settings.phoneOtpExpiryMinutes,
      maxPhotoSizeMb: settings.maxPhotoSizeBytes / BYTES_PER_MB,
      maxPhotosPerProfile: settings.maxPhotosPerProfile,
      maxProfilesPerDigestRun: settings.maxProfilesPerDigestRun,
    });
  }
}
