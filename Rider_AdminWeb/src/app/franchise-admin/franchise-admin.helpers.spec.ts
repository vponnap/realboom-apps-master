import { FRANCHISE_ADMIN_SCREEN_KEYS, PARTY_LABEL_KEYS } from './franchise-admin.constants';
import {
  compact, defaultPlanCounts, describeFee, eventTypeOptionsFor, formatBasisPoints, formatMoney, isStaleVersion, labelKey, moneyToAmount, moneyToNumber, moneyToText, nextDay, pageCount, percentageSum,
  namedPlanLabel, namedPlanOptions, rulePhase, scopeParts, todayInZone, todayUtc, toMinorUnits,
} from './franchise-admin.helpers';
import { FeeTerms } from './franchise-admin.models';

describe('franchise-admin helpers', () => {
  it('offers the switched-on event types of the vertical\'s application, or all of them for a vertical that is no application', () => {
    const entry = (code: string, applicationCode: string, active = true) =>
      ({ code, applicationCode, description: '', locationBased: false, active, shared: true, version: 1 });
    const catalog = [entry('RIDE_COMPLETED', 'BESTRIDE_RIDER_APP'), entry('MATRIMONY_SUBSCRIPTION', 'PASUPU_KUMKUMA_MATRIMONY_APP'),
      entry('MARRIAGE_CONFIRMED', 'PASUPU_KUMKUMA_MATRIMONY_APP'), entry('OLD_RIDE', 'BESTRIDE_RIDER_APP', false), entry('RIDE_COMPLETED', 'BESTRIDE_RIDER_APP')];

    expect(eventTypeOptionsFor(catalog, ' bestride_rider_app ')).toEqual(['RIDE_COMPLETED']);
    expect(eventTypeOptionsFor(catalog, 'PASUPU_KUMKUMA_MATRIMONY_APP')).toEqual(['MARRIAGE_CONFIRMED', 'MATRIMONY_SUBSCRIPTION']);
    expect(eventTypeOptionsFor(catalog, 'RIDE')).toEqual(['MARRIAGE_CONFIRMED', 'MATRIMONY_SUBSCRIPTION', 'RIDE_COMPLETED']);
    expect(eventTypeOptionsFor(catalog, null)).toHaveLength(3);
    expect(eventTypeOptionsFor([], 'RIDE')).toEqual([]);
  });

  it('finds the translation key of a code and leaves unknown or empty codes to the caller', () => {
    expect(labelKey(PARTY_LABEL_KEYS, 'OWNER')).toBe('adminFranchise.enums.party.OWNER');
    expect(labelKey(PARTY_LABEL_KEYS, 'NEW_PARTY')).toBeNull();
    expect(labelKey(PARTY_LABEL_KEYS, null)).toBeNull();
    expect(labelKey(PARTY_LABEL_KEYS, '')).toBeNull();
  });

  describe('formatMoney', () => {
    it('shows two decimals with the currency', () => {
      const text = formatMoney(100000, 'INR', 'en-IN');
      expect(text).toContain('1,00,000.00');
      expect(formatMoney('1500.5', 'USD', 'en-US')).toBe('$1,500.50');
    });

    it('shows a plain number without a currency and nothing for no or bad amounts', () => {
      expect(formatMoney(12.5, '', 'en-US')).toBe('12.50');
      expect(formatMoney(null, 'INR')).toBe('');
      expect(formatMoney(undefined, 'INR')).toBe('');
      expect(formatMoney('', 'INR')).toBe('');
      expect(formatMoney('abc', 'INR')).toBe('');
    });

    it('shows a { code, value } amount in its own currency, whatever currency the caller names', () => {
      expect(formatMoney({ code: 'USD', value: 1500.5 }, 'INR', 'en-US')).toBe('$1,500.50');
      expect(formatMoney({ code: 'USD', value: 7 }, undefined, 'en-US')).toBe('$7.00');
      expect(formatMoney({ code: 'USD', value: null }, 'USD', 'en-US')).toBe('');
    });

    it('falls back to the code after the number when the currency code is not valid', () => {
      expect(formatMoney(3, 'NOT-A-CODE', 'en-US')).toBe('3.00 NOT-A-CODE');
    });
  });

  it('writes basis points as percentages with integer arithmetic', () => {
    expect(formatBasisPoints(1800)).toBe('18%');
    expect(formatBasisPoints(125)).toBe('1.25%');
    expect(formatBasisPoints(150)).toBe('1.5%');
    expect(formatBasisPoints(5)).toBe('0.05%');
    expect(formatBasisPoints(10000)).toBe('100%');
    expect(formatBasisPoints(null)).toBe('');
    expect(formatBasisPoints(undefined)).toBe('');
    expect(formatBasisPoints(1.5)).toBe('');
  });

  it('reads money text as whole hundredths and refuses anything else', () => {
    expect(toMinorUnits('10')).toBe(1000);
    expect(toMinorUnits('10.5')).toBe(1050);
    expect(toMinorUnits('0.07')).toBe(7);
    expect(toMinorUnits(' 2.25 ')).toBe(225);
    expect(toMinorUnits('1.234')).toBeNull();
    expect(toMinorUnits('-1')).toBeNull();
    expect(toMinorUnits('')).toBeNull();
    expect(toMinorUnits(null)).toBeNull();
    expect(toMinorUnits(undefined)).toBeNull();
    expect(toMinorUnits(12.5)).toBe(1250);
  });

  it('turns money text into the number the API takes, and back into text for a form', () => {
    expect(moneyToNumber('100000.50')).toBe(100000.5);
    expect(moneyToNumber('x')).toBeUndefined();
    expect(moneyToNumber('')).toBeUndefined();
    expect(moneyToText(100000.5)).toBe('100000.5');
    expect(moneyToText({ code: 'INR', value: 250.75 })).toBe('250.75');
    expect(moneyToText({ code: 'INR', value: null })).toBe('');
    expect(moneyToText(null)).toBe('');
    expect(moneyToText(undefined)).toBe('');
  });

  it('turns money text into the { code, value } amount a request sends, and nothing for text that is not an amount', () => {
    expect(moneyToAmount('100000.50', 'inr')).toEqual({ code: 'INR', value: 100000.5 });
    expect(moneyToAmount('1.234', 'INR')).toBeUndefined();
    expect(moneyToAmount('', 'INR')).toBeUndefined();
  });

  it('works out days in UTC', () => {
    expect(todayUtc(new Date('2026-10-31T23:30:00Z'))).toBe('2026-10-31');
    // The reader's day: 00:30 on 1 November in India is still 31 October in UTC.
    expect(todayInZone('Asia/Kolkata', new Date('2026-10-31T19:00:00Z'))).toBe('2026-11-01');
    expect(todayInZone('UTC', new Date('2026-10-31T19:00:00Z'))).toBe('2026-10-31');
    expect(todayInZone('Asia/Kolkata', new Date('2026-10-31T18:29:59Z'))).toBe('2026-10-31');
    expect(todayInZone('Asia/Kolkata', new Date('2026-10-31T18:30:00Z'))).toBe('2026-11-01');
    expect(todayInZone('America/Los_Angeles', new Date('2026-11-01T03:00:00Z'))).toBe('2026-10-31');
    // A blank zone is the browser's own, an unknown one falls back to UTC; both are plain days.
    expect(todayInZone('', new Date('2026-10-31T12:00:00Z'))).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(todayInZone(null)).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(todayInZone('Mars/Base', new Date('2026-10-31T23:30:00Z'))).toBe('2026-10-31');
    expect(todayUtc()).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(nextDay('2026-06-30')).toBe('2026-07-01');
    expect(nextDay('2026-12-31')).toBe('2027-01-01');
    expect(nextDay('nonsense')).toBe('');
  });

  it('puts a rule in its phase from its days (the end day is inclusive)', () => {
    expect(rulePhase({ effectiveFrom: '2026-11-01', effectiveTo: null }, '2026-10-31')).toBe('UPCOMING');
    expect(rulePhase({ effectiveFrom: '2026-10-31', effectiveTo: null }, '2026-10-31')).toBe('IN_FORCE');
    expect(rulePhase({ effectiveFrom: '2026-01-01', effectiveTo: '2026-10-31' }, '2026-10-31')).toBe('IN_FORCE');
    expect(rulePhase({ effectiveFrom: '2026-01-01', effectiveTo: '2026-10-30' }, '2026-10-31')).toBe('ENDED');
  });

  it('lists the parts of a scope that are set', () => {
    expect(scopeParts({ level: 'CITY_VERTICAL', franchiseId: '', cityCode: 'BLR', vertical: 'RIDE' })).toEqual(['BLR', 'RIDE']);
    expect(scopeParts({ level: 'PLATFORM', franchiseId: '', cityCode: '', vertical: '' })).toEqual([]);
    // The franchise can be shown by a label (its code) instead of its id; no franchise gives no part.
    expect(scopeParts({ level: 'FRANCHISE', franchiseId: 'uuid-1', cityCode: '', vertical: 'RIDE' }, undefined, () => 'RBM-00002')).toEqual(['RBM-00002', 'RIDE']);
    expect(scopeParts({ level: 'VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE' }, undefined, () => 'never')).toEqual(['RIDE']);
    expect(scopeParts(null)).toEqual([]);
    expect(scopeParts({ level: 'PLACE_TYPE_VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: 'CITY', countryCode: 'IN' }))
      .toEqual(['CITY', 'IN', 'RIDE']);
    expect(scopeParts({ level: 'PLACE_TYPE_VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', placeType: 'CITY', countryCode: '' }, (code) => `<${code}>`))
      .toEqual(['<CITY>', 'RIDE']);
  });

  it('shows a named plan by its label before the vertical, and only on the PLAN level', () => {
    const plan = { level: 'PLAN' as const, franchiseId: '', cityCode: '', vertical: 'RIDE', planCode: 'GOLD_COMMISSION' };
    expect(scopeParts(plan)).toEqual(['GOLD_COMMISSION', 'RIDE']);
    expect(scopeParts(plan, undefined, undefined, () => 'Gold commission')).toEqual(['Gold commission', 'RIDE']);
    // the API sends an empty plan code for the other levels
    expect(scopeParts({ level: 'VERTICAL', franchiseId: '', cityCode: '', vertical: 'RIDE', planCode: '' }, undefined, undefined, () => 'never')).toEqual(['RIDE']);
    expect(scopeParts({ ...plan, level: 'VERTICAL' }, undefined, undefined, () => 'never')).toEqual(['RIDE']);
  });

  it('shows the event type of a scope by its label', () => {
    const franchiseEvent = { level: 'FRANCHISE' as const, franchiseId: 'f1', cityCode: '', vertical: 'BESTRIDE_RIDER_APP', eventType: 'DRIVER_SUBSCRIPTION' };
    expect(scopeParts(franchiseEvent)).toEqual(['f1', 'DRIVER_SUBSCRIPTION', 'BESTRIDE_RIDER_APP']);
    expect(scopeParts(franchiseEvent, undefined, undefined, undefined, (code) => `<${code}>`)).toEqual(['f1', '<DRIVER_SUBSCRIPTION>', 'BESTRIDE_RIDER_APP']);
    expect(scopeParts({ ...franchiseEvent, eventType: '' }, undefined, undefined, undefined, () => 'never')).toEqual(['f1', 'BESTRIDE_RIDER_APP']);
  });

  it('counts the default plans created and the ones kept', () => {
    const at = { level: 'PLATFORM' as const, franchiseId: '', cityCode: '', vertical: '' };
    expect(defaultPlanCounts([
      { scope: at, outcome: 'CREATED', planId: 'p-1' }, { scope: at, outcome: 'EXISTING', planId: null }, { scope: at, outcome: 'CREATED', planId: 'p-2' },
    ])).toEqual({ created: 2, kept: 1 });
    expect(defaultPlanCounts(null)).toEqual({ created: 0, kept: 0 });
  });

  it('names a plan by its name, else its code', () => {
    expect(namedPlanLabel('GOLD', 'Gold plan')).toBe('Gold plan');
    expect(namedPlanLabel('GOLD', '  ')).toBe('GOLD');
    expect(namedPlanLabel('GOLD', null)).toBe('GOLD');
    expect(namedPlanLabel(undefined, undefined)).toBe('');
  });

  it('turns named-plan rows into one choice per plan code, keeping the first name found', () => {
    const row = (level: 'PLAN' | 'VERTICAL', planCode: string, planName: string | null) => ({
      scope: { level, franchiseId: '', cityCode: '', vertical: 'RIDE', planCode }, planName,
    });
    expect(namedPlanOptions([
      row('PLAN', 'GOLD', 'Gold'), row('PLAN', 'GOLD', 'Old gold'), row('PLAN', 'SILVER', null), row('PLAN', 'SILVER', 'Silver'),
      row('PLAN', 'BRONZE', null), row('VERTICAL', '', null), row('PLAN', ' ', 'No code'),
    ])).toEqual([{ code: 'GOLD', name: 'Gold' }, { code: 'SILVER', name: 'Silver' }, { code: 'BRONZE', name: 'BRONZE' }]);
    expect(namedPlanOptions(null)).toEqual([]);
    expect(namedPlanOptions([])).toEqual([]);
  });

  it('drops blank, null and non-finite values from a request but keeps false and zero', () => {
    expect(compact({ a: 'x', b: '', c: null, d: undefined, e: 0, f: false, g: Number.NaN, h: Infinity })).toEqual({ a: 'x', e: 0, f: false });
  });

  it('adds up only the active percentage lines in basis points', () => {
    expect(percentageSum([
      { valueType: 'PERCENTAGE', basisPoints: 5000, active: true },
      { valueType: 'PERCENTAGE', basisPoints: 500, active: true },
      { valueType: 'PERCENTAGE', basisPoints: 4500, active: false },
      { valueType: 'FIXED', basisPoints: null, active: true },
      { valueType: 'PERCENTAGE', basisPoints: null, active: true },
    ])).toBe(5500);
  });

  it('describes a fee as a money amount or a percentage', () => {
    const fixed = { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 1000 } } as FeeTerms;
    const percent = { feeType: 'PERCENTAGE', percentageBp: 250 } as FeeTerms;
    expect(describeFee(fixed, 'INR').fixed).not.toBe('');
    expect(describeFee(fixed, 'INR').percentage).toBe('');
    expect(describeFee(percent, 'INR')).toEqual({ fixed: '', percentage: '2.5%' });
    expect(describeFee(null, 'INR')).toEqual({ fixed: '', percentage: '' });
  });

  it('recognises the stale-version message', () => {
    expect(isStaleVersion('The rule was changed by someone else; reload it and try again', 'changed by someone else')).toBe(true);
    expect(isStaleVersion('Another rule is in force', 'changed by someone else')).toBe(false);
    expect(isStaleVersion(undefined, 'changed by someone else')).toBe(false);
  });

  it('counts pages, at least one', () => {
    expect(pageCount(0, 20)).toBe(1);
    expect(pageCount(57, 20)).toBe(3);
    expect(pageCount(5, 0)).toBe(5);
  });

  it('keeps the audit screen keys the contract names', () => {
    expect(Object.values(FRANCHISE_ADMIN_SCREEN_KEYS)).toEqual([
      'franchise.fee_schedule', 'franchise.commission_plans', 'franchise.referral_plans', 'franchise.payout_rules',
      'franchise.rule_resolver', 'franchise.payout_approvals', 'franchise.ledger', 'franchise.driver_subscriptions',
    ]);
  });
});
