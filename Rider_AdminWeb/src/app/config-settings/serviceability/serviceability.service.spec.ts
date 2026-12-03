import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CONFIG_SERVICEABILITY_URL, PRICING_ESTIMATE_URL } from '../../shared/constants/service-urls.constants';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { PricingEstimateView, ServiceabilityView } from './serviceability.models';
import { ServiceabilityService } from './serviceability.service';

describe('ServiceabilityService', () => {
  let service: ServiceabilityService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ServiceabilityService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('checks a point with rounded coordinates and opens the Config envelope', async () => {
    const view: ServiceabilityView = {
      serviceable: true, cityCode: 'HYD', cityName: 'Hyderabad', tier: 'METRO', serviceStatus: 'LIVE', timezone: 'Asia/Kolkata',
      settings: { 'dispatch.searchRadiiKm': { value: [2, 4, 6], source: 'CITY' } },
    };
    const result = new Promise<ServiceabilityView>((resolve) => service.check(17.12345678, 78.5).subscribe(resolve));
    const req = http.expectOne((r) => r.url === CONFIG_SERVICEABILITY_URL);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('lat')).toBe('17.123457');
    expect(req.request.params.get('lng')).toBe('78.5');
    req.flush({ success: true, responseObject: view });
    expect(await result).toEqual(view);
  });

  it('posts the estimate body plain and opens the Pricing envelope', async () => {
    const result = new Promise<PricingEstimateView>((resolve) =>
      service.estimate({ pickupLat: 1, pickupLng: 2, distanceKm: 5, durationMinutes: 10, vehicleType: 'BIKE' }).subscribe(resolve),
    );
    const req = http.expectOne(PRICING_ESTIMATE_URL);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ pickupLat: 1, pickupLng: 2, distanceKm: 5, durationMinutes: 10, vehicleType: 'BIKE' });
    req.flush({ status: true, object: { total: { code: 'INR', value: 120 }, fareConfigCityCode: 'HYD' } });
    expect(await result).toMatchObject({ total: { code: 'INR', value: 120 }, fareConfigCityCode: 'HYD' });
  });

  it('surfaces a Pricing refusal as an error', async () => {
    const failure = new Promise<UnwrappedError>((resolve) =>
      service.estimate({ pickupLat: 1, pickupLng: 2, distanceKm: 5, durationMinutes: 10, vehicleType: 'BIKE' }).subscribe({ error: resolve }),
    );
    http.expectOne(PRICING_ESTIMATE_URL).flush({ status: false, errorMsg: 'No rate card' });
    expect(await failure).toMatchObject({ message: 'No rate card' });
  });
});
