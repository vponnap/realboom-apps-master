import { describe, expect, it } from 'vitest';

import { buildAgentCustomerRequest, isConsentMissing, isPaymentModeMissing, isPlanMissing } from './add-customer.mapper';

describe('buildAgentCustomerRequest', () => {
  const answers = {
    email: ' asha@example.com ',
    mobile: '+919876543210',
    fullName: 'Asha',
    gender: 'FEMALE',
    heightCm: 162,
    feeCollected: true,
    paymentMode: 'UPI',
    paymentReference: ' ref-1 ',
    consentCollected: true,
  };

  it('puts the account and the fee on their own and everything else in the profile', () => {
    const request = buildAgentCustomerRequest(answers, true);
    expect(request).toEqual({
      email: 'asha@example.com',
      mobile: '+919876543210',
      profile: { fullName: 'Asha', gender: 'FEMALE', heightCm: 162 },
      feeCollected: true,
      paymentMode: 'UPI',
      paymentReference: 'ref-1',
      planId: null,
      consentCollected: true,
    });
  });

  it('sends the income as { code, value } in the deployment currency and leaves a blank one out', () => {
    expect(buildAgentCustomerRequest({ ...answers, annualIncome: 1200000 }, true).profile['annualIncome']).toEqual({ code: 'INR', value: 1200000 });
    expect(buildAgentCustomerRequest({ ...answers, annualIncome: '' }, true).profile).not.toHaveProperty('annualIncome');
  });

  it('sends the chosen plan only when the fee was collected', () => {
    expect(buildAgentCustomerRequest(answers, true, 'plan-gold').planId).toBe('plan-gold');
    expect(buildAgentCustomerRequest({ ...answers, feeCollected: false }, true, 'plan-gold').planId).toBeNull();
  });

  it('sends no payment details when no fee applies, even if the schema answers carry them', () => {
    const request = buildAgentCustomerRequest(answers, false);
    expect(request.feeCollected).toBe(false);
    expect(request.paymentMode).toBeNull();
    expect(request.paymentReference).toBeNull();
    expect(request.consentCollected).toBe(false);
    expect(request.profile).not.toHaveProperty('paymentMode');
    expect(request.profile).not.toHaveProperty('consentCollected');
  });

  it('sends no payment details when the fee box is not ticked', () => {
    const request = buildAgentCustomerRequest({ ...answers, feeCollected: false }, true);
    expect(request.feeCollected).toBe(false);
    expect(request.paymentMode).toBeNull();
  });
});

describe('isPaymentModeMissing', () => {
  it('is true only when the fee is ticked without a mode', () => {
    expect(isPaymentModeMissing({ feeCollected: true }, true)).toBe(true);
    expect(isPaymentModeMissing({ feeCollected: true, paymentMode: 'CASH' }, true)).toBe(false);
    expect(isPaymentModeMissing({ feeCollected: false }, true)).toBe(false);
    expect(isPaymentModeMissing({ feeCollected: true }, false)).toBe(false);
  });
});

describe('isConsentMissing', () => {
  it('is true only when consent is required, the fee is ticked and consent was not given', () => {
    expect(isConsentMissing({ feeCollected: true }, true, true)).toBe(true);
    expect(isConsentMissing({ feeCollected: true, consentCollected: true }, true, true)).toBe(false);
    expect(isConsentMissing({ feeCollected: true }, true, false)).toBe(false);
    expect(isConsentMissing({ feeCollected: false }, true, true)).toBe(false);
  });
});

describe('isPlanMissing', () => {
  it('is true only when a plan is required, the fee is ticked and none was chosen', () => {
    expect(isPlanMissing({ feeCollected: true }, true, true, null)).toBe(true);
    expect(isPlanMissing({ feeCollected: true }, true, true, 'plan-gold')).toBe(false);
    expect(isPlanMissing({ feeCollected: true }, true, false, null)).toBe(false);
  });
});
