import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { OnboardingRuntimeService } from './onboarding-runtime.service';

const BASE = `${environment.onboardingApiUrl}/DRIVER`;

describe('OnboardingRuntimeService', () => {
  let service: OnboardingRuntimeService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(OnboardingRuntimeService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('reads the draft identified by the shared link', () => {
    let franchise = '';
    service.getSubmission('DRIVER', 'shared1').subscribe((s) => franchise = s.franchiseId ?? '');
    const req = http.expectOne(`${BASE}/submissions/shared1`);
    expect(req.request.method).toBe('GET');
    req.flush({ status: true, data: { id: 'shared1', franchiseId: 'f1' } });
    expect(franchise).toBe('f1');
  });

  it('reads the active schema and unwraps the envelope', () => {
    let id = '';
    service.getActiveSchema('DRIVER').subscribe((s) => (id = s.id));
    http.expectOne(`${BASE}/active-schema`).flush({ status: true, data: { id: 's1' } });
    expect(id).toBe('s1');
  });

  it('fits the active schema to the organization code and city only when given', () => {
    service.getActiveSchema('DRIVER', { organizationCode: 'ACME', city: 'Hyderabad' }).subscribe();
    const both = http.expectOne((req) => req.url === `${BASE}/active-schema`);
    expect(both.request.params.get('organizationCode')).toBe('ACME');
    expect(both.request.params.get('city')).toBe('Hyderabad');
    both.flush({ status: true, data: { id: 's1' } });
    service.getActiveSchema('DRIVER', { organizationCode: null, city: 'Pune' }).subscribe();
    const cityOnly = http.expectOne((req) => req.url === `${BASE}/active-schema`);
    expect(cityOnly.request.params.keys()).toEqual(['city']);
    cityOnly.flush({ status: true, data: { id: 's2' } });
    service.getActiveSchema('DRIVER', { organizationCode: 'ACME', city: null }).subscribe();
    const orgOnly = http.expectOne((req) => req.url === `${BASE}/active-schema`);
    expect(orgOnly.request.params.keys()).toEqual(['organizationCode']);
    orgOnly.flush({ status: true, data: { id: 's3' } });
  });

  it('creates and submits a submission', () => {
    const ids: string[] = [];
    service.createSubmission('DRIVER').subscribe((s) => ids.push(s.id));
    const create = http.expectOne(`${BASE}/submissions`);
    expect(create.request.method).toBe('POST');
    create.flush({ status: true, data: { id: 'sub1' } });
    service.submit('DRIVER', 'sub1').subscribe((s) => ids.push(s.id));
    http.expectOne(`${BASE}/submissions/sub1/submit`).flush({ status: true, data: { id: 'sub1-done' } });
    expect(ids).toEqual(['sub1', 'sub1-done']);
  });

  it('patches answers', () => {
    let status = '';
    service.patchAnswers('DRIVER', 'sub1', { a: 1 }).subscribe((s) => (status = s.status));
    const req = http.expectOne(`${BASE}/submissions/sub1`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ answers: { a: 1 } });
    req.flush({ status: true, data: { status: 'IN_PROGRESS' } });
    expect(status).toBe('IN_PROGRESS');
  });

  it('uploads a document as multipart and returns its id', () => {
    let docId = '';
    service.uploadDocument('DRIVER', 'sub1', 'licence', new File(['x'], 'l.png', { type: 'image/png' })).subscribe((d) => (docId = d));
    const req = http.expectOne(`${BASE}/submissions/sub1/documents`);
    const body = req.request.body as FormData;
    expect(body.get('fieldKey')).toBe('licence');
    expect((body.get('file') as File).name).toBe('l.png');
    req.flush({ status: true, data: { documentId: 'doc1' } });
    expect(docId).toBe('doc1');
  });

  it('lists the driver franchise options of the session organization', () => {
    let codes: string[] = [];
    service.getDriverFranchiseOptions().subscribe((list) => (codes = list.map((f) => f.code)));
    const req = http.expectOne(`${environment.onboardingApiUrl}/admin/driver-franchise-options`);
    expect(req.request.method).toBe('GET');
    req.flush({ status: true, data: [{ franchiseId: 'f1', code: 'HYD-01', name: 'North', cityId: 'c1', cityName: 'Hyderabad' }] });
    expect(codes).toEqual(['HYD-01']);
  });

  it('creates a staff submission in a franchise, or company-run with an empty body', () => {
    const ids: string[] = [];
    service.createAdminDriverSubmission('f1').subscribe((s) => ids.push(s.id));
    const inFranchise = http.expectOne(`${environment.onboardingApiUrl}/admin/driver-submissions`);
    expect(inFranchise.request.method).toBe('POST');
    expect(inFranchise.request.body).toEqual({ franchiseId: 'f1' });
    inFranchise.flush({ status: true, data: { id: 'a1' } });
    service.createAdminDriverSubmission(null).subscribe((s) => ids.push(s.id));
    const companyRun = http.expectOne(`${environment.onboardingApiUrl}/admin/driver-submissions`);
    expect(companyRun.request.body).toEqual({});
    companyRun.flush({ status: true, data: { id: 'a2' } });
    expect(ids).toEqual(['a1', 'a2']);
  });

  it('creates a franchise owner submission naming the franchise', () => {
    let id = '';
    service.createFranchiseDriverSubmission('f9').subscribe((s) => (id = s.id));
    const req = http.expectOne(`${environment.onboardingApiUrl}/admin/franchise-driver-submissions`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ franchiseId: 'f9' });
    req.flush({ status: true, data: { id: 'o1' } });
    expect(id).toBe('o1');
  });

  it('turns an unsuccessful envelope into an error carrying the message', () => {
    let message = '';
    service.getActiveSchema('DRIVER').subscribe({ error: (e: Error) => (message = e.message) });
    http.expectOne(`${BASE}/active-schema`).flush({ status: false, message: 'no form' });
    expect(message).toBe('no form');
    service.submit('DRIVER', 'x').subscribe({ error: (e: Error) => (message = e.message) });
    http.expectOne(`${BASE}/submissions/x/submit`).flush({ status: true });
    expect(message).toBe('Onboarding request failed');
  });
});
