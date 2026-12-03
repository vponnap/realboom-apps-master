import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { USER_LOOKUP_CHUNK, USER_LOOKUP_PATH } from '../constants/user-names.constants';
import { UserSummary } from '../models/user-summary.models';
import { UserNamesService } from './user-names.service';

function user(id: string): UserSummary {
  return { id, userName: `u${id}`, displayName: `User ${id}`, email: `${id}@x.y` } as unknown as UserSummary;
}

describe('UserNamesService', () => {
  let service: UserNamesService;
  let http: HttpTestingController;
  const url = `${environment.apiUrl}${USER_LOOKUP_PATH}`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(UserNamesService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('resolves nothing without any call for an empty or blank id list', () => {
    let size = -1;
    service.resolve([null, undefined, '']).subscribe((m) => (size = m.size));
    expect(size).toBe(0);
  });

  it('looks up distinct ids once and returns only the ones found', () => {
    let found: Map<string, UserSummary> | null = null;
    service.resolve(['a', 'b', 'a', null]).subscribe((m) => (found = m));
    const req = http.expectOne((r) => r.url === url);
    expect(req.request.params.get('ids')).toBe('a,b');
    req.flush({ responseObject: [user('a')] });
    expect([...found!.keys()]).toEqual(['a']);
  });

  it('answers repeat ids (including unresolved ones) from the cache', () => {
    service.resolve(['a', 'b']).subscribe();
    http.expectOne((r) => r.url === url).flush({ responseObject: [user('a')] });

    let found: Map<string, UserSummary> | null = null;
    service.resolve(['a', 'b']).subscribe((m) => (found = m));
    http.expectNone((r) => r.url === url);
    expect([...found!.keys()]).toEqual(['a']);
  });

  it('splits large lookups into chunks', () => {
    const ids = Array.from({ length: USER_LOOKUP_CHUNK + 1 }, (_, i) => `id${i}`);
    let found: Map<string, UserSummary> | null = null;
    service.resolve(ids).subscribe((m) => (found = m));
    const reqs = http.match((r) => r.url === url);
    expect(reqs.map((r) => r.request.params.get('ids')!.split(',').length)).toEqual([USER_LOOKUP_CHUNK, 1]);
    reqs[0].flush({ responseObject: [user('id0')] });
    reqs[1].flush({});
    expect([...found!.keys()]).toEqual(['id0']);
  });

  it('leaves ids unresolved, and retries them later, when the lookup fails', () => {
    let found: Map<string, UserSummary> | null = null;
    service.resolve(['a']).subscribe((m) => (found = m));
    http.expectOne((r) => r.url === url).flush('x', { status: 403, statusText: 'Forbidden' });
    expect(found!.size).toBe(0);

    service.resolve(['a']).subscribe((m) => (found = m));
    http.expectOne((r) => r.url === url).flush({ responseObject: [user('a')] });
    expect(found!.has('a')).toBe(true);
  });
});
