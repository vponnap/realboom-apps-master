import { franchiseCities, franchiseOwnerDriversUrl, franchisesInCity, optionLabel } from './driver-onboarding.helpers';
import { DriverFranchiseOption } from './onboarding-schema.models';

const options: DriverFranchiseOption[] = [
  { franchiseId: 'f2', code: 'HYD-02', name: 'West', cityId: 'hyd', cityName: 'Hyderabad' },
  { franchiseId: 'f1', code: 'HYD-01', name: 'East', cityId: 'hyd', cityName: 'Hyderabad' },
  { franchiseId: 'f3', code: 'BLR-01', name: 'Central', cityId: 'blr', cityName: 'Bengaluru' },
  { franchiseId: 'f4', code: 'X-01', name: 'No city', cityId: null, cityName: null },
  { franchiseId: 'f5', code: 'V-01', name: 'Unnamed city', cityId: 'vzg', cityName: null },
];

describe('driver onboarding helpers', () => {
  it('builds the owner drivers list address in Rider_Web, encoding the id', () => {
    expect(franchiseOwnerDriversUrl('f1')).toBe('/access-management/franchises/f1/drivers');
    expect(franchiseOwnerDriversUrl('a/b')).toBe('/access-management/franchises/a%2Fb/drivers');
  });

  it('lists each city once, by name, skipping options with no city and naming a nameless city by its id', () => {
    expect(franchiseCities(options)).toEqual([
      { cityId: 'blr', cityName: 'Bengaluru' },
      { cityId: 'hyd', cityName: 'Hyderabad' },
      { cityId: 'vzg', cityName: 'vzg' },
    ]);
    expect(franchiseCities([])).toEqual([]);
  });

  it('labels a SELECT option from the form, falling back to the code', () => {
    expect(optionLabel({ optionLabels: { AUTO: 'Auto rickshaw' } }, 'AUTO')).toBe('Auto rickshaw');
    expect(optionLabel({ optionLabels: { AUTO: 'Auto rickshaw' } }, 'BIKE')).toBe('BIKE');
    expect(optionLabel({}, 'AUTO')).toBe('AUTO');
  });

  it('lists the franchises of one city by name, and none without a city', () => {
    expect(franchisesInCity(options, 'hyd').map((f) => f.franchiseId)).toEqual(['f1', 'f2']);
    expect(franchisesInCity(options, null)).toEqual([]);
    expect(franchisesInCity(options, 'nowhere')).toEqual([]);
  });
});
