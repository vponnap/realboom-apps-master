import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import { ApiService } from '../shared/services/api-service';
import { DriverReviewDecisionService } from './driver-review-decision.service';
import { DriversViewService } from './drivers-view.service';

describe('DriverReviewDecisionService', () => {
  const base = environment.onboardingApiUrl;
  const http = { get: vi.fn(), post: vi.fn() };
  const api = { get: vi.fn(), post: vi.fn() };
  const view = { normalizeDriverDetail: vi.fn((raw: unknown) => ({ driver: raw })) };
  let service: DriverReviewDecisionService;

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: HttpClient, useValue: http },
        { provide: ApiService, useValue: api },
        { provide: DriversViewService, useValue: view },
      ],
    });
    service = TestBed.inject(DriverReviewDecisionService);
  });

  it('reads the submission under review from its envelope, and fails on an empty or refused one', async () => {
    http.get.mockReturnValue(of({ status: true, data: { id: 's 1', status: 'UNDER_REVIEW', answers: {} } }));
    await expect(firstValueFrom(service.submission('s 1'))).resolves.toEqual({ id: 's 1', status: 'UNDER_REVIEW', answers: {} });
    expect(http.get).toHaveBeenCalledWith(`${base}/admin/onboarding-submissions/s%201`);

    http.get.mockReturnValue(of({ status: false, message: 'Not found' }));
    await expect(firstValueFrom(service.submission('s1'))).rejects.toThrow('Not found');
    http.get.mockReturnValue(of({ status: true }));
    await expect(firstValueFrom(service.submission('s1'))).rejects.toThrow('Onboarding request failed');
  });

  it('streams a document and turns a refused download into the service\'s own reason', async () => {
    const blob = new Blob(['pdf']);
    http.get.mockReturnValue(of(blob));
    await expect(firstValueFrom(service.document('s1', 'licence front'))).resolves.toBe(blob);
    expect(http.get).toHaveBeenCalledWith(`${base}/admin/onboarding-submissions/s1/documents/licence%20front`, { responseType: 'blob' });

    const body = new Blob([JSON.stringify({ detail: 'Document download was rejected' })]);
    http.get.mockReturnValue(throwError(() => new HttpErrorResponse({ error: body, status: 502 })));
    await expect(firstValueFrom(service.document('s1', 'pan'))).rejects.toEqual({
      error: { detail: 'Document download was rejected', message: 'Document download was rejected' },
    });

    http.get.mockReturnValue(throwError(() => new HttpErrorResponse({ error: new Blob(['not json']), status: 502, statusText: 'Bad Gateway', url: 'x' })));
    const plain = await firstValueFrom(service.document('s1', 'pan')).catch((e: { error: { message: string } }) => e.error.message);
    expect(plain).toContain('502');
  });

  it('reads a driver account and normalizes it like the driver page does', async () => {
    api.get.mockReturnValue(of({ id: 'd1' }));
    await expect(firstValueFrom(service.driver('d 1'))).resolves.toEqual({ driver: { id: 'd1' } });
    expect(api.get).toHaveBeenCalledWith('/admin/drivers/d%201');
  });

  it('decides an open review: approve with no body, reject and return with the trimmed note', async () => {
    http.post.mockReturnValue(of({ status: true }));
    await firstValueFrom(service.decideReview('s1', 'APPROVED', 'ignored'));
    await firstValueFrom(service.decideReview('s1', 'REJECTED', '  Licence expired '));
    await firstValueFrom(service.decideReview('s1', 'RETURNED', 'Upload the back side'));

    expect(http.post).toHaveBeenNthCalledWith(1, `${base}/admin/onboarding-reviews/s1/approve`, {});
    expect(http.post).toHaveBeenNthCalledWith(2, `${base}/admin/onboarding-reviews/s1/reject`, { reason: 'Licence expired' });
    expect(http.post).toHaveBeenNthCalledWith(3, `${base}/admin/onboarding-reviews/s1/return`, { reason: 'Upload the back side' });
  });

  it('treats a refused envelope as a failed decision', async () => {
    http.post.mockReturnValue(of({ status: false, message: 'No open review task found' }));
    await expect(firstValueFrom(service.decideReview('s1', 'APPROVED', ''))).rejects.toThrow('No open review task found');
    http.post.mockReturnValue(of({ status: false }));
    await expect(firstValueFrom(service.decideReview('s1', 'APPROVED', ''))).rejects.toThrow('Onboarding request failed');
  });

  it('approves or rejects a driver account with no open review through the driver calls', () => {
    api.post.mockReturnValue(of({}));
    service.decideDriver('d1', 'APPROVED', '').subscribe();
    service.decideDriver('d1', 'REJECTED', ' Blurred photo ').subscribe();

    expect(api.post).toHaveBeenNthCalledWith(1, '/admin/drivers/d1/approve');
    expect(api.post).toHaveBeenNthCalledWith(2, '/admin/drivers/d1/reject', { reason: 'Blurred photo' });
  });
});
