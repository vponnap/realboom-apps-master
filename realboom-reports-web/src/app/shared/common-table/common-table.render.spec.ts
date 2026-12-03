import { HttpClient } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { RptDialogService } from '../dialog/rpt-dialog.service';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouAppDialogService, RouTimezoneService } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { captureDownloads } from '../../../testing/downloads';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../api-enum';
import { LoaderService } from '../service/loader.service';
import { NotificationService } from '../service/notification.service';
import { PostService } from '../service/post.service';
import { ToastService } from '../service/toast.service';
import { SharedModule } from '../shared.module';
import { CommonTableComponent } from './common-table.component';
import { CommonSearchComponent } from '../common-search/common-search.component';
import { searchObj } from '../model';
import { AuditLogViewComponent } from '../../reports-generic/audit-log-view/audit-log-view.component';
import { JobLogsViewComponent } from '../../reports-generic/job-logs-view/job-logs-view.component';
import { ReportConfigurationViewComponent } from '../../reports-generic/report-configuration-view/report-configuration-view.component';
import { ReportPreviewComponent } from '../../reports-generic/report-preview/report-preview.component';
import { ReportTemplateViewComponent } from '../../reports-generic/report-template-view/report-template-view.component';
import { ReportsCustomFieldConfigViewComponent } from '../../reports-generic/reports-custom-field-config-view/reports-custom-field-config-view.component';
import { SelectProductComponent } from '../../reports-generic/select-product/select-product.component';
import { SystemConfigViewComponent } from '../../reports-generic/system-config-view/system-config-view.component';

type Spy = ReturnType<typeof vi.fn>;

const ROWS = {
  REPORTS: [
    { id: 'r1', fileName: 'daily-1.pdf', fileStatus: 'GENERATED', productName: 'P', filePath: '/x', fileStorageChannel: 'SFTP' },
    { id: 'r2', fileName: 'broken-2.pdf', fileStatus: 'FAILED', productName: 'P', fileStorageChannel: 'CLOUD' },
  ],
  OTHER: [{ id: 'o1', productName: 'P', description: 'd' }],
};

describe('CommonTableComponent (rendered)', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<CommonTableComponent>;
  let c: CommonTableComponent;
  let post: Record<'doPostGetAll' | 'doPostGetAllWithSearch' | 'getAllData' | 'doPostInq' | 'previewReport' | 'getBaseUrl' | 'htmlTemplateDelete', Spy>;
  let toaster: { success: Spy; error: Spy };
  let http: { post: Spy; get: Spy };
  let router: { navigate: Spy };
  let dialog: { open: Spy };
  let confirm: Spy;
  let notification: { notifications: unknown; chatResponse$: unknown; sendMessageToBackend: Spy };
  let params: BehaviorSubject<Record<string, string>>;
  const root = () => fixture.nativeElement as HTMLElement;
  const buttons = (title: string) => Array.from(root().querySelectorAll<HTMLButtonElement>(`button[aria-label$="${title}"]`));

  async function open(tableId: string, privileges: string[] = Object.values(REPORTS_PRIVILEGES), rows: unknown[] = tableId === 'REPORTS' ? ROWS.REPORTS : ROWS.OTHER): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    post = {
      doPostGetAll: vi.fn(() => of({ success: true, message: 'ok', responseObject: { content: rows, totalElements: 25 } })),
      doPostGetAllWithSearch: vi.fn(() => of({ success: true, message: 'ok', responseObject: { records: [rows[0]], total: 1, nextSearchAfter: ['n'] } })),
      getAllData: vi.fn(() => of({ success: true, message: 'ok', responseObject: [{ productName: 'P1' }] })),
      doPostInq: vi.fn(() => of({ message: 'deleted' })),
      previewReport: vi.fn(() => of({ status: 'QUEUED', message: 'queued' })),
      getBaseUrl: vi.fn(() => 'http://api'),
      htmlTemplateDelete: vi.fn(() => of({ message: 'html deleted' })),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    http = { post: vi.fn(() => of({ responseObject: { presignedUrl: 'http://s3/x' } })), get: vi.fn(() => of(new Blob(['x']))) };
    router = { navigate: vi.fn() };
    dialog = { open: vi.fn(() => ({ afterClosed: () => of(null) })) };
    confirm = vi.fn(() => of(true));
    notification = { notifications: [], chatResponse$: of(null), sendMessageToBackend: vi.fn() };
    params = new BehaviorSubject<Record<string, string>>({});
    TestBed.configureTestingModule({
      imports: [SharedModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { params, snapshot: { data: { tableId } } } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: HttpClient, useValue: http },
        { provide: Router, useValue: router },
        { provide: LoaderService, useValue: new LoaderService() },
        { provide: NotificationService, useValue: notification },
        { provide: RptDialogService, useValue: dialog },
        { provide: RouAppDialogService, useValue: { confirm } },
        { provide: RouTimezoneService, useValue: { formatDateTime: (v: unknown) => `fmt:${String(v)}` } },
      ],
    });
    fixture = TestBed.createComponent(CommonTableComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the toolbar actions the user holds and a row action per held privilege', async () => {
    await open('REPORTS');
    expect(root().querySelector('app-common-search')).toBeTruthy();
    expect(buttons('view').length).toBe(2);
    expect(buttons('download').length).toBe(1);
    expect(buttons('retry').length).toBe(1);
    expect(buttons('askAi').length).toBe(1);
    expect(c.rows.length).toBe(2);
    expect(c.rowIndex(c.rows[1])).toBe(1);
  });

  it.each([
    ['REPORTS', 'reports.common.page.reports.title', 'reports.common.page.reports.subtitle'],
    ['REPORTS_CONFIGURATION', 'reports.common.page.reportConfig.title', 'reports.common.page.reportConfig.subtitle'],
    ['REPORTS_TEMPLATE', 'reports.common.page.templates.title', 'reports.common.page.templates.subtitle'],
    ['REPORTS_CUSTOM_FIELDS', 'reports.common.page.customFields.title', 'reports.common.page.customFields.subtitle'],
    ['SYSTEM_CONFIGURATION', 'reports.common.page.systemConfig.title', 'reports.common.page.systemConfig.subtitle'],
    ['AUDITLOG', 'reports.common.page.auditLog.title', 'reports.common.page.auditLog.subtitle'],
    ['UNKNOWN_LIST', 'reports.common.page.fallback.title', 'reports.common.page.fallback.subtitle'],
  ])('%s shows its page header and the total count', async (tableId, title, subtitle) => {
    await open(tableId);
    const header = root().querySelector('rou-page-header')!;
    expect(header.textContent).toContain('reports.common.page.kicker');
    expect(header.textContent).toContain(title);
    expect(header.textContent).toContain(subtitle);
    expect(root().querySelector('.table-surface__header .table-kicker')?.textContent).toContain('reports.common.page.total');
    expect(c.totalElements).toBe(25);
  });

  it('hides every action without privileges', async () => {
    await open('REPORTS', ['SOMETHING_ELSE']);
    expect(root().querySelector('app-common-search')).toBeNull();
    expect(root().querySelector('.table-create-btn')).toBeNull();
    expect(buttons('view').length).toBe(0);
    expect(buttons('download').length).toBe(0);
  });

  it('offers create, edit, view and delete on the system configuration list', async () => {
    await open('SYSTEM_CONFIGURATION');
    expect(buttons('edit').length).toBe(1);
    expect(buttons('delete').length).toBe(1);
    root().querySelector<HTMLButtonElement>('.table-create-btn')!.click();
    expect(router.navigate).toHaveBeenCalledWith(['reports/system-config/cre']);
    buttons('edit')[0].click();
    expect(router.navigate).toHaveBeenLastCalledWith(['reports/system-config/o1']);
    buttons('delete')[0].click();
    expect(confirm).toHaveBeenCalled();
    expect(post.doPostInq).toHaveBeenCalled();
  });

  it('the template list has view, edit and delete actions but no create button', async () => {
    await open('REPORTS_TEMPLATE');
    expect(root().querySelector('.table-create-btn')).toBeNull();
    expect(buttons('delete').length).toBe(1);
    buttons('edit')[0].click();
    expect(router.navigate).toHaveBeenLastCalledWith(['reports/report-template/o1']);
    buttons('view')[0].click();
    expect(dialog.open).toHaveBeenLastCalledWith(ReportTemplateViewComponent, expect.objectContaining({ data: { element: ROWS.OTHER[0] } }));
    c.new('REPORTS_TEMPLATE');
    expect(router.navigate).toHaveBeenLastCalledWith(['reports/report-template/cre']);
  });

  it.each([
    ['REPORTS_CUSTOM_FIELDS', ['reports/reports-custom-fields/cre'], ['reports/reports-custom-fields/o1'], ReportsCustomFieldConfigViewComponent],
    ['SYSTEM_CONFIGURATION', ['reports/system-config/cre'], ['reports/system-config/o1'], SystemConfigViewComponent],
    ['REPORTS_CONFIGURATION', null, ['reports/reports-config/o1'], ReportConfigurationViewComponent],
  ])('%s: create, edit and view', async (tableId, createRoute, editRoute, viewComponent) => {
    await open(tableId);
    c.new(tableId);
    if (createRoute) {
      expect(router.navigate).toHaveBeenLastCalledWith(createRoute);
    } else {
      expect(dialog.open).toHaveBeenLastCalledWith(SelectProductComponent, {});
    }
    c.edit(tableId, { id: 'o1' });
    expect(router.navigate).toHaveBeenLastCalledWith(editRoute);
    c.view(tableId, { id: 'o1' });
    expect(dialog.open).toHaveBeenLastCalledWith(viewComponent, { data: { element: { id: 'o1' } } });
  });

  it('opens the preview, the job log and the audit log dialogs', async () => {
    await open('REPORTS');
    c.edit('REPORTS', { id: 'r1' });
    expect(dialog.open).toHaveBeenLastCalledWith(ReportPreviewComponent, expect.objectContaining({ data: { element: { id: 'r1' } }, width: '850px' }));
    c.view('REPORTS', { id: 'r1' });
    expect(dialog.open).toHaveBeenLastCalledWith(JobLogsViewComponent, expect.objectContaining({ data: { element: { id: 'r1' } } }));
    c.view('AUDITLOG', { id: 'a1' });
    expect(dialog.open).toHaveBeenLastCalledWith(AuditLogViewComponent, expect.objectContaining({ data: { element: { id: 'a1' } } }));
    const calls = dialog.open.mock.calls.length;
    c.new('UNKNOWN');
    c.edit('UNKNOWN', {});
    c.view('UNKNOWN', {});
    expect(dialog.open.mock.calls.length).toBe(calls);
    expect(router.navigate).not.toHaveBeenCalledWith(['reports/unknown']);
  });

  it('searches with the filters applied in the inline filter bar and resets on Clear', async () => {
    await open('REPORTS');
    const bar = fixture.debugElement.query(By.directive(CommonSearchComponent)).componentInstance as CommonSearchComponent;
    bar.applied.emit(Object.assign(new searchObj(), { productName: 'P1' }));
    expect(c.filters.productName).toBe('P1');
    expect(c.isSearchActive).toBe(true);
    expect(post.doPostGetAllWithSearch).toHaveBeenCalled();
    bar.cleared.emit();
    expect(c.isSearchActive).toBe(false);
    expect(Object.values(c.filters).filter(Boolean)).toEqual([]);
    c.applyFilters();
    c.clearFilters();
    expect(Object.values(c.filters).filter(Boolean)).toEqual([]);
  });

  it('search uses the nested path of the list, GTE and LTE operators for date ranges, and paging cursors', async () => {
    await open('REPORTS');
    c.filters = Object.assign(c.filters, { fromDate: '01/02/2026', toDate: new Date(2026, 1, 3) });
    c.search(false, true, ['cursor']);
    const body = post.doPostGetAllWithSearch.mock.calls.at(-1)?.[3];
    expect(body.searchAfter).toEqual(['cursor']);
    c.search(true);
    const cleared = post.doPostGetAllWithSearch.mock.calls.at(-1)?.[3];
    expect(cleared.requestObject.group.group[0].group).toEqual([]);
    expect(cleared.searchAfter).toBeNull();
    expect(c.isSearchActive).toBe(false);
    TestBed.resetTestingModule();
  });

  it('search reports a refused and a failed call', async () => {
    await open('REPORTS');
    post.doPostGetAllWithSearch.mockReturnValue(of({ success: false, message: 'refused' }));
    c.search();
    expect(toaster.success).toHaveBeenLastCalledWith(expect.any(String), 'refused');
    post.doPostGetAllWithSearch.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
    c.search();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
    post.doPostGetAllWithSearch.mockReturnValue(throwError(() => ({ message: 'other' })));
    c.search();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'other');
    expect(c.isLoading).toBe(false);
  });

  it('loading errors and an empty answer are handled', async () => {
    await open('REPORTS');
    post.doPostGetAll.mockReturnValue(throwError(() => ({ errorMessage: 'list down' })));
    c.getAll(0, 10);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'list down');
    c.handleGetAllSuccess({ responseObject: {}, totalCount: 7, message: 'm' });
    expect(c.rows).toEqual([]);
    expect(c.totalElements).toBe(7);
    c.handleGetAllSuccess({ responseObject: { records: [{ id: 1 }], total: 3, nextSearchAfter: ['x'] } });
    expect(c.rows.length).toBe(1);
    expect(c.trackById(0, { id: 9 })).toBe(9);
  });

  it('paging goes to a page, changes the page size and ignores out of range pages', async () => {
    await open('REPORTS');
    c.onFooterSize(20);
    expect(c.pageSize).toBe(20);
    expect(post.doPostGetAll).toHaveBeenLastCalledWith(expect.anything(), 0, 20);
    c.currentPage = 2;
    c.onPageSizeChange();
    expect(post.doPostGetAll).toHaveBeenLastCalledWith(expect.anything(), 2, 20);
    c.goToPage(0);
    expect(c.currentPage).toBe(2);
    c.isSearchActive = true;
    const calls = post.doPostGetAll.mock.calls.length;
    c.goToPage(1);
    c.onPageSizeChange();
    expect(post.doPostGetAll.mock.calls.length).toBe(calls);
  });

  it('deleting the last row of a later page goes back one page', async () => {
    await open('REPORTS_TEMPLATE');
    c.currentPage = 2;
    c.rows = [{ id: 'only' }];
    c.deleteRecord({ id: 'only' }, 0);
    expect(c.currentPage).toBe(1);
    expect(post.doPostGetAll).toHaveBeenCalled();
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'cannot' })));
    c.deleteRecord({ id: 'x' }, 0);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'cannot');
    post.doPostInq.mockReturnValue(throwError(() => ({})));
    c.deleteRecord({ id: 'x' }, 0);
    expect(toaster.error).toHaveBeenCalledTimes(2);
  });

  it('downloads a generated report from the presigned URL or directly, and reports failures', async () => {
    await open('REPORTS');
    const downloads = captureDownloads();
    c.downloadReport({ fileName: 'a.pdf', filePath: '/a', productName: 'P', fileStorageChannel: 'CLOUD' } as never);
    expect(http.post).toHaveBeenCalledWith('http://api' + c.downloadurl, { requestObject: { fileName: 'a.pdf', filePath: '/a', productName: 'P', fileStorageChannel: 'CLOUD' } });
    expect(http.get).toHaveBeenCalledWith('http://s3/x', { responseType: 'blob' });
    await vi.waitFor(() => expect(downloads.names()).toEqual(['a.pdf']));
    http.post.mockReturnValue(of({ responseObject: {} }));
    c.downloadReport({ fileName: 'a.pdf', fileStorageChannel: 'CLOUD' } as never);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.common.toasts.invalidDownloadUrl');
    http.post.mockReturnValue(of('binary'));
    c.downloadReport({ fileName: 'a.pdf', fileStorageChannel: 'SFTP' } as never);
    await vi.waitFor(() => expect(downloads.names()).toEqual(['a.pdf', 'a.pdf']));
    downloads.restore();
    http.post.mockReturnValue(throwError(() => ({ errorMessage: 'dl down' })));
    c.downloadReport({ fileName: 'a.pdf' } as never);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'dl down');
    http.post.mockReturnValue(throwError(() => ({})));
    c.downloadReport({ fileName: 'a.pdf' } as never);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.common.toasts.downloadFailed');
  });

  it('retries a failed report and reports the job status', async () => {
    await open('REPORTS');
    buttons('retry')[0].click();
    expect(post.previewReport).toHaveBeenCalledWith(APIPath.RETRY_JOB, expect.objectContaining({ productName: 'P', requestObject: { outputFileName: 'broken' } }));
    expect(toaster.success).toHaveBeenLastCalledWith('queued', expect.any(String));
    post.previewReport.mockReturnValue(of({ status: 'FAILED', message: 'nope' }));
    c.retryReport(ROWS.REPORTS[1] as never);
    expect(toaster.error).toHaveBeenLastCalledWith('nope', expect.any(String));
    post.previewReport.mockReturnValue(of({ status: 'FAILED' }));
    c.retryReport(ROWS.REPORTS[1] as never);
    expect(toaster.error).toHaveBeenLastCalledWith('reports.common.toasts.unexpectedJobStatus', expect.any(String));
    post.previewReport.mockReturnValue(throwError(() => new Error('x')));
    c.retryReport(ROWS.REPORTS[1] as never);
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.common.toasts.retryFailed');
  });

  it('asks the assistant about a generated row and relays chat messages with the signed-in user', async () => {
    await open('REPORTS');
    localStorage.setItem('user_data', JSON.stringify({ email: 'bob@example.com' }));
    buttons('askAi')[0].click();
    expect(c.chatOpen).toBe(true);
    expect(c.chatContext).toEqual({ tableId: 'REPORTS', row: ROWS.REPORTS[0], rowIndex: 0, mode: 'ROW' });
    expect(String(c.chatPrefill)).toContain('daily-1.pdf');
    expect(notification.notifications).toBe(c.chatPrefill);
    c.onChatSend({ text: 'hi', context: c.chatContext, messageId: 'm' });
    expect(notification.sendMessageToBackend).toHaveBeenCalledWith({ message: 'hi', context: c.chatContext, user: 'bob@example.com' });
  });

  it('reloads the list when the route changes and unsubscribes on destroy', async () => {
    await open('REPORTS');
    const calls = post.doPostGetAll.mock.calls.length;
    params.next({ id: 'AUDITLOG' });
    expect(c.tableID).toBe('AUDITLOG');
    expect(post.doPostGetAll.mock.calls.length).toBe(calls + 1);
    c.clearSearch();
    expect(c.currentPage).toBe(1);
    fixture.destroy();
    expect(params.observed).toBe(false);
  });

  it('rebuilds the translated columns when the language changes and renders date cells', async () => {
    await open('REPORTS');
    const before = c.columns;
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('ta', {});
    translate.use('ta');
    expect(c.columns).not.toBe(before);
    expect(c.columns.find((col) => col.key === 'fileName')?.render).toBeUndefined();
    params.next({ id: 'AUDITLOG' });
    const stamp = c.columns.find((col) => col.key === 'timestamp');
    expect(stamp?.render?.({ timestamp: '2026-01-02' })).toBe('fmt:2026-01-02');
    expect(stamp?.render?.({})).toBe('-');
  });

  describe('template list: style and HTML templates', () => {
    const TEMPLATES = [
      { id: 'h1', productName: 'P', templateName: 'Html one', templateKind: 'HTML' },
      { id: 's1', productName: 'P', templateName: 'Style one', templateKind: 'STYLE' },
      { id: 'u1', productName: 'P', templateName: 'Unknown kind' },
    ];
    const P = REPORTS_PRIVILEGES;
    const rowButtons = (row: number, title: string) => Array.from(root().querySelectorAll('tbody tr')[row]?.querySelectorAll<HTMLButtonElement>(`button[aria-label$="${title}"]`) ?? []);

    it('shows a Type column with the translated kind, and a dash when the row does not carry it', async () => {
      await open('REPORTS_TEMPLATE', Object.values(P), TEMPLATES);
      const column = c.columns.find((col) => col.key === 'templateKind')!;
      expect(column.label).toBe('reports.common.columns.templateKind');
      expect(column.render!(TEMPLATES[0])).toBe('reports.templates.kind.shortHtml');
      expect(column.render!(TEMPLATES[1])).toBe('reports.templates.kind.shortStyle');
      expect(column.render!(TEMPLATES[2])).toBe('-');
      expect(root().textContent).toContain('reports.templates.kind.shortHtml');
    });

    it('edit and delete follow the row kind: HTML rows need the HTML privileges, style rows the style ones', async () => {
      await open('REPORTS_TEMPLATE', [P.templateQuery, P.htmlTemplateSave, P.htmlTemplateRemove], TEMPLATES);
      expect(rowButtons(0, 'edit').length).toBe(1);
      expect(rowButtons(0, 'delete').length).toBe(1);
      expect(rowButtons(1, 'edit').length).toBe(0);
      expect(rowButtons(1, 'delete').length).toBe(0);
      expect(rowButtons(2, 'edit').length).toBe(1);
      expect(rowButtons(2, 'delete').length).toBe(1);
      fixture.destroy();
      TestBed.resetTestingModule();
      await open('REPORTS_TEMPLATE', [P.templateQuery, P.templateSave, P.templateRemove], TEMPLATES);
      expect(rowButtons(0, 'edit').length).toBe(0);
      expect(rowButtons(0, 'delete').length).toBe(0);
      expect(rowButtons(1, 'edit').length).toBe(1);
      expect(rowButtons(1, 'delete').length).toBe(1);
      expect(c.rowPrivilege('edit', TEMPLATES[2], P.templateSave)).toEqual([P.templateSave, P.htmlTemplateSave]);
    });

    it('other lists keep their own privilege code for every row', async () => {
      await open('SYSTEM_CONFIGURATION');
      expect(c.rowPrivilege('delete', { templateKind: 'HTML' }, P.systemConfigRemove)).toBe(P.systemConfigRemove);
    });

    it('deleting an HTML row calls /html/delete; a style row the style delete', async () => {
      await open('REPORTS_TEMPLATE', Object.values(P), TEMPLATES);
      rowButtons(0, 'delete')[0].click();
      expect(post.htmlTemplateDelete).toHaveBeenCalledWith('h1');
      expect(post.doPostInq).not.toHaveBeenCalled();
      expect(toaster.success).toHaveBeenLastCalledWith(expect.any(String), 'html deleted');
      expect(c.rows.map((r: { id: string }) => r.id)).toEqual(['s1', 'u1']);
      c.deleteRecord(TEMPLATES[1], 0);
      expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_TEMPLATE_CONFIGURATION_DELETE, 's1');
      expect(post.htmlTemplateDelete).toHaveBeenCalledTimes(1);
    });

    it('a row without its kind asks /inq first, then deletes through the matching endpoint', async () => {
      await open('REPORTS_TEMPLATE', Object.values(P), TEMPLATES);
      post.doPostInq.mockReturnValueOnce(of({ success: true, responseObject: { id: 'u1', templateKind: 'HTML' } }));
      c.deleteRecord(TEMPLATES[2], 2);
      expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, 'u1');
      expect(post.htmlTemplateDelete).toHaveBeenCalledWith('u1');

      post.doPostInq.mockClear();
      post.doPostInq.mockReturnValueOnce(of({ success: true, responseObject: {} })).mockReturnValueOnce(of({ message: 'style deleted' }));
      c.deleteRecord({ id: 'u2' }, 0);
      expect(post.doPostInq.mock.calls).toEqual([[APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, 'u2'], [APIPath.REPORTS_TEMPLATE_CONFIGURATION_DELETE, 'u2']]);
      expect(post.htmlTemplateDelete).toHaveBeenCalledTimes(1);
    });

    it('does not delete when the user cancels, and reports a failed HTML delete', async () => {
      await open('REPORTS_TEMPLATE', Object.values(P), TEMPLATES);
      confirm.mockReturnValueOnce(of(false));
      c.deleteRecord(TEMPLATES[0], 0);
      expect(post.htmlTemplateDelete).not.toHaveBeenCalled();
      post.htmlTemplateDelete.mockReturnValueOnce(throwError(() => ({ errorMessage: 'refused' })));
      c.deleteRecord(TEMPLATES[0], 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
      expect(c.rows).toHaveLength(3);
    });
  });
});
