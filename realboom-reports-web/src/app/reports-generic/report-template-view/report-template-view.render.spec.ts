import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportTemplateViewComponent } from './report-template-view.component';

const PDF = {
  id: 'T1', reportFormat: 'PDF', productName: 'Switch', templateName: 'Daily', description: 'Daily PDF', active: true, version: 3,
  paperSize: 'A4', orientation: 'PORTRAIT', fontFamily: 'Arial', headerText: 'HEAD', watermarkText: 'WM', bodyFontSize: 10,
};
const XLSX = { ...PDF, reportFormat: 'XLSX', sheetName: 'Sheet1', borderStyle: 'SOLID', xlsBodyFontFamily: 'Calibri', xlsBodyFontSize: 11, active: false };

describe('ReportTemplateViewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportTemplateViewComponent>;
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  let post: { doPostInq: ReturnType<typeof vi.fn>; htmlTemplatePreview: ReturnType<typeof vi.fn> };
  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function open(template: object, privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    dialogRef = { close: vi.fn() };
    post = {
      doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: template })),
      htmlTemplatePreview: vi.fn(() => of({ success: true, responseObject: { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 2048, pageCount: 2, saveable: true, warnings: [] } })),
    };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('about:blank');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'T1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    fixture = TestBed.createComponent(ReportTemplateViewComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    vi.restoreAllMocks();
    fixture?.destroy();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the PDF specification of a PDF template', async () => {
    await open(PDF);
    expect(fixture.componentInstance.activeTab()).toBe('pdf');
    expect(text()).toContain('Switch');
    expect(text()).toContain('Daily');
    expect(text()).toContain('HEAD');
    expect(text()).toContain('A4');
    expect(text()).toContain('WM');
  });

  it('shows the sheet specification of an XLSX template and only enables its own tab', async () => {
    await open(XLSX);
    expect(fixture.componentInstance.activeTab()).toBe('excel');
    expect(text()).toContain('Sheet1');
    expect(text()).toContain('Calibri');
    const [pdfTab, excelTab] = Array.from(root().querySelectorAll<HTMLButtonElement>('button.tab-item'));
    expect(pdfTab.disabled).toBe(true);
    expect(excelTab.disabled).toBe(false);
  });

  it('switching tabs changes the visible specification', async () => {
    await open(PDF);
    const [pdfTab, excelTab] = Array.from(root().querySelectorAll<HTMLButtonElement>('button.tab-item'));
    expect(pdfTab.disabled).toBe(false);
    expect(excelTab.disabled).toBe(true);
    excelTab.disabled = false;
    excelTab.click();
    await refresh(fixture);
    expect(fixture.componentInstance.activeTab()).toBe('excel');
    expect(text()).not.toContain('HEAD');
    pdfTab.click();
    await refresh(fixture);
    expect(fixture.componentInstance.activeTab()).toBe('pdf');
    expect(text()).toContain('HEAD');
  });

  it('close buttons dismiss the dialog and the edit button opens the form when allowed', async () => {
    await open(PDF);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    root().querySelectorAll<HTMLElement>('.close-icon').forEach((i) => i.click());
    expect(dialogRef.close).toHaveBeenCalled();
    const edit = root().querySelector<HTMLButtonElement>('button.edit-btn')!;
    edit.click();
    expect(navigate).toHaveBeenCalledWith(['reports/report-template/T1']);
  });

  it('hides the edit button without the update privilege', async () => {
    await open(PDF, [REPORTS_PRIVILEGES.templateQuery]);
    expect(root().querySelector('button.edit-btn')).toBeNull();
    Array.from(root().querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.includes('buttons.cancel'))!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });

  describe('HTML template', () => {
    const HTML = {
      id: 'H1', reportFormat: 'PDF', templateKind: 'HTML', productName: 'Switch', templateName: 'Daily', description: 'Daily html', active: true, version: 1,
      paperSize: 'A4', orientation: 'LANDSCAPE', htmlBody: '<h1>{{reportName}}</h1>', htmlBodyBytes: 2048, htmlBodySha256: '0123456789abcdef0123456789abcdef',
    };

    it('shows type, paper settings, size, hash and the code instead of the PDF/Excel tabs', async () => {
      await open(HTML);
      expect(root().querySelector('button.tab-item')).toBeNull();
      expect(root().querySelector('.rtv-kind-chip')?.textContent).toContain('reports.templates.kind.shortHtml');
      expect(root().querySelector('.rtv-html__code')?.textContent).toBe(HTML.htmlBody);
      expect(text()).toContain('reports.templates.html.orientations.landscape');
      expect(text()).toContain('2.0 KB');
      expect(root().querySelector('.rtv-html__hash')?.textContent).toBe('0123456789ab');
      expect(root().querySelector('.rtv-html__hash')?.getAttribute('title')).toBe(HTML.htmlBodySha256);
    });

    it('Preview renders the stored body in the dialog and Open in new tab follows', async () => {
      await open(HTML);
      const open$ = vi.spyOn(window, 'open').mockReturnValue(null);
      expect(root().querySelector<HTMLButtonElement>('.rtv-html__open-btn')!.disabled).toBe(true);
      root().querySelector<HTMLButtonElement>('.rtv-html__preview-btn')!.click();
      await refresh(fixture);
      expect(post.htmlTemplatePreview).toHaveBeenCalledWith(expect.objectContaining({ htmlBody: HTML.htmlBody, paperSize: 'A4', orientation: 'LANDSCAPE' }));
      expect(root().querySelector('iframe.rtv-html__frame')).toBeTruthy();
      expect(text()).toContain('reports.templates.html.preview.meta');
      root().querySelector<HTMLButtonElement>('.rtv-html__open-btn')!.click();
      expect(open$).toHaveBeenCalledWith('about:blank', '_blank');
    });

    it('shows a translated preview error', async () => {
      await open(HTML);
      post.htmlTemplatePreview.mockReturnValue(throwError(() => ({ status: 503, error: { responseObject: { code: 'HTML_TEMPLATE_RENDER_BUSY' } } })));
      fixture.componentInstance.previewHtml();
      await refresh(fixture);
      expect(root().querySelector('.rtv-html__error')?.textContent).toContain('reports.templates.html.errors.busy');
    });

    it('preview and edit follow the HTML privileges', async () => {
      await open(HTML, [REPORTS_PRIVILEGES.templateQuery, REPORTS_PRIVILEGES.templateSave]);
      expect(root().querySelector('.rtv-html__preview-btn')).toBeNull();
      expect(root().querySelector('button.edit-btn')).toBeNull();
      fixture.destroy();
      TestBed.resetTestingModule();
      await open(HTML, [REPORTS_PRIVILEGES.templateQuery, REPORTS_PRIVILEGES.htmlTemplateSave, REPORTS_PRIVILEGES.htmlTemplatePreviewCreate]);
      expect(root().querySelector('.rtv-html__preview-btn')).toBeTruthy();
      expect(root().querySelector('button.edit-btn')).toBeTruthy();
    });
  });
});
