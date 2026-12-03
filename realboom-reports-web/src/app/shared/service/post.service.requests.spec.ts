import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { APIPath } from '../api-enum';
import { REPORTS_BASE_URL } from '../constants/reports-url.constants';
import { CommonReqObjectVo } from '../model';
import { PostService } from './post.service';

/** A list path of the report service itself (not the search service): the plain request shapes are checked on it. */
const LEGACY_LIST_PATH = '/legacy/list' as APIPath;

describe('PostService requests', () => {
  let service: PostService;
  let http: HttpTestingController;

  /** Subscribes, expects one request to the path, and returns it after answering with an empty body. */
  function expectPost(call: () => { subscribe: (n?: () => void) => unknown }, path: string) {
    call().subscribe();
    const req = http.expectOne(`${REPORTS_BASE_URL}${path}`);
    expect(req.request.method).toBe('POST');
    req.flush({});
    return req;
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: {} },
        { provide: RouNotificationService, useValue: { error: vi.fn() } },
        { provide: RouPrivilegeAccessService, useValue: { can: vi.fn() } },
      ],
    });
    service = TestBed.inject(PostService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  describe('plain verbs', () => {
    it('GET sends the params, PUT sends the cleaned body and DELETE has no body', () => {
      service.get('/x', undefined).subscribe();
      expect(http.expectOne(`${REPORTS_BASE_URL}/x`).request.method).toBe('GET');
      service.put('/y', { a: 1, b: '' }).subscribe();
      const put = http.expectOne(`${REPORTS_BASE_URL}/y`);
      expect(put.request.method).toBe('PUT');
      expect(put.request.body).toEqual({ a: 1 });
      service.delete('/z').subscribe();
      expect(http.expectOne(`${REPORTS_BASE_URL}/z`).request.method).toBe('DELETE');
      service.getAllData('/all').subscribe();
      expect(http.expectOne(`${REPORTS_BASE_URL}/all`).request.method).toBe('GET');
    });

    it('every verb surfaces the server error', () => {
      const errors: unknown[] = [];
      service.get('/g').subscribe({ error: (e) => errors.push(e) });
      service.put('/p', {}).subscribe({ error: (e) => errors.push(e) });
      service.delete('/d').subscribe({ error: (e) => errors.push(e) });
      service.uploadFile(APIPath.FILE_UPLOAD, new FormData()).subscribe({ error: (e) => errors.push(e) });
      service.postFile(APIPath.FILE_UPLOAD, new FormData()).subscribe({ error: (e) => errors.push(e) });
      http.expectOne(`${REPORTS_BASE_URL}/g`).flush({}, { status: 500, statusText: 'x' });
      http.expectOne(`${REPORTS_BASE_URL}/p`).flush({}, { status: 500, statusText: 'x' });
      http.expectOne(`${REPORTS_BASE_URL}/d`).flush({}, { status: 500, statusText: 'x' });
      http.match(`${REPORTS_BASE_URL}/files/upload`).forEach((r) => r.flush({}, { status: 500, statusText: 'x' }));
      expect(errors.length).toBe(5);
    });
  });

  describe('request envelopes', () => {
    it('doCreate sends a CREATE request object', () => {
      const req = expectPost(() => service.doCreate(LEGACY_LIST_PATH, { n: 1 }), LEGACY_LIST_PATH);
      expect(req.request.body).toEqual({ messageID: LEGACY_LIST_PATH, requestType: 'CREATE', object: { n: 1 } });
    });

    it('doUpdate and doPostAutoSave wrap the object, the latter with the autosave flag', () => {
      expect(expectPost(() => service.doUpdate(LEGACY_LIST_PATH, { n: 1 }), LEGACY_LIST_PATH).request.body).toEqual({ requestObject: { n: 1 } });
      const auto = expectPost(() => service.doPostAutoSave(LEGACY_LIST_PATH, { n: 1 }, false), LEGACY_LIST_PATH);
      expect(auto.request.body.requestObject).toEqual({ n: 1 });
      const dflt = expectPost(() => service.doAutoSave(LEGACY_LIST_PATH, { n: 1 }), LEGACY_LIST_PATH);
      expect(dflt.request.body.autoSave).toBe(true);
    });

    it('inquiries send the id, with the encryption index when given', () => {
      expect(expectPost(() => service.doPostInq(LEGACY_LIST_PATH, 'id1'), LEGACY_LIST_PATH).request.body).toEqual({ requestObject: { id: 'id1' } });
      const enc = expectPost(() => service.doPostInqWithEncryption(LEGACY_LIST_PATH, 'id1', 'idx'), LEGACY_LIST_PATH);
      expect(enc.request.body).toEqual({ requestObject: { id: 'id1' }, updEncryptionIndex: 'idx' });
    });

    it('lists use DESC order and skip an empty cursor', () => {
      const req = expectPost(() => service.doPostGetAll(LEGACY_LIST_PATH, 1, 5), LEGACY_LIST_PATH);
      expect(req.request.body).toEqual({ page: 1, size: 5, sortOrder: 'DESC' });
      const second = expectPost(() => service.doGetAll(LEGACY_LIST_PATH, undefined, undefined, []), LEGACY_LIST_PATH);
      expect(second.request.body).toEqual({ page: 0, size: 10, sortOrder: 'DESC' });
    });

    it('search posts the body as given and the paged search merges page, size and sort defaults', () => {
      expect(expectPost(() => service.doSearch(LEGACY_LIST_PATH, { q: 1 }), LEGACY_LIST_PATH).request.body).toEqual({ q: 1 });
      const paged = expectPost(() => service.doPostGetAllWithSearch(LEGACY_LIST_PATH, 2, 20, { requestObject: { x: 1 } }), LEGACY_LIST_PATH);
      expect(paged.request.body).toEqual({ page: 2, size: 20, sortField: 'id', sortOrder: 'DESC', requestObject: { x: 1 } });
      const custom = expectPost(() => service.doPostGetAllWithSearch(LEGACY_LIST_PATH, 0, 5, { sortField: 'name', sortOrder: 'ASC' }), LEGACY_LIST_PATH);
      expect(custom.request.body.sortField).toBe('name');
      expect(custom.request.body.sortOrder).toBe('ASC');
    });

    it('connection and field helpers send the product, collection and operation', () => {
      const conn = expectPost(() => service.doPostTestConnection(APIPath.MONGO_TESTCONNECTION, 'P', 'c', 'FIELDS'), APIPath.MONGO_TESTCONNECTION);
      expect(conn.request.body).toEqual({ requestObject: { productName: 'P' }, sourceCollection: 'c', operation: 'FIELDS' });
      const custom = expectPost(() => service.doPostTestCustomFields(APIPath.MONGO_TESTCONNECTION, 'P', 'c'), APIPath.MONGO_TESTCONNECTION);
      expect(custom.request.body).toEqual({ requestObject: { productName: 'P', collectionName: 'c' } });
      const mongo = expectPost(() => service.doPostMongoTest(APIPath.MONGO_TESTCONNECTION, { uri: 'u' }, 'c', 'TEST'), APIPath.MONGO_TESTCONNECTION);
      expect(mongo.request.body).toEqual({ requestObject: { uri: 'u' }, sourceCollection: 'c', operation: 'TEST' });
    });

    it('fetch by product only sends the optional parts that are present', () => {
      const bare = expectPost(() => service.doPostFetchByProductName(APIPath.MONGO_TESTCONNECTION, 'P'), APIPath.MONGO_TESTCONNECTION);
      expect(bare.request.body).toEqual({ requestObject: { productName: 'P' } });
      const full = expectPost(() => service.doPostFetchByProductName(APIPath.MONGO_TESTCONNECTION, 'P', 'c', 'op'), APIPath.MONGO_TESTCONNECTION);
      expect(full.request.body).toEqual({ requestObject: { productName: 'P' }, sourceCollection: 'c', operation: 'op' });
    });

    it('pre-token and encrypted autosave carry the encryption fields', () => {
      expect(expectPost(() => service.doPostPreToken(APIPath.PRETOKENIZE_AES, { id: '' }), APIPath.PRETOKENIZE_AES).request.body).toEqual({ requestObject: {} });
      const save = expectPost(() => service.doPostAutoSaveWithEncryption(LEGACY_LIST_PATH, { a: 1 }, 'FINAL_SUBMIT', 'idx'), LEGACY_LIST_PATH);
      expect(save.request.body).toEqual({ requestObject: { a: 1 }, action: 'FINAL_SUBMIT', updEncryptionIndex: 'idx' });
    });

    it('the preview returns the whole response with a blob body', () => {
      let status = 0;
      let body: unknown;
      service.previewReport(APIPath.REPORT_PREVIEW, new CommonReqObjectVo()).subscribe((res) => {
        status = res.status;
        body = res.body;
      });
      const req = http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORT_PREVIEW}`);
      expect(req.request.responseType).toBe('blob');
      req.flush(new Blob(['pdf']));
      expect(status).toBe(200);
      expect(body).toBeInstanceOf(Blob);
    });

    it('exposes the base URL', () => {
      expect(service.getBaseUrl()).toBe(REPORTS_BASE_URL);
    });
  });

  describe('HTML report templates', () => {
    it('starter is a GET of the guide', () => {
      let guide: unknown;
      service.htmlTemplateStarter().subscribe((res) => (guide = res.responseObject));
      const req = http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORTS_HTML_TEMPLATE_STARTER}`);
      expect(req.request.method).toBe('GET');
      req.flush({ success: true, responseObject: { starterHtml: '<p></p>' } });
      expect(guide).toEqual({ starterHtml: '<p></p>' });
    });

    it('preview, create and update wrap the request object and drop empty values', () => {
      const preview = expectPost(() => service.htmlTemplatePreview({ htmlBody: '<p>x</p>', paperSize: 'A4', timeZone: '' }), APIPath.REPORTS_HTML_TEMPLATE_PREVIEW);
      expect(preview.request.body).toEqual({ requestObject: { htmlBody: '<p>x</p>', paperSize: 'A4' } });
      const create = expectPost(() => service.htmlTemplateCreate({
        productName: 'P', templateName: 'T', description: 'D', htmlBody: '<p>x</p>', paperSize: 'A4', orientation: 'PORTRAIT',
      }), APIPath.REPORTS_HTML_TEMPLATE_CREATE);
      expect(create.request.body.requestObject).toMatchObject({ productName: 'P', templateName: 'T', htmlBody: '<p>x</p>' });
      const update = expectPost(() => service.htmlTemplateUpdate({ id: 'H1', htmlBody: '<p>y</p>' }), APIPath.REPORTS_HTML_TEMPLATE_UPDATE);
      expect(update.request.body).toEqual({ requestObject: { id: 'H1', htmlBody: '<p>y</p>' } });
      const del = expectPost(() => service.htmlTemplateDelete('H1'), APIPath.REPORTS_HTML_TEMPLATE_DELETE);
      expect(del.request.body).toEqual({ requestObject: { id: 'H1' } });
    });

    it('preview, create and update leave errors to the screen (no generic toast); delete raises the toast', () => {
      const notifier = TestBed.inject(RouNotificationService) as unknown as { error: ReturnType<typeof vi.fn> };
      const errors: HttpErrorResponse[] = [];
      service.htmlTemplatePreview({ htmlBody: 'x' }).subscribe({ error: (e: HttpErrorResponse) => errors.push(e) });
      service.htmlTemplateCreate({ productName: 'P', templateName: 'T', description: 'D', htmlBody: 'x', paperSize: 'A4', orientation: 'PORTRAIT' })
        .subscribe({ error: (e: HttpErrorResponse) => errors.push(e) });
      service.htmlTemplateUpdate({ id: 'H1' }).subscribe({ error: (e: HttpErrorResponse) => errors.push(e) });
      const invalid = { success: false, message: 'refused', responseObject: { code: 'HTML_TEMPLATE_INVALID' } };
      http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORTS_HTML_TEMPLATE_PREVIEW}`).flush(invalid, { status: 400, statusText: 'Bad Request' });
      http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORTS_HTML_TEMPLATE_CREATE}`).flush(invalid, { status: 400, statusText: 'Bad Request' });
      http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORTS_HTML_TEMPLATE_UPDATE}`).flush(invalid, { status: 400, statusText: 'Bad Request' });
      expect(errors.map((e) => e.error.responseObject.code)).toEqual(['HTML_TEMPLATE_INVALID', 'HTML_TEMPLATE_INVALID', 'HTML_TEMPLATE_INVALID']);
      expect(notifier.error).not.toHaveBeenCalled();
      service.htmlTemplateDelete('H1').subscribe({ error: () => undefined });
      http.expectOne(`${REPORTS_BASE_URL}${APIPath.REPORTS_HTML_TEMPLATE_DELETE}`).flush({ message: 'gone' }, { status: 404, statusText: 'Not Found' });
      expect(notifier.error).toHaveBeenCalledWith('gone');
    });
  });

  describe('toast helpers', () => {
    it('showToast adds a message that disappears after three seconds', () => {
      vi.useFakeTimers();
      service.showToast('SUCCESS', 'text', 'title');
      expect(service.toastMessages.length).toBe(1);
      expect(service.toastMessages[0]).toMatchObject({ type: 'SUCCESS', text: 'text', title: 'title' });
      vi.advanceTimersByTime(3000);
      expect(service.toastMessages).toEqual([]);
    });

    it('keeps at most six queued toasts, newest first, and removes one by id', () => {
      const toast = (id: number) => ({ id, type: 'INFO', message: 'm' }) as never;
      for (let i = 1; i <= 8; i++) service.show(toast(i));
      let current: Array<{ id: number }> = [];
      service.toasts$.subscribe((t) => (current = t as never)).unsubscribe();
      expect(current.map((t) => t.id)).toEqual([8, 7, 6, 5, 4, 3]);
      service.remove(7);
      service.toasts$.subscribe((t) => (current = t as never)).unsubscribe();
      expect(current.map((t) => t.id)).toEqual([8, 6, 5, 4, 3]);
    });
  });
});
