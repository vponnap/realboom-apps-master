import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { PNR_PATTERN } from './pnr.constants';
import { TrainPnrService } from './pnr.service';

describe('TrainPnrService', () => {
  let service: TrainPnrService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TrainPnrService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('uses the admin PNR endpoint and returns the flat status', () => {
    let train = '';
    service.lookup(' 1234567890 ').subscribe((s) => (train = s.trainName ?? ''));
    const req = http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`);
    expect(req.request.method).toBe('GET');
    req.flush({ success: true, responseObject: { trainName: 'KARNATAKA EXP', passengerList: [] } });
    expect(train).toBe('KARNATAKA EXP');
  });

  it('keeps the HTTP status of 403, 429 and 504 for the screen to translate', () => {
    const statuses: number[] = [];
    for (const status of [403, 429, 504]) {
      service.lookup('1234567890').subscribe({ error: (e: { status: number }) => statuses.push(e.status) });
      http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`).flush({ message: 'x' }, { status, statusText: 'err' });
    }
    expect(statuses).toEqual([403, 429, 504]);
  });

  it('maps passenger status prefixes to tones', () => {
    expect(service.toneFor('CNF')).toBe('success');
    expect(service.toneFor('RAC/3')).toBe('warning');
    expect(service.toneFor('WL/12')).toBe('danger');
    expect(service.toneFor('???')).toBe('neutral');
    expect(service.toneFor(undefined)).toBe('neutral');
  });

  it('accepts exactly 10 digits', () => {
    expect(PNR_PATTERN.test('1234567890')).toBe(true);
    expect(PNR_PATTERN.test('123456789')).toBe(false);
    expect(PNR_PATTERN.test('12345678901')).toBe(false);
    expect(PNR_PATTERN.test('12345abcde')).toBe(false);
  });
});
