import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { environment } from '../../../environments/environment';
import { ProfileSearchService } from './profile-search-service';

describe('ProfileSearchService', () => {
  let service: ProfileSearchService;
  let http: HttpTestingController;
  const url = `${environment.searchApiUrl}/elastic/matrimony_profile/getall`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ProfileSearchService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('filters by review status and maps index slots to a profile page', () => {
    let page: any;
    service.profiles('PENDING' as never, 0, 10).subscribe((p) => (page = p));
    const req = http.expectOne(url);
    expect(req.request.body.pageNo).toBe(0);
    expect(req.request.body.pageSize).toBe(10);
    expect(req.request.body.searchQuery.group.group[0]).toEqual({ field: 'text3', operator: 'EQ', value: 'PENDING' });
    req.flush({
      success: true,
      object: {
        content: [
          {
            modelKey: 'p1',
            text1: 'Asha',
            text2: 'F',
            text3: 'PENDING',
            text14: 'photo1',
            date1: Date.UTC(1995, 4, 17),
            number1: '165',
            amount1: 500000,
          },
        ],
        totalElements: 25,
        totalPages: 3,
      },
    });
    expect(page.content[0]).toMatchObject({
      id: 'p1',
      fullName: 'Asha',
      gender: 'F',
      reviewStatus: 'PENDING',
      city: null,
      dateOfBirth: '1995-05-17',
      heightCm: 165,
      annualIncome: { code: 'INR', value: 500000 },
      photoIds: ['photo1'],
    });
    expect(page).toMatchObject({ totalElements: 25, totalPages: 3, number: 0, size: 10, first: true, last: false, empty: false, numberOfElements: 1 });
  });

  it('sends no search query without a status and reads figures nested under page', () => {
    let page: any;
    service.profiles(undefined, 2, 10).subscribe((p) => (page = p));
    const req = http.expectOne(url);
    expect(req.request.body.searchQuery).toBeUndefined();
    req.flush({
      success: true,
      object: { content: [{ modelKey: 7 }], page: { totalElements: 21, totalPages: 3 } },
    });
    expect(page.content[0]).toMatchObject({ id: '7', fullName: '', dateOfBirth: '', heightCm: null, annualIncome: null, photoIds: [] });
    expect(page.last).toBe(true);
    expect(page.first).toBe(false);
  });

  it('derives paging figures when the index sends none, and handles an empty answer', () => {
    let page: any;
    service.profiles(undefined, 0, 10).subscribe((p) => (page = p));
    http.expectOne(url).flush({ success: true });
    expect(page).toMatchObject({ content: [], totalElements: 0, totalPages: 1, empty: true, last: true });
  });

  it('surfaces the search error message', () => {
    const onError = vi.fn();
    service.profiles(undefined, 0, 10).subscribe({ error: onError });
    http.expectOne(url).flush({ success: false, errors: ['index down'] });
    expect(onError).toHaveBeenCalledWith({ error: { message: 'index down' } });
  });

  it('falls back to a generic error message', () => {
    const onError = vi.fn();
    service.profiles(undefined, 0, 10).subscribe({ error: onError });
    http.expectOne(url).flush({ success: false });
    expect(onError).toHaveBeenCalledWith({ error: { message: 'Search failed' } });
  });
});
