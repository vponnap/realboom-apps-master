import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { HttpClient } from '@angular/common/http';
import { DriverReviewsService, reviewOf, reviewToDriver } from './driver-reviews.service';
import { OpenReviewItem } from './drivers.models';

describe('DriverReviewsService', () => {
  const api = { get: vi.fn() };
  const item = (over: Partial<OpenReviewItem> = {}): OpenReviewItem => ({
    typeCode: 'DRIVER', subjectId: 'd1', stepName: 'Final approval', reference: 'DRV-2026-000001', ...over,
  });

  beforeEach(() => {
    api.get.mockReset();
    TestBed.configureTestingModule({ providers: [{ provide: HttpClient, useValue: api }] });
  });

  it('reads the onboarding open-reviews list ({ status, data }) and keeps only driver reviews, including one with no account id yet', () => {
    api.get.mockReturnValue(of({ status: true, data: [item(), item({ typeCode: 'CUSTOMER', subjectId: 'c1' }), item({ subjectId: undefined })] }));
    let result: OpenReviewItem[] = [];
    TestBed.inject(DriverReviewsService).openDriverReviews().subscribe((r) => (result = r));
    expect(api.get).toHaveBeenCalledWith(expect.stringMatching(/\/admin\/onboarding-reviews$/));
    expect(result.map((r) => r.subjectId)).toEqual(['d1', undefined]);
  });

  it('answers an empty list when the call fails or returns nothing, so the drivers list is not affected', () => {
    let result: OpenReviewItem[] | undefined;
    api.get.mockReturnValue(throwError(() => ({ status: 502 })));
    TestBed.inject(DriverReviewsService).openDriverReviews().subscribe((r) => (result = r));
    expect(result).toEqual([]);
    api.get.mockReturnValue(of(null));
    TestBed.inject(DriverReviewsService).openDriverReviews().subscribe((r) => (result = r));
    expect(result).toEqual([]);
    api.get.mockReturnValue(of({ status: false, data: [item()] }));
    TestBed.inject(DriverReviewsService).openDriverReviews().subscribe((r) => (result = r));
    expect(result).toEqual([]);
  });

  it('describes a review by its step and reference, blank when the API sent none', () => {
    expect(reviewOf(item())).toEqual({ stepName: 'Final approval', reference: 'DRV-2026-000001', submissionId: '' });
    expect(reviewOf(item({ submissionId: 's1' }))).toEqual({ stepName: 'Final approval', reference: 'DRV-2026-000001', submissionId: 's1' });
    expect(reviewOf({})).toEqual({ stepName: '', reference: '', submissionId: '' });
  });

  it('turns an open review into an under-review applicant row from the form answers', () => {
    const row = reviewToDriver(item({
      answers: { fullName: 'Ravi', mobile: '+919876543210', email: 'r@x.co', vehicleType: 'AUTO', vehicleRegistrationNumber: 'KA01AB1234', blank: '' },
    }));
    expect(row).toEqual(expect.objectContaining({
      fullName: 'Ravi', phone: '+919876543210', email: 'r@x.co', vehicle_type: 'AUTO', vehicle_number: 'KA01AB1234',
      status: 'UNDER_REVIEW', reviewOnly: true, review: { stepName: 'Final approval', reference: 'DRV-2026-000001', submissionId: '' },
    }));
    expect(reviewToDriver(item({ answers: undefined })).fullName).toBeUndefined();
  });
});
