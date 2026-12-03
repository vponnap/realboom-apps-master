import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { OperationalSettingsResponse } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import { OperationalSettingsPage } from './operational-settings';
import {
  BYTES_PER_MB,
  SETTINGS_SAVED_KEY,
  SETTINGS_SAVE_FAILED_KEY,
  SETTINGS_UPDATE_PRIVILEGES,
} from './operational-settings.constants';

const SETTINGS = {
  matchWeightAge: 1,
  matchWeightLocation: 2,
  matchWeightCommunity: 3,
  matchWeightEducationProfession: 4,
  matchWeightHeight: 5,
  matchWeightMaritalStatus: 6,
  matchWeightIncome: 7,
  matchTopN: 20,
  matchCandidatePoolSize: 300,
  interestResendCooldownDays: 14,
  interestFreeDailyLimit: 8,
  boostDurationHours: 48,
  rateLimitRegisterIpCapacity: 1,
  rateLimitRegisterIpWindowMinutes: 2,
  rateLimitRegisterEmailCapacity: 3,
  rateLimitRegisterEmailWindowMinutes: 4,
  rateLimitLoginIpCapacity: 5,
  rateLimitLoginIpWindowMinutes: 6,
  rateLimitLoginEmailCapacity: 7,
  rateLimitLoginEmailWindowMinutes: 8,
  rateLimitPhoneOtpCapacity: 9,
  rateLimitPhoneOtpWindowMinutes: 10,
  activePaymentGatewayProvider: 'RAZORPAY',
  autoApproveProfiles: true,
  onboardingFeeAmount: { code: 'INR', value: 500 },
  agentReferralRewardCredits: 2,
  customerReferralRewardCredits: 1,
  phoneOtpExpiryMinutes: 15,
  maxPhotoSizeBytes: 3 * BYTES_PER_MB,
  maxPhotosPerProfile: 8,
  maxProfilesPerDigestRun: 700,
} as unknown as OperationalSettingsResponse;

describe('OperationalSettingsPage workflows', () => {
  let api: { get: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;

  function create(): OperationalSettingsPage {
    TestBed.configureTestingModule({
      declarations: [OperationalSettingsPage],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [{ provide: ApiService, useValue: api }, { provide: ToastService, useValue: toast }, providePrivileges(privileges)],
    });
    const fixture = TestBed.createComponent(OperationalSettingsPage);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = { get: vi.fn().mockReturnValue(of(SETTINGS)), put: vi.fn().mockReturnValue(of(SETTINGS)) };
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads every card from the single settings row, converting photo size to MB', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/settings');
    expect(page.settings).toBe(SETTINGS);
    expect(page.loading).toBe(false);
    expect(page.weightsForm.value).toMatchObject({ weightAge: 1, weightIncome: 7, topN: 20, candidatePoolSize: 300 });
    expect(page.interestForm.value).toEqual({ resendCooldownDays: 14, freeDailyLimit: 8 });
    expect(page.boostForm.value).toEqual({ durationHours: 48 });
    expect(page.rateLimitForm.value).toMatchObject({ registerIpCapacity: 1, phoneOtpWindowMinutes: 10 });
    expect(page.paymentGatewayForm.value).toEqual({ activeProvider: 'RAZORPAY' });
    expect(page.moderationForm.value).toEqual({ autoApproveProfiles: true });
    expect(page.onboardingForm.value).toMatchObject({ onboardingFeeAmount: 500, onboardingFeeCurrency: 'INR', agentReferralRewardCredits: 2 });
    expect(page.accountLimitsForm.value).toMatchObject({ phoneOtpExpiryMinutes: 15, maxPhotoSizeMb: 3, maxPhotosPerProfile: 8 });
  });

  it('stops loading when the settings cannot be read', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.settings).toBeNull();
    expect(page.loading).toBe(false);
  });

  it('switches tabs', () => {
    const page = create();
    page.selectTab('boost');
    expect(page.activeTab).toBe('boost');
  });

  it.each([
    ['saveWeights', '/ops/settings/matching-weights'],
    ['saveInterest', '/ops/settings/interest'],
    ['saveBoost', '/ops/settings/boost'],
    ['saveRateLimits', '/ops/settings/rate-limits'],
    ['savePaymentGateway', '/ops/settings/payment-gateway'],
    ['saveAccountLimits', '/ops/settings/account-limits'],
    ['saveOnboarding', '/ops/settings/onboarding-fee'],
    ['saveModeration', '/ops/settings/profile-moderation'],
  ] as const)('%s PUTs its own endpoint and confirms with a toast', (method, path) => {
    const page = create();
    page[method]();
    expect(api.put).toHaveBeenCalledWith(path, expect.anything());
    expect(toast.success).toHaveBeenCalledWith(SETTINGS_SAVED_KEY);
  });

  it('sends photo size in bytes and the currency upper-cased', () => {
    const page = create();
    page.accountLimitsForm.patchValue({ maxPhotoSizeMb: 2.5 });
    page.saveAccountLimits();
    expect(api.put).toHaveBeenLastCalledWith('/ops/settings/account-limits', {
      phoneOtpExpiryMinutes: 15,
      maxPhotoSizeBytes: 2.5 * BYTES_PER_MB,
      maxPhotosPerProfile: 8,
      maxProfilesPerDigestRun: 700,
    });
    page.onboardingForm.patchValue({ onboardingFeeCurrency: 'USD' });
    page.saveOnboarding();
    expect(api.put).toHaveBeenLastCalledWith('/ops/settings/onboarding-fee', {
      amount: { code: 'USD', value: 500 },
      agentReferralRewardCredits: 2,
      customerReferralRewardCredits: 1,
    });
    page.moderationForm.patchValue({ autoApproveProfiles: false });
    page.saveModeration();
    expect(api.put).toHaveBeenLastCalledWith('/ops/settings/profile-moderation', { autoApproveProfiles: false });
  });

  it('keeps the saved row returned by the server', () => {
    const page = create();
    const updated = { ...SETTINGS, boostDurationHours: 72 } as OperationalSettingsResponse;
    api.put.mockReturnValue(of(updated));
    page.saveBoost();
    expect(page.settings).toBe(updated);
    expect(page.saving.boost).toBe(false);
  });

  it('shows the server message or a fallback when saving fails', () => {
    const page = create();
    api.put.mockReturnValueOnce(throwError(() => ({ error: { message: 'Out of range' } })));
    page.saveBoost();
    expect(toast.error).toHaveBeenLastCalledWith('Out of range');
    api.put.mockReturnValueOnce(throwError(() => ({})));
    page.saveBoost();
    expect(toast.error).toHaveBeenLastCalledWith(SETTINGS_SAVE_FAILED_KEY);
    expect(page.saving.boost).toBe(false);
  });

  it('does not submit an invalid card, and marks it touched', () => {
    const page = create();
    page.boostForm.patchValue({ durationHours: 0 });
    page.saveBoost();
    expect(api.put).not.toHaveBeenCalled();
    expect(page.boostForm.controls.durationHours.touched).toBe(true);
  });

  it('does not submit a card that is already saving', () => {
    const page = create();
    page.saving.boost = true;
    page.saveBoost();
    expect(api.put).not.toHaveBeenCalled();
  });

  it('only saves the cards the user holds the update privilege for', () => {
    privileges.granted = new Set([SETTINGS_UPDATE_PRIVILEGES.interest]);
    const page = create();
    page.saveBoost();
    page.saveWeights();
    expect(api.put).not.toHaveBeenCalled();
    page.saveInterest();
    expect(api.put).toHaveBeenCalledTimes(1);
  });

  it('resetAll puts every card back to the stored values', () => {
    const page = create();
    page.boostForm.patchValue({ durationHours: 5 });
    page.weightsForm.patchValue({ topN: 1 });
    page.resetAll();
    expect(page.boostForm.value.durationHours).toBe(48);
    expect(page.weightsForm.value.topN).toBe(20);
  });

  it('resetAll does nothing before settings are loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    page.boostForm.patchValue({ durationHours: 5 });
    page.resetAll();
    expect(page.boostForm.value.durationHours).toBe(5);
  });
});
