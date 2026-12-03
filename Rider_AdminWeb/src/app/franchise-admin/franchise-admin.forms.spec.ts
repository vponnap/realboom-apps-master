import { FormControl, NonNullableFormBuilder } from '@angular/forms';
import { TestBed } from '@angular/core/testing';
import { RouAmount } from 'rou-shared-lib';
import {
  agentBoundsValidator, basisPointsValidators, buildFeeTermsGroup, currencyOfAmounts, buildLineGroup, buildPeriodGroup, buildScopeGroup, feeTermsToForm,
  integerValidator, lineToForm, linesValidator, payoutRuleValidator, positiveMoney, referralRateValidator, scopeToForm, toFeeTermsRequest,
  toLineRequest, toPeriodRequest, toScopeRequest,
} from './franchise-admin.forms';
import { FeeTerms } from './franchise-admin.models';

describe('franchise-admin forms', () => {
  let fb: NonNullableFormBuilder;

  beforeEach(() => {
    fb = TestBed.inject(NonNullableFormBuilder);
  });

  describe('scope', () => {
    it('needs exactly what the level names', () => {
      const scope = buildScopeGroup(fb);
      expect(scope.valid).toBe(true); // PLATFORM needs nothing

      scope.patchValue({ scopeLevel: 'FRANCHISE' });
      expect(scope.errors).toEqual({ franchiseRequired: true });
      scope.patchValue({ franchiseId: 'f1' });
      expect(scope.valid).toBe(true);

      scope.patchValue({ scopeLevel: 'CITY_VERTICAL', franchiseId: '' });
      expect(scope.errors).toEqual({ cityRequired: true, verticalRequired: true });
      scope.patchValue({ cityCode: 'BLR', vertical: 'RIDE' });
      expect(scope.valid).toBe(true);

      scope.patchValue({ scopeLevel: 'VERTICAL', cityCode: '', vertical: '' });
      expect(scope.errors).toEqual({ verticalRequired: true });
    });

    it('sends only the parts of its level, codes in upper case', () => {
      const raw = (over: object) => ({
        scopeLevel: 'PLATFORM' as const, franchiseId: ' f1 ', cityCode: 'blr', vertical: 'ride', placeType: 'CITY' as const, countryCode: ' in ',
        eventType: '', planCode: 'GOLD', planName: ' Gold ', ...over,
      });
      expect(toScopeRequest(raw({ scopeLevel: 'PLATFORM' }))).toEqual({ scopeLevel: 'PLATFORM' });
      expect(toScopeRequest(raw({ scopeLevel: 'VERTICAL' }))).toEqual({ scopeLevel: 'VERTICAL', vertical: 'RIDE' });
      expect(toScopeRequest(raw({ scopeLevel: 'CITY_VERTICAL' }))).toEqual({ scopeLevel: 'CITY_VERTICAL', cityCode: 'BLR', vertical: 'RIDE' });
      expect(toScopeRequest(raw({ scopeLevel: 'FRANCHISE' }))).toEqual({ scopeLevel: 'FRANCHISE', franchiseId: 'f1', vertical: 'RIDE' });
      expect(toScopeRequest(raw({ scopeLevel: 'FRANCHISE', vertical: '' }))).toEqual({ scopeLevel: 'FRANCHISE', franchiseId: 'f1' });
      expect(toScopeRequest(raw({ scopeLevel: 'FRANCHISE', franchiseId: ' ', vertical: '' }))).toEqual({ scopeLevel: 'FRANCHISE' });
    });

    it('sends an event type on the franchise, named plan, city and place-type levels but never on vertical or platform', () => {
      const raw = (over: object) => ({
        scopeLevel: 'PLATFORM' as const, franchiseId: 'f1', cityCode: 'blr', vertical: 'ride', placeType: 'CITY' as const, countryCode: '',
        eventType: ' driver_subscription ', planCode: 'GOLD', planName: '', ...over,
      });
      expect(toScopeRequest(raw({ scopeLevel: 'FRANCHISE' }))).toEqual({ scopeLevel: 'FRANCHISE', franchiseId: 'f1', vertical: 'RIDE', eventType: 'DRIVER_SUBSCRIPTION' });
      expect(toScopeRequest(raw({ scopeLevel: 'PLAN' }))).toEqual({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD', eventType: 'DRIVER_SUBSCRIPTION' });
      expect(toScopeRequest(raw({ scopeLevel: 'CITY_VERTICAL' }))).toEqual({ scopeLevel: 'CITY_VERTICAL', cityCode: 'BLR', vertical: 'RIDE', eventType: 'DRIVER_SUBSCRIPTION' });
      expect(toScopeRequest(raw({ scopeLevel: 'PLACE_TYPE_VERTICAL' })))
        .toEqual({ scopeLevel: 'PLACE_TYPE_VERTICAL', placeType: 'CITY', vertical: 'RIDE', eventType: 'DRIVER_SUBSCRIPTION' });
      expect(toScopeRequest(raw({ scopeLevel: 'EVENT_TYPE_VERTICAL' }))).toEqual({ scopeLevel: 'EVENT_TYPE_VERTICAL', vertical: 'RIDE', eventType: 'DRIVER_SUBSCRIPTION' });
      expect(toScopeRequest(raw({ scopeLevel: 'VERTICAL' }))).toEqual({ scopeLevel: 'VERTICAL', vertical: 'RIDE' });
      expect(toScopeRequest(raw({ scopeLevel: 'PLATFORM' }))).toEqual({ scopeLevel: 'PLATFORM' });
      expect(toScopeRequest(raw({ scopeLevel: 'CITY_VERTICAL', eventType: ' ' }))).toEqual({ scopeLevel: 'CITY_VERTICAL', cityCode: 'BLR', vertical: 'RIDE' });
    });

    it('needs a vertical for a franchise scope that names an event type', () => {
      const scope = buildScopeGroup(fb);
      scope.patchValue({ scopeLevel: 'FRANCHISE', franchiseId: 'f1', vertical: '', eventType: '' });
      expect(scope.valid).toBe(true);
      scope.patchValue({ eventType: 'RIDE_COMPLETED' });
      expect(scope.errors).toEqual({ verticalRequired: true });
      scope.patchValue({ vertical: 'BESTRIDE_RIDER_APP' });
      expect(scope.valid).toBe(true);
    });

    it('needs a place type and a vertical for the place-type level and sends the country only when one is typed', () => {
      const scope = buildScopeGroup(fb);
      scope.patchValue({ scopeLevel: 'PLACE_TYPE_VERTICAL' });
      expect(scope.errors).toEqual({ placeTypeRequired: true, verticalRequired: true });
      scope.patchValue({ placeType: 'CITY', vertical: 'RIDE' });
      expect(scope.valid).toBe(true);

      const raw = (over: object) => ({
        scopeLevel: 'PLACE_TYPE_VERTICAL' as const, franchiseId: 'f1', cityCode: 'BLR', vertical: 'ride', placeType: 'CITY' as const, countryCode: ' in ',
        eventType: '', planCode: 'GOLD', planName: 'Gold', ...over,
      });
      expect(toScopeRequest(raw({}))).toEqual({ scopeLevel: 'PLACE_TYPE_VERTICAL', placeType: 'CITY', countryCode: 'IN', vertical: 'RIDE' });
      expect(toScopeRequest(raw({ countryCode: ' ' }))).toEqual({ scopeLevel: 'PLACE_TYPE_VERTICAL', placeType: 'CITY', vertical: 'RIDE' });
      // a place type left over from another level never goes to the server
      expect(toScopeRequest(raw({ scopeLevel: 'VERTICAL' }))).toEqual({ scopeLevel: 'VERTICAL', vertical: 'RIDE' });
    });

    it('accepts a blank or two-letter country and refuses anything else', () => {
      const scope = buildScopeGroup(fb);
      for (const [value, valid] of [['', true], ['IN', true], [' in ', true], ['I', false], ['IND', false], ['I1', false]] as const) {
        scope.patchValue({ countryCode: value });
        expect(scope.controls.countryCode.valid, value).toBe(valid);
      }
    });

    it('reads a row scope into the form', () => {
      expect(scopeToForm({ level: 'VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE' }))
        .toEqual({ scopeLevel: 'VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: '', countryCode: '', eventType: '', planCode: '', planName: '' });
      expect(scopeToForm({ level: 'PLACE_TYPE_VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: 'TOWN', countryCode: 'IN' }))
        .toEqual({ scopeLevel: 'PLACE_TYPE_VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: 'TOWN', countryCode: 'IN', eventType: '', planCode: '', planName: '' });
      // a named plan is read back by its code; the name stays blank so a new version does not rename the plan
      expect(scopeToForm({ level: 'PLAN', franchiseId: '', cityCode: '', vertical: 'RIDE', planCode: 'GOLD_COMMISSION' }))
        .toEqual({ scopeLevel: 'PLAN', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: '', countryCode: '', eventType: '', planCode: 'GOLD_COMMISSION', planName: '' });
    });

    it('needs an application and an existing plan or a new plan name for a named plan', () => {
      const scope = buildScopeGroup(fb);
      scope.patchValue({ scopeLevel: 'PLAN' });
      expect(scope.errors).toEqual({ planRequired: true, verticalRequired: true });
      scope.patchValue({ vertical: 'RIDE' });
      expect(scope.errors).toEqual({ planRequired: true });
      scope.patchValue({ planName: '  ' });
      expect(scope.errors).toEqual({ planRequired: true }); // a blank name is no name
      scope.patchValue({ planName: 'Gold commission' });
      expect(scope.valid).toBe(true);
      scope.patchValue({ planName: '', planCode: 'GOLD_COMMISSION' });
      expect(scope.valid).toBe(true);
      // a franchise or city left over from another level does not matter: it is never sent
      scope.patchValue({ franchiseId: 'f1', cityCode: 'BLR' });
      expect(scope.valid).toBe(true);
    });

    it('accepts only an upper-case plan code and a plan name of at most 120 characters', () => {
      const scope = buildScopeGroup(fb, 'PLAN');
      for (const [value, valid] of [['GOLD_2026', true], ['gold', false], ['GOLD-1', false], ['A'.repeat(60), true], ['A'.repeat(61), false]] as const) {
        scope.patchValue({ planCode: value });
        expect(scope.controls.planCode.valid, value).toBe(valid);
      }
      scope.patchValue({ planName: 'x'.repeat(120) });
      expect(scope.controls.planName.valid).toBe(true);
      scope.patchValue({ planName: 'x'.repeat(121) });
      expect(scope.controls.planName.errors).toEqual({ maxlength: { requiredLength: 120, actualLength: 121 } });
    });

    it('sends a named plan with its application and plan only, never a franchise, city or place', () => {
      const raw = (over: object) => ({
        scopeLevel: 'PLAN' as const, franchiseId: 'f1', cityCode: 'blr', vertical: ' ride ', placeType: 'CITY' as const, countryCode: 'in',
        eventType: '', planCode: '', planName: '', ...over,
      });
      // a new plan: its name (the server makes the code)
      expect(toScopeRequest(raw({ planName: ' Gold commission ' }))).toEqual({ scopeLevel: 'PLAN', vertical: 'RIDE', planName: 'Gold commission' });
      // a new version of an existing plan: its code
      expect(toScopeRequest(raw({ planCode: 'GOLD_COMMISSION' }))).toEqual({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_COMMISSION' });
      // both: the picked plan is renamed
      expect(toScopeRequest(raw({ planCode: 'GOLD_COMMISSION', planName: 'Gold' })))
        .toEqual({ scopeLevel: 'PLAN', vertical: 'RIDE', planCode: 'GOLD_COMMISSION', planName: 'Gold' });
      // plan parts left over from the PLAN level never go with another level
      expect(toScopeRequest(raw({ scopeLevel: 'VERTICAL', planCode: 'GOLD', planName: 'Gold' }))).toEqual({ scopeLevel: 'VERTICAL', vertical: 'RIDE' });
    });
  });

  describe('period', () => {
    it('needs a start day and refuses an end before it', () => {
      const period = buildPeriodGroup(fb);
      expect(period.controls.effectiveFrom.errors).toEqual({ required: true });
      period.patchValue({ effectiveFrom: '2026-07-01', effectiveTo: '2026-06-30' });
      expect(period.errors).toEqual({ dateOrder: true });
      period.patchValue({ effectiveTo: '2026-07-01' }); // same day is fine
      expect(period.valid).toBe(true);
      period.patchValue({ effectiveTo: '' });
      expect(period.valid).toBe(true);
    });

    it('sends the end day and the lock version only when there are some', () => {
      expect(toPeriodRequest({ effectiveFrom: '2026-01-01', effectiveTo: '' })).toEqual({ effectiveFrom: '2026-01-01' });
      expect(toPeriodRequest({ effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31' }, 0)).toEqual({ effectiveFrom: '2026-01-01', effectiveTo: '2026-12-31', version: 0 });
      expect(toPeriodRequest({ effectiveFrom: '2026-01-01', effectiveTo: '' }, null)).toEqual({ effectiveFrom: '2026-01-01' });
    });
  });

  describe('fee terms', () => {
    it('needs a fixed amount above zero for a FIXED fee', () => {
      const terms = buildFeeTermsGroup(fb);
      expect(terms.errors).toEqual({ fixedAmount: true });
      terms.patchValue({ fixedAmount: '0' });
      expect(terms.errors).toEqual({ fixedAmount: true });
      terms.patchValue({ fixedAmount: '100000.50' });
      expect(terms.valid).toBe(true);
      terms.patchValue({ fixedAmount: '1.234' }); // more than two decimals
      expect(terms.controls.fixedAmount.invalid).toBe(true);
    });

    it('needs basis points 1..10000 and a base for a PERCENTAGE fee, and min <= max', () => {
      const terms = buildFeeTermsGroup(fb);
      terms.patchValue({ feeType: 'PERCENTAGE' });
      expect(terms.errors).toEqual({ percentageBp: true, percentageBase: true });
      terms.patchValue({ percentageBp: 0, percentageBase: 'GROSS_SUBSCRIPTION' });
      expect(terms.errors).toEqual({ percentageBp: true });
      terms.patchValue({ percentageBp: 10001 });
      expect(terms.errors).toEqual({ percentageBp: true });
      terms.patchValue({ percentageBp: 1.5 });
      expect(terms.errors).toEqual({ percentageBp: true });
      terms.patchValue({ percentageBp: 1800, minAmount: '500', maxAmount: '100' });
      expect(terms.errors).toEqual({ minGreaterThanMax: true });
      terms.patchValue({ minAmount: '100', maxAmount: '500' });
      expect(terms.valid).toBe(true);
    });

    it('requires the payout amount as the base of a payout fee', () => {
      const terms = buildFeeTermsGroup(fb, true);
      terms.patchValue({ feeType: 'PERCENTAGE', percentageBp: 100 });
      expect(terms.controls.percentageBase.value).toBe('PAYOUT_AMOUNT');
      expect(terms.valid).toBe(true);
      terms.patchValue({ percentageBase: 'FRANCHISE_FEE' });
      expect(terms.errors).toEqual({ payoutBase: true });
    });

    it('accepts a GST rate only inside 1..10000 and ignores it without GST', () => {
      const terms = buildFeeTermsGroup(fb);
      terms.patchValue({ fixedAmount: '10', gstTreatment: 'INCLUSIVE', gstRateBp: 0 });
      expect(terms.errors).toEqual({ gstRate: true });
      terms.patchValue({ gstRateBp: null }); // blank: the server writes its default
      expect(terms.valid).toBe(true);
      terms.patchValue({ gstRateBp: 1800 });
      expect(terms.valid).toBe(true);
      terms.patchValue({ gstTreatment: 'NOT_APPLICABLE', gstRateBp: 99999 });
      expect(terms.valid).toBe(true);
    });

    it('builds a request without the parts that do not belong to the fee type', () => {
      const terms = buildFeeTermsGroup(fb);
      terms.patchValue({ fixedAmount: '100000', percentageBp: 500, percentageBase: 'GROSS_SUBSCRIPTION', minAmount: '1', gstTreatment: 'INCLUSIVE', gstRateBp: 1800 });
      expect(toFeeTermsRequest(terms.getRawValue(), 'INR')).toEqual({
        feeType: 'FIXED', fixedAmount: { code: 'INR', value: 100000 }, gstTreatment: 'INCLUSIVE', gstRateBp: 1800,
      });

      terms.patchValue({ feeType: 'PERCENTAGE', maxAmount: '9.5', gstTreatment: 'NOT_APPLICABLE' });
      expect(toFeeTermsRequest(terms.getRawValue(), 'USD')).toEqual({
        feeType: 'PERCENTAGE', percentageBp: 500, percentageBase: 'GROSS_SUBSCRIPTION', minAmount: { code: 'USD', value: 1 }, maxAmount: { code: 'USD', value: 9.5 },
        gstTreatment: 'NOT_APPLICABLE',
      });
    });

    it('reads a row back into the form and into the same request', () => {
      const row: FeeTerms = {
        feeType: 'PERCENTAGE', fixedAmount: null, percentageBp: 250, percentageBase: 'PAYOUT_AMOUNT', minAmount: { code: 'INR', value: 10 }, maxAmount: null,
        gstTreatment: 'EXCLUSIVE', gstRateBp: 1800,
      };
      const terms = buildFeeTermsGroup(fb);
      terms.setValue(feeTermsToForm(row));
      expect(terms.getRawValue().minAmount).toBe('10');
      expect(toFeeTermsRequest(terms.getRawValue(), 'INR')).toEqual({
        feeType: 'PERCENTAGE', percentageBp: 250, percentageBase: 'PAYOUT_AMOUNT', minAmount: { code: 'INR', value: 10 }, gstTreatment: 'EXCLUSIVE',
        gstRateBp: 1800,
      });
      terms.setValue(feeTermsToForm({ ...row, percentageBase: null }));
      expect(terms.getRawValue().percentageBase).toBe('');
    });
  });

  describe('commission lines', () => {
    it('needs basis points 0..10000 for a percentage line and an amount for a fixed one', () => {
      const line = buildLineGroup(fb, 'PLATFORM');
      expect(line.errors).toEqual({ basisPoints: true });
      line.patchValue({ basisPoints: 1000 });
      expect(line.valid).toBe(true);
      line.patchValue({ basisPoints: 10001 });
      expect(line.errors).toEqual({ basisPoints: true });
      line.patchValue({ basisPoints: 100, minAmount: '5', maxAmount: '1' });
      expect(line.errors).toEqual({ minGreaterThanMax: true });
      line.patchValue({ valueType: 'FIXED' });
      expect(line.errors).toEqual({ fixedAmount: true });
      line.patchValue({ fixedAmount: '12.50' });
      expect(line.valid).toBe(true);
    });

    it('makes a referrer line a percentage of zero', () => {
      const line = buildLineGroup(fb, 'REFERRER');
      line.patchValue({ basisPoints: 100 });
      expect(line.errors).toEqual({ referrerZero: true });
      line.patchValue({ basisPoints: 0 });
      expect(line.valid).toBe(true);
      line.patchValue({ valueType: 'FIXED', fixedAmount: '5' });
      expect(line.errors).toEqual({ referrerZero: true });
    });

    it('allows 1 to 20 lines with each party once', () => {
      const lines = fb.array([buildLineGroup(fb, 'OWNER')], linesValidator);
      expect(lines.errors).toBeNull();
      lines.push(buildLineGroup(fb, 'OWNER'));
      expect(lines.errors).toEqual({ duplicateParty: true });
      lines.clear();
      expect(lines.errors).toEqual({ lineCount: true });
      for (let i = 0; i < 21; i++) { lines.push(buildLineGroup(fb, 'AGENT')); }
      expect(lines.errors).toMatchObject({ lineCount: true, duplicateParty: true });
    });

    it('builds the line request for a percentage and for a fixed line', () => {
      const line = buildLineGroup(fb, 'OWNER');
      line.patchValue({ basisPoints: 3500, minAmount: '1', fixedAmount: '99' });
      expect(toLineRequest(line.getRawValue(), 'INR')).toEqual({
        party: 'OWNER', valueType: 'PERCENTAGE', active: true, basisPoints: 3500, minAmount: { code: 'INR', value: 1 },
      });
      line.patchValue({ valueType: 'FIXED', active: false });
      expect(toLineRequest(line.getRawValue(), 'INR')).toEqual({ party: 'OWNER', valueType: 'FIXED', active: false, fixedAmount: { code: 'INR', value: 99 } });
    });

    it('reads a plan line into the form', () => {
      const line = buildLineGroup(fb);
      line.setValue(lineToForm({ party: 'AGENT', valueType: 'PERCENTAGE', basisPoints: 1500, fixedAmount: null, minAmount: null, maxAmount: { code: 'INR', value: 20 }, active: false }));
      expect(line.getRawValue()).toEqual({
        party: 'AGENT', valueType: 'PERCENTAGE', basisPoints: 1500, fixedAmount: '', minAmount: '', maxAmount: '20', active: false,
      });
    });

    it('still reads a legacy bare-number amount into the form', () => {
      const line = buildLineGroup(fb);
      line.setValue(lineToForm({
        party: 'AGENT', valueType: 'FIXED', basisPoints: null, fixedAmount: 12.5 as unknown as RouAmount, minAmount: null, maxAmount: null, active: true,
      }));
      expect(line.getRawValue().fixedAmount).toBe('12.5');
    });
  });

  describe('currencyOfAmounts', () => {
    it('takes the first amount that names a currency, else the fallback', () => {
      expect(currencyOfAmounts([null, 5, { code: 'usd', value: 1 }, { code: 'INR', value: 2 }], 'INR')).toBe('USD');
      expect(currencyOfAmounts([null, undefined, 7], 'AED')).toBe('AED');
      expect(currencyOfAmounts([], 'INR')).toBe('INR');
    });
  });

  describe('small validators', () => {
    it('checks whole numbers and positive money on their own', () => {
      expect(integerValidator(new FormControl(3))).toBeNull();
      expect(integerValidator(new FormControl(null))).toBeNull();
      expect(integerValidator(new FormControl(''))).toBeNull();
      expect(integerValidator(new FormControl(2.5))).toEqual({ integer: true });
      expect(positiveMoney(new FormControl('1'))).toBeNull();
      expect(positiveMoney(new FormControl('abc'))).toBeNull(); // the pattern validator reports the format
      expect(positiveMoney(new FormControl('0'))).toEqual({ positive: true });
      expect(basisPointsValidators(0)).toHaveLength(3);
      const bp = new FormControl(20000, basisPointsValidators(0));
      expect(bp.errors).toHaveProperty('max');
    });

    it('keeps the lowest agent share at or under the highest', () => {
      const group = fb.group({ agentMinBp: fb.control<number | null>(null), agentMaxBp: fb.control<number | null>(null) });
      expect(agentBoundsValidator(group)).toBeNull();
      group.patchValue({ agentMinBp: 2000, agentMaxBp: 1000 });
      expect(agentBoundsValidator(group)).toEqual({ agentBounds: true });
      group.patchValue({ agentMaxBp: 2000 });
      expect(agentBoundsValidator(group)).toBeNull();
    });

    it('validates a referral rate', () => {
      const rate = fb.group({
        valueType: fb.control('PERCENTAGE'), basisPoints: fb.control<number | null>(null), fixedAmount: fb.control(''), minAmount: fb.control(''),
        maxAmount: fb.control(''),
      });
      expect(referralRateValidator(rate)).toEqual({ basisPoints: true });
      rate.patchValue({ basisPoints: 500, minAmount: '9', maxAmount: '1' });
      expect(referralRateValidator(rate)).toEqual({ minGreaterThanMax: true });
      rate.patchValue({ valueType: 'FIXED' });
      expect(referralRateValidator(rate)).toEqual({ fixedAmount: true });
      rate.patchValue({ fixedAmount: '25' });
      expect(referralRateValidator(rate)).toBeNull();
    });

    it('wants a minimum, a fee, or both on a payout rule', () => {
      const rule = fb.group({ minimumAmount: fb.control(''), hasFee: fb.control(false) });
      expect(payoutRuleValidator(rule)).toEqual({ minimumOrFee: true });
      rule.patchValue({ minimumAmount: '100' });
      expect(payoutRuleValidator(rule)).toBeNull();
      rule.patchValue({ minimumAmount: '', hasFee: true });
      expect(payoutRuleValidator(rule)).toBeNull();
    });
  });
});
