import { describe, expect, it } from 'vitest';
import { PHOTO_LIMITS } from './profile.constants';
import { ProfileFormValue, ageOf, optionsUnder, photoProblemKey, toFormValue, toGeoOptions, toProfileInput } from './profile.helpers';
import { ProfileDetail } from './profile.models';

const BLANK: ProfileFormValue = {
  fullName: '  Asha Rao ', gender: 'FEMALE', dateOfBirth: '1996-05-20', maritalStatus: 'NEVER_MARRIED', heightCm: null,
  community: '', religion: ' Hindu ', motherTongue: '', education: '', profession: '', annualIncome: null,
  country: '', state: '', city: '', aboutMe: '', diet: '', gothram: '', nakshatra: '', bodyType: '', familyType: '', familyValues: '', createdBy: 'SELF',
};

describe('profile.helpers', () => {
  it('counts whole years, not yet counting a birthday still to come this year', () => {
    expect(ageOf('1996-05-20', new Date(2026, 4, 20))).toBe(30);
    expect(ageOf('1996-05-20', new Date(2026, 4, 19))).toBe(29);
    expect(ageOf('not a date', new Date())).toBeNull();
    expect(ageOf(undefined, new Date())).toBeNull();
  });

  it('sends only what was filled in, trimmed', () => {
    expect(toProfileInput(BLANK)).toEqual({
      fullName: 'Asha Rao', gender: 'FEMALE', dateOfBirth: '1996-05-20', maritalStatus: 'NEVER_MARRIED', religion: 'Hindu', createdBy: 'SELF',
    });
  });

  it('keeps a zero income and a height, which are real values', () => {
    const input = toProfileInput({ ...BLANK, annualIncome: { code: 'INR', value: 0 }, heightCm: 165 });
    expect(input.annualIncome).toEqual({ code: 'INR', value: 0 });
    expect(input.heightCm).toBe(165);
  });

  it('sends the income as { code, value } and reads a stored one back into the form', () => {
    expect(toProfileInput({ ...BLANK, annualIncome: null }).annualIncome).toBeUndefined();
    expect(toFormValue({ annualIncome: { code: 'INR', value: 900000 } } as never).annualIncome).toEqual({ code: 'INR', value: 900000 });
  });

  it('turns an existing profile into form values with blanks for what is missing', () => {
    const profile = { id: 'p', fullName: 'Asha', gender: 'FEMALE', dateOfBirth: '1996-05-20', maritalStatus: 'NEVER_MARRIED', photoIds: [] } as unknown as ProfileDetail;
    const form = toFormValue(profile);
    expect(form.religion).toBe('');
    expect(form.heightCm).toBeNull();
    expect(form.fullName).toBe('Asha');
  });

  it('refuses a photo that is the wrong type, too big, or one too many', () => {
    expect(photoProblemKey({ type: 'image/png', size: 100 }, 0)).toBeNull();
    expect(photoProblemKey({ type: 'image/gif', size: 100 }, 0)).toBe('customerApp.profile.photos.errors.type');
    expect(photoProblemKey({ type: 'image/png', size: PHOTO_LIMITS.maxBytes + 1 }, 0)).toBe('customerApp.profile.photos.errors.size');
    expect(photoProblemKey({ type: 'image/png', size: 100 }, PHOTO_LIMITS.maxCount)).toBe('customerApp.profile.photos.errors.tooMany');
  });
});

describe('geo option helpers', () => {
  it('keeps only options with a parent, trimmed and de-duplicated per parent', () => {
    expect(
      toGeoOptions([
        { value: ' Pune ', parentValue: ' Maharashtra ' },
        { value: 'pune', parentValue: 'maharashtra' },
        { value: 'Pune', parentValue: 'Gujarat' },
        { value: '', parentValue: 'X' },
        { value: 'Y', parentValue: '' },
        { value: 'Z' },
      ]),
    ).toEqual([{ value: 'Pune', parent: 'Maharashtra' }, { value: 'Pune', parent: 'Gujarat' }]);
  });

  it('lists the names under a parent ignoring case, and nothing for a blank or unknown parent', () => {
    const options = [{ value: 'Mysuru', parent: 'Karnataka' }, { value: 'Kochi', parent: 'Kerala' }];
    expect(optionsUnder(options, ' karnataka ')).toEqual(['Mysuru']);
    expect(optionsUnder(options, '')).toEqual([]);
    expect(optionsUnder(options, null)).toEqual([]);
    expect(optionsUnder(options, 'Goa')).toEqual([]);
  });
});
