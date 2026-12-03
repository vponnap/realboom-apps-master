import { partial } from '../../testing/component-test.helpers';
import { GOOGLE_MAPS_DIRECTIONS_URL, RIDE_DISPUTE_NO_VALUE } from './ride-disputes.constants';
import {
  chargedFare,
  disputeCurrency,
  distanceMetres,
  dropGapMetres,
  dropMapUrl,
  formatDistance,
  formatFare,
  point,
  timelineSteps,
  toDisputePageView,
} from './ride-disputes.helpers';
import { DisputedRide } from './ride-disputes.models';

const ride = (over: Partial<DisputedRide> = {}): DisputedRide =>
  partial<DisputedRide>({
    id: 'r1', dropLat: 12.9716, dropLng: 77.5946, actualDropLat: 12.9716, actualDropLng: 77.6046,
    estimatedFare: { code: 'INR', value: 180 }, finalFare: null, createdAt: null, arrivedAtPickupAt: null, startedAt: null, earlyDropRequestedAt: null,
    completedAt: null, disputeOpenedAt: null, disputeResolvedAt: null, ...over,
  });

describe('ride-disputes helpers', () => {
  it('point needs two finite numbers', () => {
    expect(point(1, 2)).toEqual({ lat: 1, lng: 2 });
    expect(point(null, 2)).toBeNull();
    expect(point(1, undefined)).toBeNull();
    expect(point(Number.NaN, 2)).toBeNull();
  });

  it('distanceMetres is the haversine distance', () => {
    expect(distanceMetres({ lat: 0, lng: 0 }, { lat: 0, lng: 0 })).toBe(0);
    // one degree of latitude is about 111.2 km
    expect(distanceMetres({ lat: 0, lng: 0 }, { lat: 1, lng: 0 })).toBeCloseTo(111195, -1);
  });

  it('dropGapMetres compares the booked and the real drop, null when either is missing', () => {
    expect(dropGapMetres(ride())).toBeGreaterThan(1000);
    expect(dropGapMetres(ride())).toBeLessThan(1100);
    expect(dropGapMetres(ride({ actualDropLat: null }))).toBeNull();
    expect(dropGapMetres(ride({ dropLng: null }))).toBeNull();
  });

  it('formatDistance shows metres below a kilometre and km above', () => {
    expect(formatDistance(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(formatDistance(849.6)).toBe('850 m');
    expect(formatDistance(2345)).toBe('2.35 km');
  });

  it('formatFare shows the amount in its currency', () => {
    expect(formatFare({ code: 'INR', value: 12 })).toBe('₹12.00');
    expect(formatFare({ code: 'INR', value: 0 })).toBe('₹0.00');
    expect(formatFare({ code: 'USD', value: 5 }, 'en-US')).toBe('$5.00');
    // A legacy bare number (rolling deploy) is read as INR.
    expect(formatFare(12)).toBe('₹12.00');
    expect(formatFare({ code: 'INR', value: null })).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(formatFare(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(formatFare(undefined)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(formatFare(Number.POSITIVE_INFINITY)).toBe(RIDE_DISPUTE_NO_VALUE);
  });

  it('dropMapUrl links directions between both drops, or one pin, or nothing', () => {
    expect(dropMapUrl(ride())).toBe(`${GOOGLE_MAPS_DIRECTIONS_URL}&origin=12.9716,77.5946&destination=12.9716,77.6046`);
    expect(dropMapUrl(ride({ actualDropLat: null }))).toBe(`${GOOGLE_MAPS_DIRECTIONS_URL}&destination=12.9716,77.5946`);
    expect(dropMapUrl(ride({ dropLat: null }))).toBe(`${GOOGLE_MAPS_DIRECTIONS_URL}&destination=12.9716,77.6046`);
    expect(dropMapUrl(ride({ dropLat: null, actualDropLat: null }))).toBeNull();
  });

  it('timelineSteps keeps the steps that have a time, in ride order', () => {
    const steps = timelineSteps(ride({ createdAt: '2026-11-08T08:00:00Z', startedAt: '2026-11-08T08:10:00Z', disputeOpenedAt: '2026-11-08T08:40:00Z' }));
    expect(steps).toEqual([
      { labelKey: 'adminRideDisputes.timeline.requested', at: '2026-11-08T08:00:00Z' },
      { labelKey: 'adminRideDisputes.timeline.started', at: '2026-11-08T08:10:00Z' },
      { labelKey: 'adminRideDisputes.timeline.disputeOpened', at: '2026-11-08T08:40:00Z' },
    ]);
    expect(timelineSteps(ride())).toEqual([]);
  });

  it('chargedFare prefers the final fare', () => {
    expect(chargedFare(ride({ finalFare: { code: 'INR', value: 150 } }))).toEqual({ code: 'INR', value: 150 });
    expect(chargedFare(ride())).toEqual({ code: 'INR', value: 180 });
    expect(chargedFare(ride({ finalFare: { code: 'INR', value: null } }))).toEqual({ code: 'INR', value: 180 });
    expect(chargedFare(ride({ estimatedFare: null }))).toBeNull();
  });

  it('disputeCurrency takes the ride amount code, else INR', () => {
    expect(disputeCurrency(ride({ finalFare: { code: 'AED', value: 1 } }))).toBe('AED');
    expect(disputeCurrency(ride())).toBe('INR');
    expect(disputeCurrency(ride({ estimatedFare: null }))).toBe('INR');
  });

  it('toDisputePageView turns the zero-based page into a one-based view', () => {
    const view = toDisputePageView({ content: [ride()], totalElements: 41, totalPages: 3, page: 1, size: 20 }, 9, 50);
    expect(view).toEqual({ items: [ride()], total: 41, totalPages: 3, page: 2, pageSize: 20 });
  });

  it('toDisputePageView falls back for a missing or partial body', () => {
    expect(toDisputePageView(null, 2, 20)).toEqual({ items: [], total: 0, totalPages: 1, page: 2, pageSize: 20 });
    const partialBody = partial<Parameters<typeof toDisputePageView>[0] & object>({ content: [ride(), ride({ id: 'r2' })], size: 0 });
    expect(toDisputePageView(partialBody, 1, 1)).toEqual({ items: [ride(), ride({ id: 'r2' })], total: 2, totalPages: 2, page: 1, pageSize: 1 });
  });
});
