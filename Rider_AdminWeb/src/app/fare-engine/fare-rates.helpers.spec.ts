import { currencyOfRates, rateNumber, vehicleRateFromApi, vehicleRateToAdminApi, vehicleRateToPricing } from './fare-rates.helpers';

describe('fare rate money helpers', () => {
  it('reads rates sent as { code, value }, as legacy numbers or as plain per-unit numbers', () => {
    expect(vehicleRateFromApi({
      baseFare: { code: 'INR', value: 50 }, perKmRate: 12, perMinuteRate: '1.5', minimumFare: { code: 'INR', value: null },
    })).toEqual({ base_fare: 50, per_km_rate: 12, per_minute_rate: 1.5, minimum_fare: 0 });
    expect(vehicleRateFromApi(null)).toEqual({ base_fare: 0, per_km_rate: 0, per_minute_rate: 0, minimum_fare: 0 });
    expect(rateNumber('abc')).toBe(0);
  });

  it('finds the card currency from the first rate that names one', () => {
    expect(currencyOfRates({ BIKE: { baseFare: 20 }, CAB: { perKmRate: 4, minimumFare: { code: 'aed', value: 1 } } }, 'INR')).toBe('AED');
    expect(currencyOfRates({ BIKE: { baseFare: 20 } }, 'INR')).toBe('INR');
    expect(currencyOfRates(null, 'USD')).toBe('USD');
  });

  it('sends Pricing the flat fares as amounts and the per-unit rates as numbers', () => {
    expect(vehicleRateToPricing({ base_fare: 20, per_km_rate: 5, per_minute_rate: null, minimum_fare: null }, 'INR')).toEqual({
      baseFare: { code: 'INR', value: 20 }, perKmRate: 5, perMinuteRate: 0, minimumFare: { code: 'INR', value: 0 },
    });
  });

  it('sends AdminAPI the flat fares as amounts and the per-unit rates as numbers, like Pricing', () => {
    expect(vehicleRateToAdminApi({ base_fare: 20, per_km_rate: 5, per_minute_rate: 1, minimum_fare: null }, 'USD')).toEqual({
      baseFare: { code: 'USD', value: 20 }, perKmRate: 5, perMinuteRate: 1,
      minimumFare: { code: 'USD', value: 0 },
    });
  });
});
