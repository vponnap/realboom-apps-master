import { LiveDriver } from './fleet-map.models';
import { drawableDrivers, isStale, secondsSinceSeen } from './fleet-map.util';

const driver = (over: Partial<LiveDriver> = {}): LiveDriver => ({
  driverId: 'd1',
  latitude: 12.9,
  longitude: 77.6,
  lastSeenMs: 1_000_000,
  ...over,
});

describe('fleet-map util', () => {
  it('computes the seconds since the last report and never goes negative', () => {
    expect(secondsSinceSeen(driver(), 1_030_000)).toBe(30);
    expect(secondsSinceSeen(driver(), 900_000)).toBe(0);
  });

  it('marks a driver stale only past the threshold', () => {
    expect(isStale(driver(), 1_060_000)).toBe(false);
    expect(isStale(driver(), 1_061_000)).toBe(true);
  });

  it('drops drivers whose coordinates cannot be drawn', () => {
    const list = [
      driver(),
      driver({ driverId: 'nan', latitude: Number.NaN }),
      driver({ driverId: 'lat', latitude: 91 }),
      driver({ driverId: 'lng', longitude: -181 }),
    ];
    expect(drawableDrivers(list).map((d) => d.driverId)).toEqual(['d1']);
  });
});
