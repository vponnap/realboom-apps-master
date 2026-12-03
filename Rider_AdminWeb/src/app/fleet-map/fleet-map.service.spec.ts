import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { LOCATION_LIVE_DRIVERS_URL } from '../shared/constants/service-urls.constants';
import { FleetMapService } from './fleet-map.service';
import { LiveDriversPage } from './fleet-map.models';

describe('FleetMapService', () => {
  let service: FleetMapService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(FleetMapService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('asks for a zero-based page, the size and the activity window, and opens the envelope', () => {
    let result: LiveDriversPage | null = null;
    service.liveDrivers(1, 200, 120).subscribe((v) => (result = v));
    const req = http.expectOne((r) => r.url === LOCATION_LIVE_DRIVERS_URL);
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('200');
    expect(req.request.params.get('activeWithinSeconds')).toBe('120');
    const page: LiveDriversPage = {
      items: [{ driverId: 'd1', latitude: 12.9, longitude: 77.6, lastSeenMs: 5 }],
      page: 1,
      size: 200,
      total: 201,
      activeWithinSeconds: 120,
      generatedAtMs: 10,
    };
    req.flush({ status: true, object: page });
    expect(result).toEqual(page);
  });

  it('surfaces a status:false envelope as an error', () => {
    let failed = false;
    service.liveDrivers(0, 50, 60).subscribe({ error: () => (failed = true) });
    http.expectOne((r) => r.url === LOCATION_LIVE_DRIVERS_URL).flush({ status: false, errorMsg: 'size must be between 1 and 500' });
    expect(failed).toBe(true);
  });
});
