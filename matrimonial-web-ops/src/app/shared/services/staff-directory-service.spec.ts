import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { environment } from '../../../environments/environment';
import { StaffDirectoryService } from './staff-directory-service';

describe('StaffDirectoryService', () => {
  let service: StaffDirectoryService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(StaffDirectoryService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('asks UAM\'s directory for the role and unwraps the answer', () => {
    let result: unknown;
    service.byRole('MATRIMONY_RM', null, 100).subscribe((people) => (result = people));

    const request = http.expectOne((req) => req.url === `${environment.uamApiUrl}/directory/users`);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('roleCode')).toBe('MATRIMONY_RM');
    expect(request.request.params.get('limit')).toBe('100');
    expect(request.request.params.has('q')).toBe(false);
    request.flush({ success: true, responseObject: [{ id: 'u1', displayName: 'Asha', email: 'a@x.com' }] });

    expect(result).toEqual([{ id: 'u1', displayName: 'Asha', email: 'a@x.com' }]);
  });

  it('sends a trimmed search term only when there is one', () => {
    service.byRole('R', '  asha  ', 10).subscribe();
    const request = http.expectOne((req) => req.url.endsWith('/directory/users'));
    expect(request.request.params.get('q')).toBe('asha');
    request.flush({ success: true, responseObject: [] });

    service.byRole('R', '   ', 10).subscribe();
    const blank = http.expectOne((req) => req.url.endsWith('/directory/users'));
    expect(blank.request.params.has('q')).toBe(false);
    blank.flush({ success: true, responseObject: [] });
  });

  it('turns a failed UAM answer into an error the screen can read', () => {
    let caught: unknown;
    service.byRole('R', null, 10).subscribe({ error: (error) => (caught = error) });
    http.expectOne((req) => req.url.endsWith('/directory/users')).flush({ success: false, message: 'No such role' });
    expect((caught as { error: { message: string } }).error.message).toBe('No such role');
  });
});
