import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ROU_PRIVILEGES_CHANGED_EVENT, ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { MY_PRIVILEGES_PATH } from '../constants/privilege.constants';
import { PrivilegeService } from './privilege.service';
import { SessionStore } from './session-store.service';

describe('PrivilegeService', () => {
  const url = `${environment.uamApiUrl}${MY_PRIVILEGES_PATH}`;
  let service: PrivilegeService;
  let http: HttpTestingController;
  let authenticated: boolean;

  beforeEach(() => {
    localStorage.clear();
    authenticated = true;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SessionStore, useValue: { isAuthenticated: () => authenticated } },
      ],
    });
    service = TestBed.inject(PrivilegeService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    http.verify();
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  it('starts idle and pending', () => {
    expect(service.status).toBe('idle');
    expect(service.isPending).toBe(true);
    expect(service.isLoaded).toBe(false);
    expect(service.hasAny(['X'])).toBe(false);
  });

  it('loads the privileges, keeps them in memory and storage and announces the change', () => {
    const changed = vi.fn();
    window.addEventListener(ROU_PRIVILEGES_CHANGED_EVENT, changed);
    service.load().subscribe();
    expect(service.status).toBe('loading');
    http.expectOne(url).flush({ success: true, responseObject: { permissions: ['A', 'B'] } });
    expect(service.isLoaded).toBe(true);
    expect(service.hasAny(['B', 'Z'])).toBe(true);
    expect(service.hasAny(['Z'])).toBe(false);
    expect(JSON.parse(localStorage.getItem(ROU_PRIVILEGES_STORAGE_KEY) ?? '{}').permissions).toEqual(['A', 'B']);
    expect(changed).toHaveBeenCalled();
    window.removeEventListener(ROU_PRIVILEGES_CHANGED_EVENT, changed);
  });

  it('treats a missing permission list as no privileges', () => {
    service.load().subscribe();
    http.expectOne(url).flush({ success: true, responseObject: {} });
    expect(service.isLoaded).toBe(true);
    expect(service.hasAny(['A'])).toBe(false);
  });

  it('becomes failed when UAM refuses or errors and nothing was known before', () => {
    service.load().subscribe();
    http.expectOne(url).flush({ success: false });
    expect(service.isFailed).toBe(true);
    service.load().subscribe();
    http.expectOne(url).flush('boom', { status: 500, statusText: 'x' });
    expect(service.isFailed).toBe(true);
  });

  it('keeps an earlier snapshot when a refresh fails', () => {
    service.load().subscribe();
    http.expectOne(url).flush({ success: true, responseObject: { permissions: ['A'] } });
    service.load().subscribe();
    expect(service.status).toBe('loaded');
    http.expectOne(url).flush('boom', { status: 500, statusText: 'x' });
    expect(service.isLoaded).toBe(true);
    expect(service.hasAny(['A'])).toBe(true);
  });

  it('restores a stored snapshot, and ignores a corrupt or malformed one', () => {
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['S'] }));
    service.restore();
    expect(service.isLoaded).toBe(true);
    expect(service.hasAny(['S'])).toBe(true);
    service.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, '{not json');
    service.restore();
    expect(service.status).toBe('idle');
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: 'nope' }));
    service.restore();
    expect(service.status).toBe('idle');
  });

  it('ensureLoaded fetches only when pending and signed in', () => {
    let done = 0;
    authenticated = false;
    service.ensureLoaded().subscribe(() => done++);
    expect(done).toBe(1);
    authenticated = true;
    service.ensureLoaded().subscribe(() => done++);
    http.expectOne(url).flush({ success: true, responseObject: { permissions: [] } });
    expect(done).toBe(2);
    service.ensureLoaded().subscribe(() => done++);
    expect(done).toBe(3);
  });

  it('clear forgets everything and removes the stored snapshot', () => {
    service.load().subscribe();
    http.expectOne(url).flush({ success: true, responseObject: { permissions: ['A'] } });
    service.clear();
    expect(service.status).toBe('idle');
    expect(service.hasAny(['A'])).toBe(false);
    expect(localStorage.getItem(ROU_PRIVILEGES_STORAGE_KEY)).toBeNull();
  });

  it('canAccess is open without a key or mapping, and otherwise decided by privileges', () => {
    expect(service.canAccess('')).toBe(true);
    expect(service.canAccess('no_such_screen_key')).toBe(true);
    expect(service.canAccess('view_customers')).toBe(false);
  });
});
