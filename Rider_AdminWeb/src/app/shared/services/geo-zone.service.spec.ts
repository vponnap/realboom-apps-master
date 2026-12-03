import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { GeoZoneDto, GeoZoneRequest, GeoZoneService } from './geo-zone.service';

describe('GeoZoneService', () => {
  let service: GeoZoneService;
  let http: HttpTestingController;
  const base = `${environment.pricingApiUrl}/geo-zones`;
  const zone = { id: 'z1', name: 'Zone' } as GeoZoneDto;
  const body: GeoZoneRequest = { name: 'Zone', polygonCoordinates: [[1, 2]], baseFareOverride: 10, perKmOverride: null, active: true };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(GeoZoneService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists the zones and returns an empty list when there are none', () => {
    const results: GeoZoneDto[][] = [];
    service.list().subscribe((z) => results.push(z));
    http.expectOne(base).flush({ status: true, object: [zone] });
    service.list().subscribe((z) => results.push(z));
    http.expectOne(base).flush({ status: true });
    expect(results).toEqual([[zone], []]);
  });

  it('creates and updates with the body and an encoded id', () => {
    let created: GeoZoneDto | null = null;
    let updated: GeoZoneDto | null = null;
    service.create(body).subscribe((z) => (created = z));
    const post = http.expectOne(base);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual(body);
    post.flush({ status: true, object: zone });

    service.update('a/b', body).subscribe((z) => (updated = z));
    const put = http.expectOne(`${base}/a%2Fb`);
    expect(put.request.method).toBe('PUT');
    put.flush({ status: true, object: zone });
    expect(created).toEqual(zone);
    expect(updated).toEqual(zone);
  });

  it('deletes and completes with nothing', () => {
    let result: unknown = 'unset';
    service.delete('z1').subscribe((v) => (result = v));
    const req = http.expectOne(`${base}/z1`);
    expect(req.request.method).toBe('DELETE');
    req.flush({ status: true });
    expect(result).toBeUndefined();
  });

  it('turns a failed envelope into { error: { message, detail } }', () => {
    let err: { error: { message: string; detail: string } } | null = null;
    service.list().subscribe({ error: (e) => (err = e) });
    http.expectOne(base).flush({ status: false, errorMsg: 'bad zone' });
    expect(err).toEqual({ error: { message: 'bad zone', detail: 'bad zone' } });
  });

  it('reshapes http errors, preferring errorMsg, then message, then the error message, and keeps ones that carry a detail', () => {
    const errors: { error: { message?: string; detail?: string } }[] = [];
    const collect = { error: (e: { error: { message?: string; detail?: string } }) => errors.push(e) };

    service.list().subscribe(collect);
    http.expectOne(base).flush({ errorMsg: 'from errorMsg', message: 'm' }, { status: 400, statusText: 'x' });
    service.list().subscribe(collect);
    http.expectOne(base).flush({ message: 'from message' }, { status: 400, statusText: 'x' });
    service.list().subscribe(collect);
    http.expectOne(base).error(new ProgressEvent('error'), { status: 0, statusText: 'Unknown' });
    service.list().subscribe(collect);
    http.expectOne(base).flush({ detail: 'kept', message: 'm' }, { status: 400, statusText: 'x' });

    expect(errors[0].error).toEqual({ message: 'from errorMsg', detail: 'from errorMsg' });
    expect(errors[1].error).toEqual({ message: 'from message', detail: 'from message' });
    expect(errors[2].error.detail).toContain('Http failure');
    expect(errors[3].error).toEqual({ detail: 'kept', message: 'm' });
  });
});
