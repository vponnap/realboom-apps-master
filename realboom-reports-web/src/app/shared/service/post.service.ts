import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, catchError, map, Observable, Subject, throwError } from 'rxjs';
import { APIPath } from '../api-enum';
import { CommonInqReqObject, CommonReqObject, CommonReqObjectVo, DetailErrorModule, ErrorMessageModule, NotifObj, ProToast, ReqObjectModule, ResObjectModule, ToastMessage } from '../model';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { REPORTS_BASE_URL, SEARCH_BASE_URL } from '../constants/reports-url.constants';
import { LEGACY_PRIVILEGE_NUMBER_CODES } from '../../core/constants/reports-privileges.constants';
import { removeEmptyValues } from '../utils/request-cleaner.util';
import {
  HtmlPreviewRequest, HtmlPreviewResponse, HtmlTemplateCreateRequest, HtmlTemplateGuide, HtmlTemplateRecord, HtmlTemplateUpdateRequest,
  ReportsApiEnvelope,
} from '../html-template.model';
import { SEARCH_LIST_ACTION, SEARCH_LIST_SUFFIX } from './reports-search.constants';
import {
  isSearchPath, LegacyListRequest, LegacyListResponse, searchModelOf, SearchListResponse, toLegacyResponse, toSearchRequest,
} from './reports-search.helpers';

@Injectable({
  providedIn: 'root'
})
export class PostService {
  localePattern1 = "^(?!\\s+$)(?:[a-zA-Z](?!.*[\\s]{2})[a-zA-Z\\s]*)?$";
  localePattern2 = "^(?!\\s+$)(?:[a-zA-Z0-9](?!.*[\\s]{2})[a-zA-Z0-9\\s]*)?$";
  localePattern3 = "^[a-zA-Z]+$";
  localePattern4 = "^[a-zA-Z0-9]+$";
  localePattern5 = "^(?!\\s+$)(?:[a-zA-Z0-9](?!.*[\\s]{2})[a-zA-Z0-9\\s_\\-]*)?$";
  localePattern6 = "^(?!\\s+$)(?:[a-zA-Z0-9#](?!.*[\\s]{2})[a-zA-Z0-9,.@#$&\\=;:_\\-\\+\\/ ]*)?$";
  localePattern7 = "^(?!\\s+$)(?:[a-zA-Z0-9#/](?!.*[\\s]{2})[a-zA-Z0-9,.@#$&\\=;:_\\-\\+\\/ ]*)?$";
  localePattern8 = '^(?!\\s+$)(?:[a-zA-Z0-9#{](?!.*[\\s]{2})[a-zA-Z0-9\\s,.@#$&=\\;:_\\-\\+\\/\\{\\}\\"\\\]*)?$';
  urlPattern = "^(?:(?:(?:(?:https?|ftp):)?\\/\\/)|www\\.)(?:\S+(?::\S*)?@)?(?:(?!(?:10|127)(?:\.\d{1,3}){3})(?!(?:169\.254|192\.168)(?:\.\d{1,3}){2})(?!172\.(?:1[6-9]|2\d|3[0-1])(?:\.\d{1,3}){2})(?:[1-9]\d?|1\d\d|2[01]\d|22[0-3])(?:\.(?:1?\d{1,2}|2[0-4]\d|25[0-5])){2}(?:\.(?:[1-9]\d?|1\d\d|2[0-4]\d|25[0-4]))|(?:(?:[a-z0-9\u00a1-\uffff][a-z0-9\u00a1-\uffff_-]{0,62})?[a-z0-9\u00a1-\uffff]\.)+(?:[a-z\u00a1-\uffff]{2,}\.?))(?::\d{2,5})?(?:[/?#]\S*)?$";
  urlPattern1 = "^(?:(?:(?:(?:https?|ftp):)?\\/\\/)|www\\.)(?:\S+(?::\S*)?@)?(?:(?!(?:10|127)(?:\.\d{1,3}){3})(?!(?:169\.254|192\.168)(?:\.\d{1,3}){2})(?!172\.(?:1[6-9]|2\d|3[0-1])(?:\.\d{1,3}){2})(?:[1-9]\d?|1\d\d|2[01]\d|22[0-3])(?:\.(?:1?\d{1,2}|2[0-4]\d|25[0-5])){2}(?:\.(?:[1-9]\d?|1\d\d|2[0-4]\d|25[0-4]))|(?:(?:[a-z0-9\u00a1-\uffff][a-z0-9\u00a1-\uffff_-]{0,62})?[a-z0-9\u00a1-\uffff]\.)+(?:[a-z\u00a1-\uffff]{2,}\.?))(?::\d{2,5})?(?:[/?#][^\s]*)?$";
  emailPattern = "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$";
  localNotifs: Array<NotifObj> = new Array<NotifObj>();
  public message: any = new Subject();
  public isMobileMenu = false
  public isMobile = false;
  isCollapsed = true;
  fileType: any
  showLayout = false;
  constructor(public http: HttpClient, public router: Router,
    private notifier: RouNotificationService, private privileges: RouPrivilegeAccessService) {

  }

  /** Absolute URL of an endpoint: relative paths (the APIPath values) are appended to the reports base URL. */
  private abs(url: string): string {
    return url.startsWith('http') ? url : `${REPORTS_BASE_URL}${url}`;
  }

  /**
   * Replaces the original ErrorInterceptor (a federated remote cannot add interceptors to the host's HttpClient):
   * every failed call shows the server's message, or a generic text, as an error toast. The original also cleared
   * the browser storage on a 401; that is not done here because the session belongs to Rider_Web, which handles it.
   */
  private notifyError(error: HttpErrorResponse): Observable<never> {
    const message = error?.error?.message || error?.error?.errors?.[0] || 'Something went wrong. Please try again.';
    this.notifier.error(message);
    return throwError(() => error);
  }
  toastMessages: ToastMessage[] = [];
  showToast(type: 'SUCCESS' | 'ERROR' | 'INFO' | 'WARNING', text: string, title: string): void {
    const toast: ToastMessage = {
      id: Date.now() + Math.random(),
      type,
      text,
      title
    };
    this.toastMessages.push(toast);
    setTimeout(() => {
      this.toastMessages = this.toastMessages.filter(t => t.id !== toast.id);
    }, 3000);
  }
  private _toasts = new BehaviorSubject<ProToast[]>([]);
  toasts$ = this._toasts.asObservable();

  show(toast: ProToast) {
    this._toasts.next([toast, ...this._toasts.value].slice(0, 6));
  }

  remove(id: ProToast['id']) {
    this._toasts.next(this._toasts.value.filter(t => t.id !== id));
  }
  /* ===================== BASIC HTTP ===================== */

  get<T>(url: string, params?: HttpParams): Observable<T> {
    return this.http.get<T>(this.abs(url), { params }).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  post<T>(url: string, body: any): Observable<T> {
    return this.http.post<T>(this.abs(url), removeEmptyValues(body)).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  put<T>(url: string, body: any): Observable<T> {
    return this.http.put<T>(this.abs(url), removeEmptyValues(body)).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  delete<T>(url: string): Observable<T> {
    return this.http.delete<T>(this.abs(url)).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  /* ===================== CORE POST WRAPPERS ===================== */

  private postObservable<T>(messageId: string, payload: any): Observable<T> {
    return this.http.post<T>(this.abs(messageId), removeEmptyValues(payload)).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  private postBlob(messageId: string, payload: any): Observable<HttpResponse<Blob>> {
    return this.http.post(this.abs(messageId), removeEmptyValues(payload), {
      observe: 'response',
      responseType: 'blob'
    }).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  /* ===================== CREATE / UPDATE ===================== */

  doCreate(messageId: APIPath, obj: any) {
    const req = new ReqObjectModule();
    req.messageID = messageId;
    req.requestType = 'CREATE';
    req.object = obj;

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doUpdate(messageId: APIPath, obj: any) {
    const req = new CommonReqObjectVo();
    req.requestObject = obj;

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doAutoSave(messageId: APIPath, obj: any, autoSave = true) {
    const req = new CommonReqObjectVo();
    req.requestObject = obj;
    req.autoSave = autoSave;

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  /* ===================== INQUIRY ===================== */

  doInquire(messageId: APIPath, id: string) {
    const inq = new CommonInqReqObject();
    inq.id = id;
    const req = new CommonReqObjectVo();
    req.requestObject = inq;
    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doInquireWithEncryption(
    messageId: APIPath,
    id: string,
    encryptionIndex: string
  ) {
    const inq = new CommonInqReqObject();
    inq.id = id;

    const req = new CommonReqObjectVo();
    req.requestObject = inq;
    req.updEncryptionIndex = encryptionIndex;

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  /* ===================== FETCH / LIST ===================== */

  /** A list of the search service (`@search/<model>` paths), answered in the shape the screens read. */
  private searchList(path: string, legacy: LegacyListRequest): Observable<LegacyListResponse> {
    const model = searchModelOf(path);
    const url = `${SEARCH_BASE_URL}${SEARCH_LIST_SUFFIX}/${model}${SEARCH_LIST_ACTION}`;
    return this.http.post<SearchListResponse>(url, toSearchRequest(model, legacy)).pipe(
      map((response) => toLegacyResponse(model, response)),
      catchError((e: HttpErrorResponse) => this.notifyError(e))
    );
  }

  doGetAll(messageId: APIPath, page = 0, size = 10, searchAfter: any): Observable<any> {
    if (isSearchPath(messageId)) {
      return this.searchList(messageId, { page, size, sortOrder: 'DESC' });
    }
    const req = new CommonReqObject();
    req.page = page;
    req.size = size;
    req.sortOrder = 'DESC';

    if (searchAfter?.length) {
      req.searchAfter = searchAfter;
    }

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doSearch(messageId: APIPath, body: any) {
    return this.postObservable<ResObjectModule>(messageId, body);
  }

  /* ===================== FILE / BLOB ===================== */

  uploadFile(messageId: APIPath, formData: FormData) {
    return this.http.post(this.abs(messageId), formData).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  previewReport(messageId: APIPath, req: CommonReqObjectVo) {
    return this.postBlob(messageId, req);
  }

  /* ===================== TEST / UTILITY ===================== */
  public doPostTestConnection(messageId: APIPath, productName: string, sourceCollection: string, operation: string) {
    const reqData = new CommonReqObjectVo();
    let obj = {
      "productName": productName
    }
    reqData.requestObject = obj;
    reqData.sourceCollection = sourceCollection;
    reqData.operation = operation;
    return this.postObservable<ResObjectModule>( messageId,reqData);
  }

  doPostGetAllWithSearch(
    messageId: APIPath,
    pageNumber: number,
    pageSize: number,
    requestBody: any
  ): Observable<any> {
    const req = {
      page: pageNumber,
      size: pageSize,
      sortField: requestBody?.sortField ?? 'id',
      sortOrder: requestBody?.sortOrder ?? 'DESC',
      ...requestBody
    };
    if (isSearchPath(messageId)) {
      return this.searchList(messageId, req);
    }
    return this.postObservable(messageId, req);
  }
  doPostInq(messageId: APIPath, id: string) {
    return this.doInquire(messageId, id);
  }

  doPostTestCustomFields(
    messageId: APIPath,
    productName: string,
    sourceCollection: string
  ) {
    const req = new CommonReqObjectVo();
    req.requestObject = {
      productName,
      collectionName: sourceCollection
    };

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doPost(messageId: APIPath, reqObj: any) {
    const req = new CommonReqObjectVo();
    req.requestObject = reqObj;
    return this.postObservable<ResObjectModule>(messageId, req);
  }
  doPostAutoSave(messageId: APIPath, reqObj: any, autosave: boolean) {
    return this.doAutoSave(messageId, reqObj, autosave);
  }
  getAllData(apiURL: string) {
    return this.get(apiURL);
  }
  doPostFetchByProductName(
    messageId: APIPath,
    productName: string,
    sourceCollection?: string,
    operation?: string
  ) {
    const req = new CommonReqObjectVo();
    req.requestObject = { productName };

    if (sourceCollection) {
      req.sourceCollection = sourceCollection;
    }

    if (operation) {
      req.operation = operation;
    }

    return this.postObservable<ResObjectModule>(messageId, req);
  }






  /** Base URL of Rider_ReportService (`<gateway>/api/v1/reports`); the original app's BaseUrlInterceptor did this. */
  getBaseUrl(): string {
    return REPORTS_BASE_URL;
  }
  doPostPreToken(messageId: string, reqObj: any) {
    const req = new CommonReqObjectVo();
    req.requestObject = reqObj;

    return this.postObservable<ResObjectModule>(messageId, req);
  }

  doPostInqWithEncryption(
    messageId: APIPath,
    id: string,
    updEncryptionIndex: string
  ) {
    return this.doInquireWithEncryption(messageId, id, updEncryptionIndex);
  }

  doPostMongoTest(
    messageId: APIPath,
    reqObj: any,
    sourceCollection: string,
    operation: string
  ) {
    const req = new CommonReqObjectVo();
    req.requestObject = reqObj;
    req.sourceCollection = sourceCollection;
    req.operation = operation;
    return this.postObservable<ResObjectModule>(messageId, req);
  }
  doPostAutoSaveWithEncryption(
    messageId: APIPath,
    reqObj: any,
    action: string,
    updEncryptionIndex: string
  ) {
    const req = new CommonReqObjectVo();
    req.requestObject = reqObj;
    req.action = action;
    req.updEncryptionIndex = updEncryptionIndex;

    return this.postObservable<ResObjectModule>(messageId, req);
  }
  /**
   * Adapter for the original bit-string privilege read: the privilege number is mapped to its privilege code
   * (LEGACY_PRIVILEGE_NUMBER_CODES) and answered from the privileges Rider_Web saved at sign-in. An unmapped number
   * is denied.
   */
  getPriv(id: number): boolean {
    const code = LEGACY_PRIVILEGE_NUMBER_CODES[id];
    return code ? this.privileges.can(code) : false;
  }
  doPostGetAll(
    messageId: APIPath,
    pageNumber: number,
    pageSize: number,
    searchAfter: any[] | null = null
  ) {
    return this.doGetAll(messageId, pageNumber, pageSize, searchAfter);
  }
  postFile(messageId: APIPath, formData: FormData) {
    return this.http.post(this.abs(messageId), formData).pipe(catchError((e: HttpErrorResponse) => this.notifyError(e)));
  }

  /* ===================== HTML REPORT TEMPLATES ===================== */

  /**
   * A call whose errors the screen shows itself (field errors, removed constructs, render limits), so no generic error
   * toast is raised: the HttpErrorResponse reaches the subscriber unchanged.
   */
  private postQuiet<T>(url: APIPath, requestObject: object): Observable<T> {
    return this.http.post<T>(this.abs(url), removeEmptyValues({ requestObject }));
  }

  /** Starter template, placeholder reference, page options and limits for the HTML template editor. */
  htmlTemplateStarter(): Observable<ReportsApiEnvelope<HtmlTemplateGuide>> {
    return this.get<ReportsApiEnvelope<HtmlTemplateGuide>>(APIPath.REPORTS_HTML_TEMPLATE_STARTER);
  }

  /** Renders a template with sample data (nothing is saved); errors are left to the editor (it previews while typing). */
  htmlTemplatePreview(request: HtmlPreviewRequest): Observable<ReportsApiEnvelope<HtmlPreviewResponse>> {
    return this.postQuiet<ReportsApiEnvelope<HtmlPreviewResponse>>(APIPath.REPORTS_HTML_TEMPLATE_PREVIEW, request);
  }

  /** Creates an HTML template (201 with the template); a 400 carries the field errors and removed constructs. */
  htmlTemplateCreate(request: HtmlTemplateCreateRequest): Observable<ReportsApiEnvelope<HtmlTemplateRecord>> {
    return this.postQuiet<ReportsApiEnvelope<HtmlTemplateRecord>>(APIPath.REPORTS_HTML_TEMPLATE_CREATE, request);
  }

  /** Updates an HTML template (omitted fields keep their value). */
  htmlTemplateUpdate(request: HtmlTemplateUpdateRequest): Observable<ReportsApiEnvelope<HtmlTemplateRecord>> {
    return this.postQuiet<ReportsApiEnvelope<HtmlTemplateRecord>>(APIPath.REPORTS_HTML_TEMPLATE_UPDATE, request);
  }

  /** Soft-deletes an HTML template (the style-template delete refuses HTML templates). */
  htmlTemplateDelete(id: string): Observable<ReportsApiEnvelope<HtmlTemplateRecord>> {
    return this.postObservable<ReportsApiEnvelope<HtmlTemplateRecord>>(APIPath.REPORTS_HTML_TEMPLATE_DELETE, { requestObject: { id } });
  }
}
