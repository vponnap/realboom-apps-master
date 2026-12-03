import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PRICING_FARE_CONFIGS_URL } from '../shared/constants/service-urls.constants';
import { RateCardView } from './rate-card.models';
import { RateCardService, activeRateCard, sameRateCardCity } from './rate-card.service';

const card = (id: string, over: Partial<RateCardView> = {}): RateCardView => ({
  id, active: false, effectiveFrom: null, createdBy: null, cityCode: 'HYD', vehicleRates: null, surgeSettings: null, ...over,
});

describe('rate cards', () => {
  it('compares city codes, null and blank meaning the default card', () => {
    expect(sameRateCardCity('hyd', ' HYD ')).toBe(true);
    expect(sameRateCardCity(null, '')).toBe(true);
    expect(sameRateCardCity(undefined, 'HYD')).toBe(false);
  });

  it('picks the newest active card of the city', () => {
    const cards = [
      card('a', { active: true, effectiveFrom: '2026-01-01T00:00:00Z' }),
      card('b', { active: true, effectiveFrom: '2026-06-01T00:00:00Z' }),
      card('c', { active: true, cityCode: 'BLR' }),
      card('d', { active: true, effectiveFrom: null }),
    ];
    expect(activeRateCard(cards, 'HYD')?.id).toBe('b');
    expect(activeRateCard(cards, 'VJA')).toBeNull();
    // cards without a date sort last, whichever side of the comparison they are on
    expect(activeRateCard([card('n1', { active: true }), card('n2', { active: true, effectiveFrom: '2026-01-01' })], 'HYD')?.id).toBe('n2');
    expect(activeRateCard([card('n2', { active: true, effectiveFrom: '2026-01-01' }), card('n1', { active: true })], 'HYD')?.id).toBe('n2');
  });

  describe('RateCardService', () => {
    let service: RateCardService;
    let http: HttpTestingController;

    beforeEach(() => {
      TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
      service = TestBed.inject(RateCardService);
      http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lists a city cards newest first, dropping other cities', async () => {
      const result = new Promise<RateCardView[]>((resolve) => service.list('HYD').subscribe(resolve));
      const req = http.expectOne((r) => r.url === PRICING_FARE_CONFIGS_URL);
      expect(req.request.params.get('cityCode')).toBe('HYD');
      req.flush({ status: true, object: [card('old', { effectiveFrom: '2026-01-01' }), card('other', { cityCode: 'BLR' }), card('new', { effectiveFrom: '2026-02-01' }), card('undated')] });
      expect((await result).map((c) => c.id)).toEqual(['new', 'old', 'undated']);
    });

    it('tolerates an empty answer', async () => {
      const result = new Promise<RateCardView[]>((resolve) => service.list('').subscribe(resolve));
      const req = http.expectOne((r) => r.url === PRICING_FARE_CONFIGS_URL);
      expect(req.request.params.has('cityCode')).toBe(false);
      req.flush({ status: true, object: null });
      expect(await result).toEqual([]);
    });

    it('creates and activates cards with plain bodies', () => {
      const body = {
        cityCode: 'HYD', active: true,
        vehicleRates: { BIKE: { baseFare: { code: 'INR', value: 20 }, perKmRate: 5, perMinuteRate: 1, minimumFare: { code: 'INR', value: 30 } } },
        surgeSettings: { maxSurgeMultiplier: 2, triggerDriverCountBelow: 3, triggerRideRequestsAbove: 5 },
      };
      service.create(body).subscribe();
      const create = http.expectOne(PRICING_FARE_CONFIGS_URL);
      expect(create.request.method).toBe('POST');
      expect(create.request.body).toEqual(body);
      create.flush({ status: true, object: card('x') });

      service.activate('a/b').subscribe();
      const activate = http.expectOne(`${PRICING_FARE_CONFIGS_URL}/a%2Fb/activate`);
      expect(activate.request.method).toBe('PUT');
      activate.flush({ status: true, object: card('a/b', { active: true }) });
    });
  });
});
