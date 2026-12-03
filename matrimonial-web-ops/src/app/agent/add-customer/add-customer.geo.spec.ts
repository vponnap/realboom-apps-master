import { RouOnboardingStep } from 'rou-shared-lib';

import { PlatformConfigOption } from '../../shared/models/models';
import { applyFieldLimits, geoSuggestions, toGeoOptions } from './add-customer.geo';

const option = (value: string, parentValue?: string | null): PlatformConfigOption =>
  ({ id: value, category: 'CITY', value, parentValue, active: true, displayOrder: 1 });

describe('add-customer geo helpers', () => {
  const geo = {
    states: [{ value: 'Karnataka', parent: 'India' }, { value: 'Kerala', parent: 'India' }, { value: 'Bagmati', parent: 'Nepal' }],
    cities: [{ value: 'Mysuru', parent: 'Karnataka' }, { value: 'Kochi', parent: 'Kerala' }],
  };

  it('keeps only options that have a parent, trimmed and de-duplicated per parent', () => {
    expect(
      toGeoOptions([option(' Pune ', ' Maharashtra '), option('pune', 'maharashtra'), option('Pune', 'Gujarat'), option('', 'X'), option('Y', ''), option('Z', null)]),
    ).toEqual([{ value: 'Pune', parent: 'Maharashtra' }, { value: 'Pune', parent: 'Gujarat' }]);
  });

  it('suggests nothing until the parent is answered', () => {
    expect(geoSuggestions({}, geo)).toEqual({ state: [], city: [] });
    expect(geoSuggestions({ country: '  ' }, geo)).toEqual({ state: [], city: [] });
    expect(geoSuggestions({ country: 12 }, geo)).toEqual({ state: [], city: [] });
  });

  it('suggests the children of the parent, ignoring case and spaces', () => {
    expect(geoSuggestions({ country: ' india ', state: 'KERALA' }, geo)).toEqual({ state: ['Karnataka', 'Kerala'], city: ['Kochi'] });
  });

  it('suggests nothing for a parent that is not in the lists, so the field stays free text', () => {
    expect(geoSuggestions({ country: 'Atlantis', state: 'Nowhere' }, geo)).toEqual({ state: [], city: [] });
  });

  it('applies the height range to that field only, leaving the input steps untouched', () => {
    const steps: RouOnboardingStep[] = [
      {
        key: 's',
        title: 'S',
        fields: [
          { key: 'heightCm', label: 'Height', type: 'NUMBER', minValue: 50, maxValue: 272 },
          { key: 'annualIncome', label: 'Income', type: 'NUMBER', minValue: 0 },
        ],
      },
    ];
    const limited = applyFieldLimits(steps);
    expect(limited[0].fields[0]).toEqual(expect.objectContaining({ minValue: 120, maxValue: 220 }));
    expect(limited[0].fields[1]).toBe(steps[0].fields[1]);
    expect(steps[0].fields[0].minValue).toBe(50);
  });
});
