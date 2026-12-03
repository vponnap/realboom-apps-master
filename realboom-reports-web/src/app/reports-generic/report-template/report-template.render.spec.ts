import { chooseByLabel, offeredValues } from '../../shared/testing/searchable-select.testing';
import { HttpClient } from '@angular/common/http';
import { ErrorHandler } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouAppDialogService, RouTimezoneService } from 'rou-shared-lib';
import LuckyExcel from 'luckyexcel';
import { of, throwError } from 'rxjs';
import { fireAll, refresh, touchAll } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { LoaderService } from '../../shared/service/loader.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { LuckysheetLoaderService } from '../report-preview/luckysheet-loader.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportTemplateComponent } from './report-template.component';
import { TEMPLATE_LIST_ROUTE } from './report-template.constants';

const INQ_XLSX = { productName: 'P1', templateName: 'T', reportFormat: 'XLSX', rowStriping: true };
const INQ_HTML = {
  id: 'H1', templateKind: 'HTML', reportFormat: 'PDF', productName: 'P1', templateName: 'Daily', description: 'Daily html',
  htmlBody: '<h1>{{reportName}}</h1>', paperSize: 'A4', orientation: 'PORTRAIT',
};
const GUIDE = {
  starterHtml: '<h1>{{reportName}}</h1>', variables: [{ name: 'reportName', availableIn: 'report', type: 'text', description: 'Report name.' }],
  fontFamilies: ['Noto Sans'], paperSizes: ['A3', 'A4', 'A5', 'LETTER', 'LEGAL'], orientations: ['PORTRAIT', 'LANDSCAPE'],
  maxBodyBytes: 262144, maxRows: 5000, maxPreviewRows: 50, maxPages: 200, maxDataUriBytes: 524288,
};
const PREVIEW = { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 4, pageCount: 1, saveable: true, warnings: [] };

describe('ReportTemplateComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportTemplateComponent>;
  let c: ReportTemplateComponent;
  let errors: unknown[] = [];
  let post: Record<'getAllData' | 'doPostInq' | 'doPost' | 'getBaseUrl' | 'htmlTemplateStarter' | 'htmlTemplatePreview' | 'htmlTemplateCreate' | 'htmlTemplateUpdate', ReturnType<typeof vi.fn>>;
  let confirm: ReturnType<typeof vi.fn>;
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let http: { post: ReturnType<typeof vi.fn> };

  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';

  async function fill(value: string): Promise<void> {
    root().querySelectorAll<HTMLInputElement>('input').forEach((input) => {
      if (input.readOnly || ['checkbox', 'file', 'color', 'radio'].includes(input.type)) return;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
    });
    await refresh(fixture);
  }
  async function exercise(): Promise<number> {
    await fill('');
    await touchAll(fixture);
    await fill('@@ bad @@');
    await touchAll(fixture);
    const skip = (el: { nativeElement: unknown }): boolean => {
      const node = el.nativeElement as HTMLElement;
      return node instanceof HTMLElement && (node.tagName === 'ROU-PAGE-HEADER' || node.classList.contains('tab-item') || node.classList.contains('cancel-btn') || node.classList.contains('reset-btn'));
    };
    const { fired, own } = await fireAll(fixture, errors, 'report-template.component', skip);
    expect(own).toEqual([]);
    return fired;
  }

  async function setup(id: string | null = null, privileges: string[] = Object.values(REPORTS_PRIVILEGES), inq: object = INQ_XLSX): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    errors = [];
    post = {
      getAllData: vi.fn(() => of({ success: true, responseObject: ['P1', 'P2'], message: 'ok' })),
      doPostInq: vi.fn(() => of({ success: true, responseObject: inq, message: 'ok' })),
      doPost: vi.fn(() => of({ responseObject: { id: 1 }, message: 'ok' })),
      getBaseUrl: vi.fn(() => 'http://api/'),
      htmlTemplateStarter: vi.fn(() => of({ success: true, responseObject: GUIDE })),
      htmlTemplatePreview: vi.fn(() => of({ success: true, responseObject: PREVIEW })),
      htmlTemplateCreate: vi.fn(() => of({ success: true, message: 'ok', responseObject: { id: 'H1' } })),
      htmlTemplateUpdate: vi.fn(() => of({ success: true, message: 'ok', responseObject: { id: 'H1' } })),
    };
    confirm = vi.fn(() => of(true));
    toaster = { success: vi.fn(), error: vi.fn() };
    http = { post: vi.fn(() => of({ body: new Blob(['x']) })) };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('about:blank');
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: HttpClient, useValue: http },
        { provide: LoaderService, useValue: { show: vi.fn(), hide: vi.fn() } },
        { provide: LuckysheetLoaderService, useValue: { load: vi.fn(() => new Promise(() => undefined)), release: vi.fn() } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
        { provide: RouAppDialogService, useValue: { confirm } },
        { provide: RouTimezoneService, useValue: { supportedTimezones: () => ['Asia/Kolkata', 'UTC'] } },
      ],
    });
    fixture = TestBed.createComponent(ReportTemplateComponent);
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

  it('shows the product picker for a new template and the PDF tab', async () => {
    await setup();
    expect(post.getAllData).toHaveBeenCalled();
    expect(text()).toContain('reports.templates');
    expect(root().querySelectorAll('.tab-item').length).toBe(2);
    expect(root().querySelector('.tab-pane')).toBeTruthy();
    c.templateConfig.productName = 'P1';
    await refresh(fixture);
    expect(root().querySelector('.selected-product-wrapper')).toBeTruthy();
    root().querySelector<HTMLElement>('.reset-btn')?.click();
    expect(c.templateConfig.productName).toBe('');
  });

  it('uses the page header and Bootstrap controls: selects, switches and validation messages', async () => {
    await setup();
    expect(root().querySelector('rou-page-header h2')?.textContent).toContain('reports.templates.page.createTitle');
    const materialNodes = Array.from(root().querySelectorAll('*'))
      .filter((el) => el.tagName.startsWith('MAT') || /(^|\s)(mat|mdc)-/.test(el.getAttribute('class') ?? ''));
    expect(materialNodes).toEqual([]);

    expect(offeredValues(fixture, 'rou-searchable-select[inputId="rt-prsz"]')).toContain('A4');
    chooseByLabel(fixture, 'rou-searchable-select[inputId="rt-prsz"]', 'A4');
    expect(c.templateConfig.paperSize).toBe('A4');
    expect(http.post).toHaveBeenCalled();

    const titleSizeSelector = 'rou-searchable-select[inputId="rt-tntfnsz"]';
    const titleSizeChoice = offeredValues(fixture, titleSizeSelector)[2];
    chooseByLabel(fixture, titleSizeSelector, String(titleSizeChoice));
    expect(c.templateConfig.titleFontSize).toBe(8);

    const generatedDate = root().querySelector<HTMLInputElement>('input#rt-genDt')!;
    expect(generatedDate.type).toBe('checkbox');
    generatedDate.click();
    expect(c.templateConfig.showGeneratedDate).toBe(true);

    await touchAll(fixture);
    expect(root().querySelector('#rt-templName')?.classList.contains('is-invalid')).toBe(true);
    expect(text()).toContain('reports.templates.errors.templateNameRequired');
    expect(text()).toContain('reports.templates.errors.productRequired');

    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    root().querySelector<HTMLButtonElement>('rou-page-header button')!.click();
    expect(navigate).toHaveBeenCalledWith([...TEMPLATE_LIST_ROUTE]);
  });

  it('titles the page for editing when a template id is in the route', async () => {
    await setup('7');
    expect(root().querySelector('rou-page-header h2')?.textContent).toContain('reports.templates.page.editTitle');
    expect(root().querySelector<HTMLInputElement>('input#rt-modName')?.readOnly).toBe(true);
    expect(root().querySelector('select#rt-prodName')).toBeNull();
  });

  it('exercises every field of the PDF tab with empty, invalid and filled values', async () => {
    await setup();
    c.templateConfig.rowStriping = true;
    await refresh(fixture);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('switches to the XLSX tab and exercises its fields', async () => {
    await setup();
    vi.useFakeTimers();
    try {
      root().querySelectorAll<HTMLElement>('.tab-item')[1].click();
      await vi.runAllTimersAsync();
    } finally {
      vi.useRealTimers();
    }
    expect(c.activeTab).toBe('XLSX');
    await refresh(fixture);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('opens an existing template in edit mode without the product picker', async () => {
    await setup('7');
    expect(c.isEditMode).toBe(true);
    expect(c.activeTab).toBe('XLSX');
    expect(root().querySelector('.reset-btn')?.textContent).toBeDefined();
    expect(post.doPostInq).toHaveBeenCalled();
    expect(http.post).toHaveBeenCalled();
  });

  it('shows the preview card only with the preview privilege', async () => {
    await setup(null, [REPORTS_PRIVILEGES.templateCreate]);
    expect(root().querySelector('.live-preview-card')).toBeNull();
    expect(root().querySelector('.save-btn')).toBeTruthy();
    fixture.destroy();
    TestBed.resetTestingModule();
    await setup(null, []);
    expect(root().querySelector('.save-btn')).toBeNull();
    fixture.destroy();
    TestBed.resetTestingModule();
    await setup(null, [REPORTS_PRIVILEGES.templatePreviewCreate]);
    expect(root().querySelector('.live-preview-card')).toBeTruthy();
    expect(root().querySelector('.empty-state')).toBeTruthy();
  });

  it('renders the PDF preview frame once a preview exists', async () => {
    await setup();
    c.displayPdfBlob(new Blob(['x']));
    await refresh(fixture);
    expect(root().querySelector('iframe.pdf-frame')).toBeTruthy();
  });

  it('save and cancel buttons call the component', async () => {
    await setup();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    root().querySelector<HTMLElement>('.cancel-btn')!.click();
    expect(navigate).toHaveBeenCalledWith([...TEMPLATE_LIST_ROUTE]);
    const save = vi.spyOn(c, 'save');
    c.templateConfigForm.form.setErrors(null);
    c.save();
    expect(save).toHaveBeenCalled();
    expect(post.doPost).toHaveBeenCalled();
    root().querySelector<HTMLElement>('.reset-btn')!.click();
  });
  it('reports failed product, inquiry and preview calls', async () => {
    await setup('7');
    post.getAllData.mockReturnValue(of({ success: false, message: 'no products' }));
    c.getProductNames();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no products');
    post.getAllData.mockReturnValue(throwError(() => ({ errorMessage: 'products down' })));
    c.getProductNames();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'products down');
    post.doPostInq.mockReturnValue(of({ success: false, message: 'gone' }));
    c.templateConfigInq('7');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
    c.templateConfigInq('7');
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
    http.post.mockReturnValue(throwError(() => ({ errorMessage: 'preview down' })));
    c.loadPreview();
    expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'preview down');
    expect(c.isLoading).toBe(false);
  });

  it('logo and colour callbacks update the template', async () => {
    await setup();
    c.onUploadTemplateLogo({ filePath: 'logo.pdf' });
    expect(c.templateConfig.logoAsset).toEqual({ filePath: 'logo.pdf' });
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
    c.onRejectedTemplateLogo('too big');
    c.onRemovedTemplateLogo();
    expect(warn).toHaveBeenCalledWith('Rejected:', 'too big');
    expect(log).toHaveBeenCalled();
    c.onTableXLSXHeaderColorChange({ target: { value: '#010203' } });
    c.onTableRowStriprColorChange({ target: { value: '#040506' } });
    expect(c.templateConfig.xlsheaderBgColor).toBe('#010203');
    expect(c.templateConfig.rowStripColor).toBe('#040506');
    c.selectHeaderColor('#ffffff');
    expect(c.templateConfig.headerBgColor).toBe('#ffffff');
    expect(c.savePrivilege).toBe(REPORTS_PRIVILEGES.templateCreate);
  });

  it('draws the xlsx preview with luckysheet once the container exists', async () => {
    await setup();
    c.pdfPreviewUrl = [] as never;
    fixture.destroy();
    vi.useFakeTimers();
    try {
      const create = vi.fn();
      (window as unknown as { luckysheet: unknown }).luckysheet = { create };
      const container = document.createElement('div');
      container.id = 'excel-preview-0';
      document.body.appendChild(container);
      const loader = TestBed.inject(LuckysheetLoaderService);
      vi.mocked(loader.load).mockResolvedValue({} as never);
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [{ name: 's' }], info: { name: 'Book' } })) as never);
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(500);
      expect(create).toHaveBeenCalledWith({ container: 'excel-preview-0', data: [{ name: 's' }], title: 'Book' });
      container.remove();
      delete (window as unknown as { luckysheet?: unknown }).luckysheet;
      const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => undefined);
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({})) as never);
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(10);
      expect(alertSpy).toHaveBeenCalled();
      vi.mocked(loader.load).mockRejectedValue(new Error('no lib'));
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(10);
      expect(toaster.error).toHaveBeenCalled();
      c.ngOnDestroy();
    } finally {
      vi.useRealTimers();
    }
  });

  describe('HTML templates', () => {
    const radio = (id: string) => root().querySelector<HTMLInputElement>('#' + id)!;
    const saveBtn = () => root().querySelector<HTMLButtonElement>('.save-btn');

    it('shows the template type choice only to users who may create HTML templates', async () => {
      await setup(null, [REPORTS_PRIVILEGES.templateCreate, REPORTS_PRIVILEGES.templatePreviewCreate]);
      expect(root().querySelector('.rt-kind')).toBeNull();
      expect(root().querySelectorAll('.tab-item').length).toBe(2);
      fixture.destroy();
      TestBed.resetTestingModule();
      await setup();
      const options = root().querySelectorAll('.rt-kind-option');
      expect(options.length).toBe(2);
      expect(root().querySelector('.rt-kind-options')?.getAttribute('role')).toBe('radiogroup');
      expect(radio('rt-kind-style').checked).toBe(true);
      expect(radio('rt-kind-html').checked).toBe(false);
      expect(options[1].textContent).toContain('reports.templates.kind.htmlHint');
    });

    it('switching to HTML hides the PDF/Excel tabs, shows the editor and blocks Save until there is a body', async () => {
      await setup();
      radio('rt-kind-html').dispatchEvent(new Event('change'));
      await refresh(fixture);
      expect(c.isHtml).toBe(true);
      expect(root().querySelector('.rt-tabs')).toBeNull();
      expect(root().querySelector('.tab-pane')).toBeNull();
      expect(root().querySelector('app-html-template-editor textarea')).toBeTruthy();
      expect(root().querySelector('.reset-btn')).toBeNull();
      expect(root().querySelector('.rt-save-reason')?.textContent).toContain('reports.templates.html.save.emptyBody');
      expect(saveBtn()?.disabled).toBe(true);
      expect(post.htmlTemplateStarter).toHaveBeenCalled();

      radio('rt-kind-style').dispatchEvent(new Event('change'));
      await refresh(fixture);
      expect(root().querySelectorAll('.tab-item').length).toBe(2);
      expect(root().querySelector('app-html-template-editor')).toBeNull();
      expect(root().querySelector('.rt-save-reason')).toBeNull();
    });

    it('opens an HTML template with the type read-only and the stored code, and updates it through /html/update', async () => {
      await setup('H1', Object.values(REPORTS_PRIVILEGES), INQ_HTML);
      expect(root().querySelector('.rt-kind-options')).toBeNull();
      expect(root().querySelector('.rt-kind-readonly')?.textContent).toContain('reports.templates.kind.html');
      expect(root().querySelector('.rt-section__hint')?.textContent).toBeDefined();
      expect(root().querySelector('.rt-tabs')).toBeNull();
      expect(root().querySelector<HTMLTextAreaElement>('app-html-template-editor textarea')?.value).toBe(INQ_HTML.htmlBody);
      expect(http.post).not.toHaveBeenCalled();
      c.templateConfigForm.form.setErrors(null);
      c.save();
      expect(post.htmlTemplateUpdate).toHaveBeenCalledWith({ id: 'H1', htmlBody: INQ_HTML.htmlBody, paperSize: 'A4', orientation: 'PORTRAIT', description: 'Daily html' });
    });

    it('disables Save with "fix N problems" when the preview says the template cannot be saved', async () => {
      await setup('H1', Object.values(REPORTS_PRIVILEGES), INQ_HTML);
      post.htmlTemplatePreview.mockReturnValue(of({ success: true, responseObject: { ...PREVIEW, saveable: false, warnings: [{ code: 'REMOVED_ELEMENT', removal: true, message: 'm', detail: 'script' }] } }));
      c.htmlPreview.run({ htmlBody: INQ_HTML.htmlBody });
      await refresh(fixture);
      expect(root().querySelector('.rt-save-reason')?.textContent).toContain('reports.templates.html.save.fixOne');
      expect(saveBtn()?.disabled).toBe(true);
      expect(root().querySelector('.hte-check--removal')).toBeTruthy();
    });

    it('a style template opened by an HTML editor shows the type read-only and keeps the style tabs', async () => {
      await setup('7');
      expect(root().querySelector('.rt-kind-readonly')?.textContent).toContain('reports.templates.kind.style');
      expect(root().querySelectorAll('.tab-item').length).toBe(2);
    });

    it('without the HTML update privilege an HTML template can be read but not saved', async () => {
      await setup('H1', [REPORTS_PRIVILEGES.templateQuery, REPORTS_PRIVILEGES.templateSave], INQ_HTML);
      expect(root().querySelector('app-html-template-editor')).toBeTruthy();
      expect(root().querySelector('.rt-kind-readonly')).toBeTruthy();
      expect(saveBtn()).toBeNull();
      expect(root().querySelector('.hte-preview-btn')).toBeNull();
      expect(root().querySelector('.hte-starter-btn')).toBeNull();
    });
  });
});
