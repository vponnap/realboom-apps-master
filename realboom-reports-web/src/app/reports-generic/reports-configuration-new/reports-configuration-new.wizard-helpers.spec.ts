import {
  collectControlIssues,
  completedStepKeysOf,
  controlBaseName,
  displayValue,
  lockedStepKeysOf,
  scheduleTimeText,
  scopeOf,
  stableList,
} from './reports-configuration-new.helpers';
import { RC_CONTROL_LABEL_KEYS, RC_WIZARD_STEPS } from './reports-configuration-new.constants';

describe('report configuration wizard helpers', () => {
  it('reduces a control name to its base (index, row or collection suffix removed)', () => {
    expect(controlBaseName('outputFileName_0')).toBe('outputFileName');
    expect(controlBaseName('amtField_my_orders')).toBe('amtField');
    expect(controlBaseName('sDate')).toBe('sDate');
  });

  it('splits invalid controls into missing and invalid label keys, once each, and counts unlabelled ones', () => {
    const result = collectControlIssues(
      {
        outputFileName_0: { invalid: true, errors: { pattern: true } },
        dtFeld_0: { invalid: true, errors: { required: true } },
        dtFeld_1: { invalid: true, errors: { required: true } },
        subject_0: { invalid: false, errors: null },
        mystery_0: { invalid: true, errors: { required: true } },
      },
      RC_CONTROL_LABEL_KEYS,
    );
    expect(result.missing).toEqual(['reports.reportConfig.labels.dateField']);
    expect(result.invalid).toEqual(['reports.reportConfig.labels.fileName']);
    expect(result.unlabelled).toBe(1);
  });

  it('lists the finished steps and the locked ones (never the current step)', () => {
    const keys = RC_WIZARD_STEPS.map((s) => s.key);
    expect(completedStepKeysOf(keys, [true, false, true])).toEqual(['format', 'schedule']);
    expect(lockedStepKeysOf(keys, 1, (i) => i <= 1)).toEqual(['schedule', 'generation', 'review']);
    expect(lockedStepKeysOf(keys, 3, () => false)).toEqual(['format', 'collections', 'schedule', 'review']);
  });

  it('keeps the previous array when the list did not change', () => {
    const previous = ['a', 'b'];
    expect(stableList(previous, ['a', 'b'])).toBe(previous);
    const next = ['a'];
    expect(stableList(previous, next)).toBe(next);
    expect(stableList(previous, ['b', 'a'])).toEqual(['b', 'a']);
  });

  it('shows a dash for unset values and joins lists', () => {
    expect(displayValue(null, '—')).toBe('—');
    expect(displayValue(undefined, '—')).toBe('—');
    expect(displayValue('', '—')).toBe('—');
    expect(displayValue([], '—')).toBe('—');
    expect(displayValue(['a', 'b'], '—')).toBe('a, b');
    expect(displayValue(0, '—')).toBe('0');
    expect(displayValue('x', '—')).toBe('x');
  });

  it('reads the report scope from the two flags, merchant first', () => {
    expect(scopeOf(null)).toBeNull();
    expect(scopeOf({})).toBeNull();
    expect(scopeOf({ productSpecific: true })).toBe('APPLICATION');
    expect(scopeOf({ merchantSpecific: true })).toBe('MERCHANT');
    expect(scopeOf({ productSpecific: true, merchantSpecific: true })).toBe('MERCHANT');
  });

  it('formats a schedule time from a Date or an HH:mm string', () => {
    expect(scheduleTimeText(new Date(2025, 0, 1, 7, 5))).toBe('07:05');
    expect(scheduleTimeText('19:30:00')).toBe('19:30');
    expect(scheduleTimeText(new Date('nope'))).toBe('');
    expect(scheduleTimeText('later')).toBe('');
    expect(scheduleTimeText(null)).toBe('');
  });

  it('describes every step with a title, one summary and a description key', () => {
    expect(RC_WIZARD_STEPS.map((s) => s.key)).toEqual(['format', 'collections', 'schedule', 'generation', 'review']);
    RC_WIZARD_STEPS.forEach((s) => {
      expect(s.title).toMatch(/^reports\.reportConfig\.stepNav\..+\.title$/);
      expect(s.summary).toMatch(/\.summary$/);
      expect(s.description).toMatch(/\.description$/);
    });
  });
});
