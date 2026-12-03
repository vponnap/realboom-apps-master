import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { SessionOrganization } from '../models/session-organization.models';
import { sessionTenantId, tokenClaims } from './session-organization.helpers';
import { SessionOrganizationService } from './session-organization.service';

const URL = `${environment.apiUrl}/uam/identity/me/organizations`;

/** An unsigned token carrying the given claims (only the payload is read). */
function tokenWith(claims: Record<string, unknown>): string {
  const payload = btoa(JSON.stringify(claims)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `h.${payload}.s`;
}

describe('session organization helpers', () => {
  it('reads the tenantId claim, and nothing from a missing, unreadable or claim-less token', () => {
    expect(sessionTenantId(tokenWith({ tenantId: 't1' }))).toBe('t1');
    expect(sessionTenantId(tokenWith({ tenantId: '' }))).toBeNull();
    expect(sessionTenantId(tokenWith({ sub: 'u' }))).toBeNull();
    expect(sessionTenantId(null)).toBeNull();
    expect(sessionTenantId('not-a-token')).toBeNull();
    expect(tokenClaims(tokenWith({ a: 1 }))).toEqual({ a: 1 });
    expect(tokenClaims(`h.${btoa('42')}.s`)).toBeNull();
  });
});

describe('SessionOrganizationService', () => {
  let service: SessionOrganizationService;
  let http: HttpTestingController;
  const orgs: SessionOrganization[] = [
    { tenantId: 'default', code: 'DEFAULT', name: 'Default' },
    { tenantId: 't1', code: 'ACME', name: 'Acme Cabs' },
  ];

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(SessionOrganizationService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    http.verify();
    localStorage.removeItem('access_token');
  });

  it('names the organization of the token from the account organizations', () => {
    localStorage.setItem('access_token', tokenWith({ tenantId: 't1' }));
    let name: string | undefined;
    service.current().subscribe((org) => (name = org?.name));
    const req = http.expectOne(URL);
    expect(req.request.method).toBe('GET');
    req.flush({ success: true, responseObject: orgs });
    expect(name).toBe('Acme Cabs');
  });

  it('gives null without a token, without a matching organization, on a failed envelope or on an error', () => {
    const seen: (SessionOrganization | null)[] = [];
    service.current().subscribe((org) => seen.push(org));
    http.expectNone(URL);
    localStorage.setItem('access_token', tokenWith({ tenantId: 'other' }));
    service.current().subscribe((org) => seen.push(org));
    http.expectOne(URL).flush({ success: true, responseObject: orgs });
    service.current().subscribe((org) => seen.push(org));
    http.expectOne(URL).flush({ success: true, responseObject: null });
    service.current().subscribe((org) => seen.push(org));
    http.expectOne(URL).flush({ success: false, message: 'no', responseObject: orgs });
    service.current().subscribe((org) => seen.push(org));
    http.expectOne(URL).flush('down', { status: 503, statusText: 'Unavailable' });
    expect(seen).toEqual([null, null, null, null, null]);
  });
});
