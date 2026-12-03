import { describe, expect, it } from 'vitest';
import {
  agreementError, bankAccountError, compactCode, documentError, emptyAgreement, emptyBankAccount, ibanRequired, ibanValid,
  normalizedAgreementRequest, normalizedBankRequest, routingRuleFor, todayIso,
} from './franchise-onboarding.helpers';
import { BankAccountRequest } from './franchise-onboarding.models';

function bank(overrides: Partial<BankAccountRequest> = {}): BankAccountRequest {
  return {
    ...emptyBankAccount('IN', 'INR'), holderName: 'Acme Pvt Ltd', accountNumber: '50100012345678', routingCode: 'HDFC0001234',
    proofDmsDocumentId: 'dms-1', proofFileName: 'cheque.jpg', ...overrides,
  };
}

describe('franchise onboarding helpers', () => {
  it('checks IBANs with the mod-97 rule', () => {
    expect(ibanValid('GB82WEST12345698765432')).toBe(true);
    expect(ibanValid('AE070331234567890123456')).toBe(true);
    expect(ibanValid('GB82WEST12345698765431')).toBe(false);
    expect(ibanValid('GB82')).toBe(false);
    expect(compactCode(' gb82 west-1234 ')).toBe('GB82WEST1234');
  });

  it('picks the routing code of the bank country', () => {
    expect(routingRuleFor('in').type).toBe('IFSC');
    expect(routingRuleFor('US').type).toBe('ABA');
    expect(routingRuleFor('GB').type).toBe('SORT_CODE');
    expect(routingRuleFor('DE')).toMatchObject({ type: 'SWIFT', required: false });
    expect(ibanRequired('ae')).toBe(true);
    expect(ibanRequired('IN')).toBe(false);
  });

  it('accepts a complete Indian account and refuses what the service would refuse', () => {
    expect(bankAccountError(bank())).toBeNull();
    expect(bankAccountError(bank({ holderName: ' ' }))).toBe('required');
    expect(bankAccountError(bank({ proofDmsDocumentId: '' }))).toBe('required');
    expect(bankAccountError(bank({ routingCode: 'HDFC1001234' }))).toBe('invalidRoutingCode');
    expect(bankAccountError(bank({ routingCode: null }))).toBe('invalidRoutingCode');
    expect(bankAccountError(bank({ accountNumber: '12' }))).toBe('invalidAccountNumber');
    expect(bankAccountError(bank({ holderName: 'x'.repeat(201) }))).toBe('tooLong');
  });

  it('needs an IBAN in the UAE and accepts an IBAN instead of an account number elsewhere', () => {
    expect(bankAccountError(bank({ country: 'AE', currency: 'AED', accountNumber: null, routingCode: null }))).toBe('invalidIban');
    expect(bankAccountError(bank({ country: 'AE', currency: 'AED', iban: 'AE07 0331 2345 6789 0123 456', accountNumber: null, routingCode: null }))).toBeNull();
    expect(bankAccountError(bank({ country: 'GB', iban: 'GB82WEST12345698765432', accountNumber: null, routingCode: null }))).toBeNull();
    expect(bankAccountError(bank({ country: 'GB', iban: 'GB00WEST12345698765432' }))).toBe('invalidIban');
    expect(bankAccountError(bank({ country: 'DE', currency: 'EUR', routingCode: null }))).toBeNull();
    expect(bankAccountError(bank({ country: 'DE', currency: 'EUR', routingCode: 'XX' }))).toBe('invalidRoutingCode');
  });

  it('sends bank codes compact and blank text as null', () => {
    expect(normalizedBankRequest(bank({ holderName: ' Acme ', bankName: ' ', routingCode: 'hdfc 0001234', iban: '' })))
      .toMatchObject({ holderName: 'Acme', bankName: null, routingCode: 'HDFC0001234', iban: null, accountNumber: '50100012345678' });
  });

  it('checks the agreement: required fields, dates and deposit', () => {
    const base = { ...emptyAgreement('INR'), agreementNumber: 'FA-1', signedOn: '2026-11-01', startsOn: '2026-11-01', signedCopyDmsDocumentId: 'dms-2', signedCopyFileName: 'a.pdf' };
    expect(agreementError(base, '2026-11-08')).toBeNull();
    expect(agreementError({ ...base, agreementNumber: '' }, '2026-11-08')).toBe('required');
    expect(agreementError({ ...base, agreementNumber: '#1' }, '2026-11-08')).toBe('invalidDocumentNumber');
    expect(agreementError({ ...base, signedOn: '2026-11-09' }, '2026-11-08')).toBe('signedInFuture');
    expect(agreementError({ ...base, endsOn: '2026-10-01' }, '2026-11-08')).toBe('endBeforeStart');
    expect(agreementError({ ...base, securityDeposit: { code: 'INR', value: -1 } }, '2026-11-08')).toBe('invalidAmount');
    expect(normalizedAgreementRequest({ ...base, endsOn: '' }).securityDeposit).toBeNull();
    expect(normalizedAgreementRequest({ ...base, securityDeposit: { code: 'INR', value: 500 } }).securityDeposit).toEqual({ code: 'INR', value: 500 });
  });

  it('checks a KYC document before it is sent', () => {
    expect(documentError('IDENTITY_PROOF', '', 'dms-1')).toBeNull();
    expect(documentError('IDENTITY_PROOF', 'ABCDE1234F', '')).toBe('required');
    expect(documentError('IDENTITY_PROOF', '#bad', 'dms-1')).toBe('invalidDocumentNumber');
    expect(documentError('IDENTITY_PROOF', '1'.repeat(51), 'dms-1')).toBe('tooLong');
  });

  it("gives today's date in the browser's day", () => {
    expect(todayIso(new Date(2026, 10, 8, 23, 30))).toBe('2026-11-08');
  });
});
