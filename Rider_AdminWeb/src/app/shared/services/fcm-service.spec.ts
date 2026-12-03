import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { FcmService } from './fcm-service';

describe('FcmService', () => {
  let service: FcmService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(FcmService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('setup and cleanup are currently inert: no request, never reject', async () => {
    await expect(service.setup()).resolves.toBeUndefined();
    await expect(service.cleanup()).resolves.toBeUndefined();
    http.expectNone(() => true);
  });

  it('registers a token with the device endpoint', async () => {
    const registering = (service as unknown as { registerWithBackend: (t: string) => Promise<void> }).registerWithBackend('tok');
    const req = http.expectOne(`${environment.nmsBaseUrl}/devices/fcm-token`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ token: 'tok' });
    req.flush({});
    await registering;
  });
});
