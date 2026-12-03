import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CONFIG_FAQS_URL } from '../../shared/constants/service-urls.constants';
import { EMPTY_FAQ_FILTER } from './faqs.constants';
import { FaqView } from './faqs.models';
import { ConfigFaqsService, shortAnswer, toFaqRequest } from './faqs.service';

const VIEW: FaqView = {
  id: 4,
  question: 'Q',
  answer: 'A',
  audience: 'DRIVER',
  language: 'hi',
  cityCode: 'BLR',
  displayOrder: 2,
  active: true,
  createdBy: null,
  updatedBy: null,
  createdAt: '',
  updatedAt: '',
};

describe('ConfigFaqsService', () => {
  let service: ConfigFaqsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigFaqsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('queries with filters and the one-based page', async () => {
    const result = new Promise((resolve) =>
      service.list(1, 50, { ...EMPTY_FAQ_FILTER, audience: 'DRIVER', language: 'hi', active: true }).subscribe(resolve),
    );
    const req = http.expectOne((r) => r.url === CONFIG_FAQS_URL);
    expect(req.request.params.get('audience')).toBe('DRIVER');
    expect(req.request.params.get('language')).toBe('hi');
    expect(req.request.params.get('active')).toBe('true');
    expect(req.request.params.get('pageSize')).toBe('50');
    expect(req.request.params.has('q')).toBe(false);
    req.flush({ success: true, responseObject: { content: [VIEW], totalElements: 1, totalPages: 1, size: 50, number: 0 } });
    expect(await result).toMatchObject({ total: 1, page: 1, items: [VIEW] });
  });

  it('defaults the language to en and omits a blank city', () => {
    const body = toFaqRequest({ question: ' Q ', answer: ' A ', audience: 'all', language: '', cityCode: '', displayOrder: null, active: false });
    expect(body).toEqual({ question: 'Q', answer: 'A', audience: 'ALL', language: 'en', cityCode: undefined, displayOrder: 0, active: false });
  });

  it('PUTs the whole FAQ when toggling and DELETEs by id', () => {
    service.setActive(VIEW, false).subscribe();
    const put = http.expectOne(`${CONFIG_FAQS_URL}/4`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body.requestObject).toMatchObject({ question: 'Q', answer: 'A', language: 'hi', cityCode: 'BLR', active: false });
    put.flush({ success: true, responseObject: VIEW });

    service.remove(4).subscribe();
    const del = http.expectOne(`${CONFIG_FAQS_URL}/4`);
    expect(del.request.method).toBe('DELETE');
    del.flush({ success: true, message: 'Deleted', responseObject: null });
  });

  it('shortens long answers on one line', () => {
    expect(shortAnswer('a\n b   c', 50)).toBe('a b c');
    expect(shortAnswer('x'.repeat(30), 10)).toBe(`${'x'.repeat(10)}…`);
  });
});
