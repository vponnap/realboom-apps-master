import { CITY_CODE_PATTERN } from './cities.constants';

describe('city code validation', () => {
  it('matches the server rule (2 to 20 upper-case letters, digits, - or _)', () => {
    expect(CITY_CODE_PATTERN.test('BLR')).toBe(true);
    expect(CITY_CODE_PATTERN.test('NEW_DELHI-1')).toBe(true);
    expect(CITY_CODE_PATTERN.test('B')).toBe(false);
    expect(CITY_CODE_PATTERN.test('blr')).toBe(false);
    expect(CITY_CODE_PATTERN.test('A'.repeat(21))).toBe(false);
    expect(CITY_CODE_PATTERN.test('BL R')).toBe(false);
  });
});
