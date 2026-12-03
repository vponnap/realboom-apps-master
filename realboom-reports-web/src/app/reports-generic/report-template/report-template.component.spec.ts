import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, Router } from '@angular/router';
import { DomSanitizer } from '@angular/platform-browser';
import { NgForm } from '@angular/forms';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouAppDialogService } from 'rou-shared-lib';
import { HttpErrorResponse } from '@angular/common/http';
import { HtmlTemplatePreviewService } from './html-template/html-template-preview.service';
import { ReportTemplateComponent } from './report-template.component';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { LoaderService } from '../../shared/service/loader.service';
import { APIPath } from '../../shared/api-enum';
import { TEMPLATE_LIST_ROUTE } from './report-template.constants';

function grant(...codes: string[]): void {
  localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: codes }));
}

describe('ReportTemplateComponent', () => {
  let router: { navigate: ReturnType<typeof vi.fn> };
  let post: Record<'doPost' | 'getBaseUrl' | 'getAllData' | 'doPostInq' | 'htmlTemplateCreate' | 'htmlTemplateUpdate' | 'htmlTemplatePreview', ReturnType<typeof vi.fn>>;
  let confirm: ReturnType<typeof vi.fn>;
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let http: { post: ReturnType<typeof vi.fn> };
  let loader: { hide: ReturnType<typeof vi.fn> };

  function create(id: string | null = null): ReportTemplateComponent {
    return TestBed.runInInjectionContext(
      () =>
        new ReportTemplateComponent(
          { snapshot: { paramMap: { get: () => id } } } as unknown as ActivatedRoute,
          { detectChanges: vi.fn() } as unknown as ChangeDetectorRef,
          router as unknown as Router,
          post as unknown as PostService,
          toaster as unknown as ToastService,
          http as unknown as HttpClient,
          { bypassSecurityTrustResourceUrl: (u: string) => u } as unknown as DomSanitizer,
          loader as unknown as LoaderService,
        ),
    );
  }

  beforeEach(() => {
    localStorage.clear();
    router = { navigate: vi.fn() };
    post = {
      doPost: vi.fn(), getBaseUrl: vi.fn(() => 'http://api/'), getAllData: vi.fn(() => of({ success: true, responseObject: [] })), doPostInq: vi.fn(),
      htmlTemplateCreate: vi.fn(() => of({ success: true, message: 'created', responseObject: { id: 'H1' } })),
      htmlTemplateUpdate: vi.fn(() => of({ success: true, message: 'updated', responseObject: { id: 'H1' } })),
      htmlTemplatePreview: vi.fn(() => of({ success: true, responseObject: { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 4, pageCount: 1, saveable: true, warnings: [] } })),
    };
    confirm = vi.fn(() => of(true));
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    toaster = { success: vi.fn(), error: vi.fn() };
    http = { post: vi.fn(() => of({ body: new Blob(['x']) })) };
    loader = { hide: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        HtmlTemplatePreviewService,
        { provide: PostService, useValue: post },
        { provide: RouAppDialogService, useValue: { confirm } },
      ],
    });
  });

  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('exposes the option lists from the constants file', () => {
    const c = create();
    expect(c.pagesizes).toContain('A4');
    expect(c.pageOrientations).toEqual(['PORTRAIT', 'LANDSCAPE']);
    expect(c.borderStylesArray.map((o) => o.key)).toEqual(['NONE', 'SOLID']);
  });

  it('save needs the create privilege for a new template and the update privilege for an existing one', () => {
    const fresh = create();
    fresh.ngOnInit();
    expect(fresh.savePrivilege).toBe(REPORTS_PRIVILEGES.templateCreate);
    const existing = create('42');
    post.doPostInq.mockReturnValue(of({ success: false, message: 'm' }));
    existing.ngOnInit();
    expect(existing.savePrivilege).toBe(REPORTS_PRIVILEGES.templateSave);
  });

  it('does not call the preview endpoint without the preview privilege', () => {
    grant(REPORTS_PRIVILEGES.templateCreate);
    const c = create();
    c.loadPreview();
    expect(http.post).not.toHaveBeenCalled();
  });

  it('asks the preview endpoint with the current template when the privilege is held', () => {
    grant(REPORTS_PRIVILEGES.templatePreviewCreate);
    const c = create();
    c.templateConfig.productName = 'P1';
    c.activeTab = 'PDF';
    c.loadPreview();
    expect(http.post).toHaveBeenCalledTimes(1);
    const [url, body] = http.post.mock.calls[0];
    expect(url).toBe('http://api/' + APIPath.REPORTS_TEMPLATE_CONFIGURATION_PREVIEW);
    expect(body.productName).toBe('P1');
    expect(body.requestObject.reportFormat).toBe('PDF');
  });

  it('create goes to the create endpoint, then back to the list inside the mount prefix', () => {
    post.doPost.mockReturnValue(of({ responseObject: { id: 1 }, message: 'ok' }));
    const c = create();
    c.activeTab = 'XLSX';
    c.save();
    expect(post.doPost).toHaveBeenCalledWith(APIPath.REPORTS_TEMPLATE_CONFIGURATION_CRE, c.templateConfig);
    expect(c.templateConfig.reportFormat).toBe('XLSX');
    expect(router.navigate).toHaveBeenCalledWith([...TEMPLATE_LIST_ROUTE]);
    expect(toaster.success).toHaveBeenCalled();
  });

  it('update uses the update endpoint', () => {
    post.doPost.mockReturnValue(of({ responseObject: { id: 1 }, message: 'ok' }));
    const c = create('7');
    c.modelkey = '7';
    c.save();
    expect(post.doPost).toHaveBeenCalledWith(APIPath.REPORTS_TEMPLATE_CONFIGURATION_UPD, c.templateConfig);
  });

  it('shows the API message when the save returns no object, and the error when the call fails', () => {
    post.doPost.mockReturnValueOnce(of({ responseObject: null, message: 'nope' }));
    const c = create();
    c.save();
    expect(router.navigate).not.toHaveBeenCalled();
    expect(toaster.error).toHaveBeenCalledWith('reports.templates.toasts.apiFailed', 'nope');
    post.doPost.mockReturnValueOnce(throwError(() => ({ errorMessage: 'boom' })));
    c.save();
    expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.toasts.apiFailed', 'boom');
    expect(c.isLoading).toBe(false);
  });

  it('cancel returns to the list', () => {
    create().cancel();
    expect(router.navigate).toHaveBeenCalledWith([...TEMPLATE_LIST_ROUTE]);
  });

  it('keeps product, name and description when the format tab changes', () => {
    vi.useFakeTimers();
    try {
      const c = create();
      c.templateConfigForm = { resetForm: vi.fn() } as unknown as NgForm;
      c.templateConfig.productName = 'P';
      c.templateConfig.templateName = 'T';
      c.templateConfig.description = 'D';
      c.switchTab('XLSX');
      c.templateConfig.productName = '';
      vi.runAllTimers();
      expect(c.activeTab).toBe('XLSX');
      expect(c.templateConfig.productName).toBe('P');
      expect(c.templateConfig.templateName).toBe('T');
      expect(c.templateConfig.description).toBe('D');
    } finally {
      vi.useRealTimers();
    }
  });

  it('colour pickers write the colour and refresh the preview', () => {
    grant(REPORTS_PRIVILEGES.templatePreviewCreate);
    const c = create();
    c.onTableHeaderColorChange({ target: { value: '#112233' } });
    c.onTableBorderColorChange({ target: { value: '#445566' } });
    expect(c.templateConfig.headerBgColor).toBe('#112233');
    expect(c.templateConfig.borderColor).toBe('#445566');
    expect(http.post).toHaveBeenCalledTimes(2);
  });

  it('selectHEX adds exactly one leading #', () => {
    const c = create();
    c.selectHEX('abc123');
    expect(c.templateConfig.headerBgColor).toBe('#abc123');
    c.selectHEX('#def456');
    expect(c.templateConfig.headerBgColor).toBe('#def456');
  });

  it('resetProduct clears the product', () => {
    const c = create();
    c.templateConfig.productName = 'X';
    c.resetProduct();
    expect(c.templateConfig.productName).toBe('');
  });

  describe('HTML templates', () => {
    it('offers the kind choice on create only with the HTML create privilege', () => {
      grant(REPORTS_PRIVILEGES.templateCreate);
      const plain = create();
      plain.ngOnInit();
      expect(plain.canChooseKind).toBe(false);
      expect(plain.showKindReadonly).toBe(false);
      grant(REPORTS_PRIVILEGES.htmlTemplateCreate);
      const html = create();
      html.ngOnInit();
      expect(html.canChooseKind).toBe(true);
    });

    it('on edit shows the kind read-only: always for HTML, for style only to HTML editors', () => {
      post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: '7', reportFormat: 'PDF', templateKind: 'STYLE' } }));
      grant(REPORTS_PRIVILEGES.templateSave);
      const style = create('7');
      style.ngOnInit();
      expect(style.isHtml).toBe(false);
      expect(style.canChooseKind).toBe(false);
      expect(style.showKindReadonly).toBe(false);
      grant(REPORTS_PRIVILEGES.htmlTemplateSave);
      expect(style.showKindReadonly).toBe(true);
      style.selectKind('HTML');
      expect(style.isHtml).toBe(false);
    });

    it('switching a new template to HTML forces PDF, keeps the details and changes the save privilege', () => {
      const c = create();
      c.ngOnInit();
      c.activeTab = 'XLSX';
      c.templateConfig.templateName = 'T';
      c.selectKind('HTML');
      expect(c.isHtml).toBe(true);
      expect(c.activeTab).toBe('PDF');
      expect(c.templateConfig.templateName).toBe('T');
      expect(c.savePrivilege).toBe(REPORTS_PRIVILEGES.htmlTemplateCreate);
      c.selectKind('HTML');
      c.selectKind('STYLE');
      expect(c.isHtml).toBe(false);
      expect(c.activeTab).toBe('PDF');
      expect(c.savePrivilege).toBe(REPORTS_PRIVILEGES.templateCreate);
    });

    it('opening an HTML template loads the editor state, skips the style preview and saves with the HTML update privilege', () => {
      grant(REPORTS_PRIVILEGES.templatePreviewCreate);
      post.doPostInq.mockReturnValue(of({
        success: true, message: 'ok',
        responseObject: { id: 'H1', templateKind: 'HTML', productName: 'PAY', templateName: 'Daily', description: 'D', htmlBody: '<p>x</p>', paperSize: 'A5', orientation: 'LANDSCAPE', renderTimeZone: 'Asia/Kolkata' },
      }));
      const c = create('H1');
      c.ngOnInit();
      expect(c.isHtml).toBe(true);
      expect([c.htmlBody(), c.htmlPaperSize(), c.htmlOrientation(), c.htmlTimeZone()]).toEqual(['<p>x</p>', 'A5', 'LANDSCAPE', 'Asia/Kolkata']);
      expect(http.post).not.toHaveBeenCalled();
      expect(c.savePrivilege).toBe(REPORTS_PRIVILEGES.htmlTemplateSave);
      expect(c.hasPendingChanges()).toBe(false);
    });

    it('fills defaults for an HTML template stored without page settings', () => {
      post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'H1', templateKind: 'HTML' } }));
      const c = create('H1');
      c.ngOnInit();
      expect([c.htmlBody(), c.htmlPaperSize(), c.htmlOrientation(), c.htmlTimeZone()]).toEqual(['', 'A4', 'PORTRAIT', '']);
    });

    it('blocks Save with a reason: empty body, too large, then problems from a preview that is not saveable', () => {
      const c = create();
      c.ngOnInit();
      expect(c.htmlBlocker).toBeNull();
      c.selectKind('HTML');
      expect(c.htmlBlocker?.key).toBe('reports.templates.html.save.emptyBody');
      c.htmlBody.set('<p>xx</p>');
      c.htmlMaxBytes.set(3);
      expect(c.htmlBlocker?.key).toBe('reports.templates.html.editor.tooLarge');
      c.htmlMaxBytes.set(null);
      expect(c.htmlBlocker).toBeNull();
      post.htmlTemplatePreview.mockReturnValue(of({ success: true, responseObject: {
        contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 4, pageCount: 1, saveable: false,
        warnings: [{ code: 'REMOVED_ELEMENT', removal: true, message: 'm', detail: 'script' }, { code: 'REMOVED_URL', removal: true, message: 'm', detail: 'x' }],
      } }));
      c.htmlPreview.run({ htmlBody: '<p>xx</p>' });
      expect(c.htmlBlocker).toEqual({ key: 'reports.templates.html.save.fixMany', params: { count: 2 } });
    });

    it('create sends POST /html/create with the details and the editor state, then returns to the list', () => {
      const c = create();
      c.ngOnInit();
      c.selectKind('HTML');
      Object.assign(c.templateConfig, { productName: 'PAY', templateName: 'Daily', description: 'Daily html' });
      c.htmlBody.set('<p>{{reportName}}</p>');
      c.htmlOrientation.set('LANDSCAPE');
      c.htmlTimeZone.set('Asia/Kolkata');
      expect(c.hasPendingChanges()).toBe(true);
      c.save();
      expect(post.htmlTemplateCreate).toHaveBeenCalledWith({
        productName: 'PAY', templateName: 'Daily', description: 'Daily html', htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'LANDSCAPE', renderTimeZone: 'Asia/Kolkata',
      });
      expect(post.doPost).not.toHaveBeenCalled();
      expect(router.navigate).toHaveBeenCalledWith([...TEMPLATE_LIST_ROUTE]);
      expect(toaster.success).toHaveBeenCalledWith('reports.templates.toasts.update', 'reports.templates.html.toasts.saved');
      expect(c.hasPendingChanges()).toBe(false);
    });

    it('update sends POST /html/update with the id and only the changeable fields', () => {
      post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'H1', templateKind: 'HTML', productName: 'PAY', templateName: 'Daily', description: 'D', htmlBody: '<p>x</p>', paperSize: 'A4', orientation: 'PORTRAIT' } }));
      const c = create('H1');
      c.ngOnInit();
      c.htmlBody.set('<p>y</p>');
      c.save();
      expect(post.htmlTemplateUpdate).toHaveBeenCalledWith({ id: 'H1', htmlBody: '<p>y</p>', paperSize: 'A4', orientation: 'PORTRAIT', description: 'D' });
      expect(post.htmlTemplateCreate).not.toHaveBeenCalled();
    });

    it('a refused save shows its findings in the editor and a translated toast', () => {
      const c = create();
      c.ngOnInit();
      c.selectKind('HTML');
      c.htmlBody.set('<script>x</script>');
      post.htmlTemplateCreate.mockReturnValue(throwError(() => new HttpErrorResponse({
        status: 400,
        error: { success: false, responseObject: { code: 'HTML_TEMPLATE_INVALID', message: 'Template refused', details: { fieldErrors: [], removed: [{ code: 'REMOVED_ELEMENT', message: 'm', detail: 'script' }] } } },
      })));
      c.save();
      expect(c.isLoading).toBe(false);
      expect(router.navigate).not.toHaveBeenCalled();
      expect(toaster.error).toHaveBeenCalledWith('reports.templates.toasts.apiFailed', 'reports.templates.html.errors.invalid');
      expect(c.htmlPreview.issues().removals[0].detail).toBe('script');
      expect(c.htmlBlocker?.key).toBe('reports.templates.html.save.fixOne');
    });

    it('an unknown error adds the server message; an answer without success shows its message', () => {
      const c = create();
      c.ngOnInit();
      c.selectKind('HTML');
      c.htmlBody.set('<p>x</p>');
      post.htmlTemplateCreate.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500, error: { responseObject: { code: 'INTERNAL_ERROR', message: 'Boom' } } })));
      c.save();
      expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.toasts.apiFailed', 'reports.templates.html.errors.generic Boom');
      post.htmlTemplateCreate.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 409, error: { responseObject: { code: 'CONFLICT', message: 'dup' } } })));
      c.save();
      expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.toasts.apiFailed', 'reports.templates.html.errors.duplicate');
      post.htmlTemplateCreate.mockReturnValueOnce(of({ success: false, message: 'not saved', responseObject: null }));
      c.save();
      expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.toasts.apiFailed', 'not saved');
      post.htmlTemplateCreate.mockReturnValueOnce(of(null));
      c.save();
      expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.toasts.apiFailed', '');
    });

    it('asks before leaving with unsaved HTML changes; a style form never asks', () => {
      const c = create();
      c.ngOnInit();
      expect(c.hasPendingChanges()).toBe(false);
      c.selectKind('HTML');
      expect(c.hasPendingChanges()).toBe(false);
      c.htmlBody.set('<p>draft</p>');
      expect(c.hasPendingChanges()).toBe(true);
      let answer: boolean | undefined;
      c.confirmDiscardChanges().subscribe((v) => (answer = v));
      expect(answer).toBe(true);
      expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ title: 'reports.templates.html.unsaved.title', confirmText: 'reports.templates.html.unsaved.leave', variant: 'warning' }));
      c.selectKind('STYLE');
      expect(c.hasPendingChanges()).toBe(false);
    });
  });
});
