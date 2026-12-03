import { FormControl } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import { answersFrom, birthDateBounds, birthDateValidator, buildForm, countryForCallingCode, describeIssue, errorCodeOf, errorTextOf, fieldsOf, parseRejection, phoneValidator, toE164, validatorsFor } from './register.helpers';
import { RegisterField, RegisterSchema } from './register.models';

const field = (over: Partial<RegisterField>): RegisterField => ({ key: 'k', label: 'K', type: 'TEXT', ...over });

describe('register helpers', () => {
  it('flattens the steps and leaves out fields that cannot be answered before the account exists', () => {
    const schema: RegisterSchema = {
      version: 1,
      steps: [
        { key: 'a', title: 'A', fields: [field({ key: 'fullName' }), field({ key: 'photo', type: 'DOCUMENT' })] },
        { key: 'b', title: 'B', fields: [field({ key: 'email', type: 'EMAIL' })] },
      ],
    };

    expect(fieldsOf(schema).map((f) => f.key)).toEqual(['fullName', 'email']);
    expect(fieldsOf(null)).toEqual([]);
  });

  it('builds the validators each rule asks for', () => {
    const form = buildForm([
      field({ key: 'name', required: true, minLength: 3, maxLength: 5 }),
      field({ key: 'age', type: 'NUMBER', minValue: 18, maxValue: 60 }),
      field({ key: 'mail', type: 'EMAIL' }),
      field({ key: 'terms', type: 'CHECKBOX', required: true }),
      field({ key: 'zip', pattern: '^[0-9]{6}$' }),
    ]);

    expect(form.get('name')?.hasError('required')).toBe(true);
    form.get('name')?.setValue('ab');
    expect(form.get('name')?.hasError('minlength')).toBe(true);
    form.get('name')?.setValue('abcdef');
    expect(form.get('name')?.hasError('maxlength')).toBe(true);
    form.get('age')?.setValue('17');
    expect(form.get('age')?.hasError('min')).toBe(true);
    form.get('age')?.setValue('61');
    expect(form.get('age')?.hasError('max')).toBe(true);
    form.get('mail')?.setValue('nope');
    expect(form.get('mail')?.hasError('email')).toBe(true);
    expect(form.get('terms')?.hasError('required')).toBe(true);
    form.get('zip')?.setValue('12');
    expect(form.get('zip')?.hasError('pattern')).toBe(true);
    form.get('zip')?.setValue('560001');
    expect(form.get('zip')?.valid).toBe(true);
  });

  it('ignores a pattern that is not a valid expression instead of breaking the form', () => {
    const [validator] = validatorsFor(field({ pattern: '(' }));
    expect(validator({ value: 'anything' } as never)).toBeNull();
  });

  it('turns the form into answers: blanks left out, numbers as numbers, yes/no as booleans, dates as yyyy-MM-dd', () => {
    const fields = [
      field({ key: 'fullName' }),
      field({ key: 'note' }),
      field({ key: 'age', type: 'NUMBER' }),
      field({ key: 'bad', type: 'NUMBER' }),
      field({ key: 'dob', type: 'DATE' }),
      field({ key: 'dobText', type: 'DATE' }),
      field({ key: 'terms', type: 'CHECKBOX' }),
    ];

    const answers = answersFrom(fields, {
      fullName: '  Asha Rao ', note: '   ', age: '31', bad: 'x', dob: new Date(1994, 2, 5), dobText: '1990-01-09', terms: true,
    });

    expect(answers).toEqual({ fullName: 'Asha Rao', age: 31, dob: '1994-03-05', dobText: '1990-01-09', terms: true });
  });

  it('reads the code and the text of a failed call, or null', () => {
    expect(errorCodeOf({ error: { errorCode: 'OTP_INVALID' } })).toBe('OTP_INVALID');
    expect(errorCodeOf({ error: { errorCode: 5 } })).toBeNull();
    expect(errorCodeOf(null)).toBeNull();
    expect(errorTextOf({ error: { message: 'Bad' } })).toBe('Bad');
    expect(errorTextOf({ error: { detail: 'Worse' } })).toBe('Worse');
    expect(errorTextOf({ error: { message: '  ' } })).toBeNull();
    expect(errorTextOf(undefined)).toBeNull();
  });

  describe('mobile numbers', () => {
    it('turns a national number into an international one with the deployment calling code', () => {
      expect(toE164('98765 43210', '+91')).toBe('+919876543210');
      expect(toE164('098765-43210', '+91')).toBe('+919876543210');
      expect(toE164('(415) 555.2671', '+1')).toBe('+14155552671');
    });

    it('keeps the country code a number already carries', () => {
      expect(toE164('+44 20 7946 0958', '+91')).toBe('+442079460958');
      expect(toE164('0044 20 7946 0958', '+91')).toBe('+442079460958');
      expect(toE164('+91 98765 43210', '+1')).toBe('+919876543210');
    });

    it('refuses what cannot be a number', () => {
      expect(toE164('', '+91')).toBeNull();
      expect(toE164(null, '+91')).toBeNull();
      expect(toE164('123', '+91')).toBeNull();
      expect(toE164('abc', '+91')).toBeNull();
      expect(toE164('+0123456789', '+91')).toBeNull();
      expect(toE164('+9198765432101234567', '+91')).toBeNull();
    });

    it('fails the form control only for a non-empty value that is no number (empty is left to required)', () => {
      const validate = phoneValidator('+91');
      const control = (value: unknown) => ({ value }) as never;
      expect(validate(control('9876543210'))).toBeNull();
      expect(validate(control(''))).toBeNull();
      expect(validate(control('12'))).toEqual({ phone: true });
    });

    it('builds a phone field that accepts a national number and sends it as +country digits', () => {
      const mobile = field({ key: 'mobile', type: 'PHONE', required: true, pattern: '^\d+$' });
      const form = buildForm([mobile], '+91');
      form.get('mobile')?.setValue('98765 43210');
      expect(form.valid).toBe(true);
      expect(answersFrom([mobile], form.getRawValue(), '+91')).toEqual({ mobile: '+919876543210' });
      form.get('mobile')?.setValue('123');
      expect(form.get('mobile')?.hasError('phone')).toBe(true);
    });

    it('keeps an unreadable number as typed so the server can still say what is wrong', () => {
      expect(answersFrom([field({ key: 'mobile', type: 'PHONE' })], { mobile: ' 12 ' }, '+91')).toEqual({ mobile: '12' });
    });
  });

  describe('rejections', () => {
    it('splits the server reason into field and rule', () => {
      expect(parseRejection('Mobile Number: must be a valid phone number; Live selfie: is required')).toEqual([
        { field: 'Mobile Number', rule: 'must be a valid phone number' },
        { field: 'Live selfie', rule: 'is required' },
      ]);
      expect(parseRejection('Not eligible')).toEqual([{ field: '', rule: 'Not eligible' }]);
      expect(parseRejection(' ; ')).toEqual([]);
      expect(parseRejection(null)).toEqual([]);
    });

    it('names the translation for each rule the service words', () => {
      expect(describeIssue({ field: 'A', rule: 'is required' }, '+91').key).toBe('customerApp.register.rejection.required');
      expect(describeIssue({ field: 'A', rule: 'must be a valid phone number' }, '+91').key).toBe('customerApp.register.rejection.phone');
      expect(describeIssue({ field: 'A', rule: 'must be a valid email address' }, '+91').key).toBe('customerApp.register.rejection.email');
      const other = describeIssue({ field: 'A', rule: 'pick one' }, '+91');
      expect(other.key).toBe('customerApp.register.rejection.other');
      expect(other.params).toEqual({ field: 'A', reason: 'pick one', example: '+91' });
    });
  });
});

describe('date of birth', () => {
  const today = new Date(2026, 9, 27);

  it('opens the calendar on the youngest accepted birth date, with a sensible oldest', () => {
    expect(birthDateBounds(18, today)).toEqual({ max: '2008-10-27', min: '1946-10-27' });
    expect(birthDateBounds(0, today).max).toBe('2026-10-27');
  });

  it('accepts a date on or before the youngest birth date and an empty or unreadable one', () => {
    const validator = birthDateValidator(18, today);
    expect(validator(new FormControl('2008-10-27'))).toBeNull();
    expect(validator(new FormControl('1990-01-01'))).toBeNull();
    expect(validator(new FormControl(''))).toBeNull();
    expect(validator(new FormControl(null))).toBeNull();
    expect(validator(new FormControl('27/10/1990'))).toBeNull();
  });

  it('gives the minimum-age error for a younger applicant and for any future date', () => {
    const validator = birthDateValidator(18, today);
    expect(validator(new FormControl('2008-10-28'))).toEqual({ minAge: 18 });
    expect(validator(new FormControl('2026-10-27'))).toEqual({ minAge: 18 });
    expect(validator(new FormControl('2030-01-01'))).toEqual({ minAge: 18 });
  });

  it('gives the future-date error when no minimum age applies', () => {
    const validator = birthDateValidator(0, today);
    expect(validator(new FormControl('2030-01-01'))).toEqual({ future: true });
    expect(validator(new FormControl('2026-10-26'))).toBeNull();
  });

  it('is attached only to the date of birth field', () => {
    const dob = validatorsFor({ key: 'dateOfBirth', label: 'DOB', type: 'DATE' }).length;
    const other = validatorsFor({ key: 'joined', label: 'Joined', type: 'DATE' }).length;
    expect(dob).toBe(other + 1);
  });
});

describe('phone picker country', () => {
  it('keeps the app default when it has the deployment calling code', () => {
    expect(countryForCallingCode('+91', 'IN')).toBe('IN');
    expect(countryForCallingCode('+1', 'CA')).toBe('CA');
  });

  it('finds a country with the deployment calling code otherwise, and falls back to the app default', () => {
    expect(countryForCallingCode('+44', 'IN')).toBe('GB');
    expect(countryForCallingCode('+9999', 'IN')).toBe('IN');
    expect(countryForCallingCode('', 'in')).toBe('IN');
    expect(countryForCallingCode(null, 'IN')).toBe('IN');
  });
});

describe('server reasons about the profile', () => {
  it('words a date that is not in the past, a bad date and a bad choice', () => {
    expect(describeIssue({ field: 'Date of birth', rule: 'must be in the past' }, '+1').key).toBe('customerApp.register.rejection.notPast');
    expect(describeIssue({ field: 'Date of birth', rule: 'must be a valid date (YYYY-MM-DD)' }, '+1').key).toBe('customerApp.register.rejection.invalidDate');
    expect(describeIssue({ field: 'Gender', rule: 'is not a valid choice' }, '+1').key).toBe('customerApp.register.rejection.invalidChoice');
  });

  it('takes the minimum age out of the server sentence', () => {
    const issue = describeIssue({ field: 'Date of birth', rule: 'means you are younger than the minimum age of 21 years' }, '+1');
    expect(issue.key).toBe('customerApp.register.rejection.tooYoung');
    expect(issue.params['years']).toBe('21');
    expect(describeIssue({ field: 'D', rule: 'means you are younger than the minimum age of  years' }, '+1').params['years']).toBe('18');
  });

  it('gives the height range', () => {
    const issue = describeIssue({ field: 'Height (cm)', rule: 'must be a whole number from 50 to 272 cm' }, '+1');
    expect(issue.key).toBe('customerApp.register.rejection.height');
    expect(issue.params['min']).toBe(50);
    expect(issue.params['max']).toBe(272);
  });
});
