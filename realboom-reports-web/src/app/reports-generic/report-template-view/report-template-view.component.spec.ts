import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { ActivatedRoute, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { ReportTemplateViewComponent } from './report-template-view.component';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { HtmlTemplatePreviewService } from '../report-template/html-template/html-template-preview.service';

describe('ReportTemplateViewComponent', () => {
  let post: { doPostInq: ReturnType<typeof vi.fn>; htmlTemplatePreview: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };

  function create(): ReportTemplateViewComponent {
    return TestBed.runInInjectionContext(
      () =>
        new ReportTemplateViewComponent(
          {} as ActivatedRoute,
          {} as ChangeDetectorRef,
          post as unknown as PostService,
          toaster as unknown as ToastService,
          dialogRef as unknown as RptDialogRef<ReportTemplateViewComponent>,
          router as unknown as Router,
          { element: { id: 'T9' } },
        ),
    );
  }

  beforeEach(() => {
    post = { doPostInq: vi.fn(), htmlTemplatePreview: vi.fn(() => of({ success: true, responseObject: { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 4, pageCount: 1, saveable: true, warnings: [] } })) };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    toaster = { success: vi.fn(), error: vi.fn() };
    dialogRef = { close: vi.fn() };
    router = { navigate: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [HtmlTemplatePreviewService, { provide: PostService, useValue: post }],
    });
  });

  it('opens on the PDF tab for a PDF template', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'T9', reportFormat: 'PDF' } }));
    const c = create();
    c.ngOnInit();
    expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, 'T9');
    expect(c.activeTab()).toBe('pdf');
  });

  it('opens on the Excel tab for an XLSX template', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'T9', reportFormat: 'XLSX' } }));
    const c = create();
    c.ngOnInit();
    expect(c.activeTab()).toBe('excel');
  });

  it('shows an error toast when the call fails', () => {
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'bad' })));
    const c = create();
    c.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.templates.toasts.apiFailed', 'bad');
  });

  it('edit closes the dialog and opens the form of the template inside the mount prefix', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'T9', reportFormat: 'PDF' } }));
    const c = create();
    c.ngOnInit();
    c.edit();
    expect(dialogRef.close).toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['reports/report-template/T9']);
  });

  it('describes an HTML template: kind, size, short hash and the HTML update privilege for Edit', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: {
      id: 'T9', reportFormat: 'PDF', templateKind: 'HTML', htmlBody: '<p>x</p>', htmlBodyBytes: 2048, htmlBodySha256: 'abcdef0123456789abcdef', paperSize: 'A5', orientation: 'LANDSCAPE',
    } }));
    const c = create();
    c.ngOnInit();
    expect(c.isHtml).toBe(true);
    expect(c.editPrivilege).toBe(REPORTS_PRIVILEGES.htmlTemplateSave);
    expect(c.sizeText).toBe('2.0 KB');
    expect(c.hashText).toBe('abcdef012345');
    expect(c.bytesText(10)).toBe('10 B');
  });

  it('a style template keeps the style update privilege for Edit', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'T9', reportFormat: 'PDF', templateKind: 'STYLE' } }));
    const c = create();
    c.ngOnInit();
    expect(c.isHtml).toBe(false);
    expect(c.editPrivilege).toBe(REPORTS_PRIVILEGES.templateSave);
  });

  it('previews the stored body with its page settings, zone and names', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: {
      id: 'T9', templateKind: 'HTML', productName: 'PAY', templateName: 'Daily', htmlBody: '<p>x</p>', paperSize: 'A5', orientation: 'LANDSCAPE', renderTimeZone: 'Asia/Kolkata',
    } }));
    const c = create();
    c.ngOnInit();
    c.previewHtml();
    expect(post.htmlTemplatePreview).toHaveBeenCalledWith({ htmlBody: '<p>x</p>', paperSize: 'A5', orientation: 'LANDSCAPE', productName: 'PAY', templateName: 'Daily', timeZone: 'Asia/Kolkata' });
    expect(c.preview.result()?.pageCount).toBe(1);
  });

  it('a template without names or body previews nothing', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { id: 'T9', templateKind: 'HTML' } }));
    const c = create();
    c.ngOnInit();
    c.templateConfig = { ...c.templateConfig, productName: undefined, templateName: undefined } as never;
    c.previewHtml();
    expect(post.htmlTemplatePreview).not.toHaveBeenCalled();
  });
});
