import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { FRANCHISE_URL } from '../franchise-admin/franchise-admin.constants';
import { DriverFranchiseLinkService } from './driver-franchise-link.service';

const ok = <T>(responseObject: T) => ({ success: true, message: 'Success', responseObject });

describe('DriverFranchiseLinkService', () => {
  let service: DriverFranchiseLinkService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(DriverFranchiseLinkService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('links a driver with the user id and the known details only (never an organization)', () => {
    let result: unknown;
    service.link('f 1', 'd1', { name: 'Asha', phone: '', email: undefined }).subscribe((r) => (result = r));
    const req = http.expectOne(`${FRANCHISE_URL}/admin/f%201/drivers`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ requestObject: { userId: 'd1', name: 'Asha', phone: undefined, email: undefined } });
    req.flush(ok({ memberId: 'm1', franchiseId: 'f 1', userId: 'd1', created: true }));
    expect(result).toEqual({ memberId: 'm1', franchiseId: 'f 1', userId: 'd1', created: true });
  });

  it('removes a driver from a franchise', () => {
    let done = false;
    service.unlink('f1', 'd/1').subscribe(() => (done = true));
    const req = http.expectOne(`${FRANCHISE_URL}/admin/f1/drivers/d%2F1`);
    expect(req.request.method).toBe('DELETE');
    req.flush(ok(null));
    expect(done).toBe(true);
  });
});
