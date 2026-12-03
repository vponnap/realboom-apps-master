import { ErrorHandler } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouAppDialogService, RouTimezoneService } from 'rou-shared-lib';
import { of, Subject, throwError } from 'rxjs';
import { refresh } from '../../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../../core/constants/reports-privileges.constants';
import { HtmlPreviewResponse, HtmlTemplateGuide, ReportsApiEnvelope } from '../../../shared/html-template.model';
import { PostService } from '../../../shared/service/post.service';
import { ToastService } from '../../../shared/service/toast.service';
import { ReportsGenericModule } from '../../reports-generic.module';
import { HtmlTemplateEditorComponent } from './html-template-editor.component';
import { HtmlTemplatePreviewService } from './html-template-preview.service';

type Spy = ReturnType<typeof vi.fn>;

const GUIDE: HtmlTemplateGuide = {
  starterHtml: '<h1>{{reportName}}</h1>',
  variables: [
    { name: 'reportName', availableIn: 'report', type: 'text', description: 'Report name.' },
    { name: 'rows', availableIn: 'report', type: 'list', description: 'Data rows.' },
    { name: 'number', availableIn: 'rows', type: 'mystery', description: 'Row number.' },
  ],
  fontFamilies: ['Noto Sans'],
  paperSizes: ['A4', 'LETTER'],
  orientations: ['PORTRAIT', 'LANDSCAPE'],
  maxBodyBytes: 100,
  maxRows: 5000,
  maxPreviewRows: 50,
  maxPages: 200,
  maxDataUriBytes: 1000,
};

function answer(partial: Partial<HtmlPreviewResponse> = {}): ReportsApiEnvelope<HtmlPreviewResponse> {
  return {
    success: true,
    responseObject: { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 2048, pageCount: 3, saveable: true, warnings: [], ...partial },
  };
}

describe('HtmlTemplateEditorComponent', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<HtmlTemplateEditorComponent>;
  let c: HtmlTemplateEditorComponent;
  let post: { htmlTemplateStarter: Spy; htmlTemplatePreview: Spy };
  let confirm: Spy;
  let toaster: { success: Spy; error: Spy };
  let errors: unknown[];
  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';
  const q = <T extends Element = HTMLElement>(selector: string) => root().querySelector<T>(selector);
  const code = () => q<HTMLTextAreaElement>('textarea.hte-textarea')!;

  async function setup(privileges: string[] = Object.values(REPORTS_PRIVILEGES), body = '', guide: HtmlTemplateGuide | null = GUIDE): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    errors = [];
    post = {
      htmlTemplateStarter: vi.fn(() => of({ success: !!guide, responseObject: guide })),
      htmlTemplatePreview: vi.fn(() => of(answer())),
    };
    confirm = vi.fn(() => of(true));
    toaster = { success: vi.fn(), error: vi.fn() };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('about:blank');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        HtmlTemplatePreviewService,
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: RouAppDialogService, useValue: { confirm } },
        { provide: RouTimezoneService, useValue: { supportedTimezones: () => ['Asia/Kolkata', 'UTC'] } },
      ],
    });
    fixture = TestBed.createComponent(HtmlTemplateEditorComponent);
    c = fixture.componentInstance;
    if (body) fixture.componentRef.setInput('body', body);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  /** Types without waiting for stability (usable under fake timers): runs effects and change detection at once. */
  function typeNow(value: string): void {
    code().value = value;
    code().dispatchEvent(new Event('input'));
    TestBed.tick();
    fixture.componentRef.changeDetectorRef.detectChanges();
  }

  async function type(value: string): Promise<void> {
    code().value = value;
    code().dispatchEvent(new Event('input'));
    await refresh(fixture);
  }

  afterEach(() => {
    vi.useRealTimers();
    fixture?.destroy();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  describe('privileges', () => {
    it('without the guide privilege hides the starter and placeholders and explains why', async () => {
      await setup([REPORTS_PRIVILEGES.htmlTemplatePreviewCreate]);
      expect(post.htmlTemplateStarter).not.toHaveBeenCalled();
      expect(q('.hte-starter-btn')).toBeNull();
      expect(q('.hte-vars-toggle')).toBeNull();
      expect(text()).toContain('reports.templates.html.editor.noGuide');
      expect(Array.from(root().querySelectorAll<HTMLOptionElement>('select.hte-paper option')).map((o) => o.value)).toEqual(['A3', 'A4', 'A5', 'LETTER', 'LEGAL']);
    });

    it('without the preview privilege shows no preview controls and never previews', async () => {
      await setup([REPORTS_PRIVILEGES.htmlTemplateGuideRead], '<p>x</p>');
      expect(q('.hte-preview-btn')).toBeNull();
      expect(q('.hte-auto')).toBeNull();
      expect(text()).toContain('reports.templates.html.preview.noPrivilege');
      await new Promise((resolve) => setTimeout(resolve, 0));
      expect(post.htmlTemplatePreview).not.toHaveBeenCalled();
    });

    it('with every privilege loads the guide: paper sizes from it and the size limit reported to the form', async () => {
      const limits: Array<number | null> = [];
      localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: Object.values(REPORTS_PRIVILEGES) }));
      await setup();
      c.maxBytesChange.subscribe((v) => limits.push(v));
      c.ngOnInit();
      expect(post.htmlTemplateStarter).toHaveBeenCalled();
      expect(limits).toEqual([100]);
      expect(Array.from(root().querySelectorAll<HTMLOptionElement>('select.hte-paper option')).map((o) => o.value)).toEqual(['A4', 'LETTER']);
      expect(q('.hte-preview-btn')).toBeTruthy();
      expect(q('.hte-starter-btn')).toBeTruthy();
    });

    it('keeps the fallback lists when the guide answer is empty or fails', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '', { ...GUIDE, paperSizes: [], orientations: [], maxBodyBytes: 0 });
      expect(c.paperSizes()).toEqual(['A3', 'A4', 'A5', 'LETTER', 'LEGAL']);
      expect(c.orientations()).toEqual(['PORTRAIT', 'LANDSCAPE']);
      expect(c.maxBytes()).toBeNull();
      expect(q('.hte-size')?.textContent?.trim()).toBe('0 B');
      post.htmlTemplateStarter.mockReturnValue(throwError(() => new Error('down')));
      c.ngOnInit();
      expect(c.guideLoading()).toBe(false);
    });
  });

  describe('starter template', () => {
    it('fills an empty editor without asking', async () => {
      await setup();
      q('.hte-starter-btn')!.click();
      await refresh(fixture);
      expect(confirm).not.toHaveBeenCalled();
      expect(c.body()).toBe(GUIDE.starterHtml);
      expect(code().value).toBe(GUIDE.starterHtml);
    });

    it('asks before replacing existing content and keeps it when the author declines', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '<p>mine</p>');
      confirm.mockReturnValueOnce(of(false));
      c.insertStarter();
      expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ title: 'reports.templates.html.starterConfirm.title', variant: 'warning' }));
      expect(c.body()).toBe('<p>mine</p>');
      c.insertStarter();
      expect(c.body()).toBe(GUIDE.starterHtml);
    });

    it('loads the guide on demand when it is not there yet', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '', null);
      expect(c.guide()).toBeNull();
      post.htmlTemplateStarter.mockReturnValue(of({ success: true, responseObject: GUIDE }));
      c.insertStarter();
      expect(c.body()).toBe(GUIDE.starterHtml);
    });
  });

  describe('placeholders', () => {
    it('opens the reference with each placeholder, its translated type and where it is available', async () => {
      await setup();
      const toggle = q<HTMLButtonElement>('.hte-vars-toggle')!;
      expect(toggle.getAttribute('aria-expanded')).toBe('false');
      toggle.click();
      await refresh(fixture);
      expect(toggle.getAttribute('aria-expanded')).toBe('true');
      const items = root().querySelectorAll('.hte-var');
      expect(items).toHaveLength(3);
      expect(items[0].textContent).toContain('{{reportName}}');
      expect(items[0].textContent).toContain('reports.templates.html.placeholders.types.text');
      expect(items[0].textContent).toContain('reports.templates.html.placeholders.anywhere');
      expect(items[2].textContent).toContain('mystery');
      expect(items[2].textContent).toContain('reports.templates.html.placeholders.inside');
      expect(c.section('rows')).toBe('{{#rows}}');
    });

    it('shows an empty note when the guide lists no placeholders', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '', { ...GUIDE, variables: undefined as never });
      c.togglePlaceholders();
      await refresh(fixture);
      expect(text()).toContain('reports.templates.html.placeholders.empty');
    });

    it('inserts at the cursor (a list as a section) and keeps the caret after it', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), 'AB');
      c.togglePlaceholders();
      await refresh(fixture);
      code().setSelectionRange(1, 1);
      root().querySelectorAll<HTMLButtonElement>('.hte-var-insert')[1].click();
      expect(c.body()).toBe('A{{#rows}}\n{{/rows}}B');
      expect(code().selectionStart).toBe(1 + '{{#rows}}\n{{/rows}}'.length);
    });

    it('copies to the clipboard and reports success, failure or a missing clipboard', async () => {
      await setup();
      const writeText = vi.fn(() => Promise.resolve());
      Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
      c.copyPlaceholder(GUIDE.variables[0]);
      await Promise.resolve();
      expect(writeText).toHaveBeenCalledWith('{{reportName}}');
      expect(toaster.success).toHaveBeenCalledWith('reports.templates.html.placeholders.copied', '{{reportName}}');
      writeText.mockReturnValueOnce(Promise.reject(new Error('denied')));
      c.copyPlaceholder(GUIDE.variables[0]);
      await new Promise((resolve) => setTimeout(resolve, 0));
      expect(toaster.error).toHaveBeenCalledWith('reports.templates.html.placeholders.copyFailed', '{{reportName}}');
      Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true });
      c.copyPlaceholder(GUIDE.variables[1]);
      expect(toaster.error).toHaveBeenLastCalledWith('reports.templates.html.placeholders.copyFailed', '{{#rows}}\n{{/rows}}');
    });
  });

  describe('code editor', () => {
    it('is a monospace, spellcheck-free LTR textarea with a line-number gutter that follows the text', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), 'a\nb');
      expect(code().getAttribute('spellcheck')).toBe('false');
      expect(code().getAttribute('wrap')).toBe('off');
      expect(q('.hte-code')?.getAttribute('dir')).toBe('ltr');
      expect(code().getAttribute('aria-describedby')).toBe(q('.hte-keyhint')?.id);
      expect(q('.hte-gutter')?.textContent).toBe('1\n2');
      await type('a\nb\nc\nd');
      expect(q('.hte-gutter')?.textContent).toBe('1\n2\n3\n4');
      code().scrollTop = 40;
      code().dispatchEvent(new Event('scroll'));
      expect(q<HTMLElement>('.hte-gutter')!.scrollTop).toBe(code().scrollTop);
    });

    it('Tab inserts two spaces; Escape then Tab, Shift+Tab or a modifier leave focus handling to the browser', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), 'ab');
      code().setSelectionRange(1, 1);
      const tab = new KeyboardEvent('keydown', { key: 'Tab', cancelable: true });
      code().dispatchEvent(tab);
      expect(tab.defaultPrevented).toBe(true);
      expect(c.body()).toBe('a  b');

      code().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      const released = new KeyboardEvent('keydown', { key: 'Tab', cancelable: true });
      code().dispatchEvent(released);
      expect(released.defaultPrevented).toBe(false);
      expect(c.body()).toBe('a  b');

      const shift = new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true, cancelable: true });
      code().dispatchEvent(shift);
      expect(shift.defaultPrevented).toBe(false);

      code().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      code().dispatchEvent(new KeyboardEvent('keydown', { key: 'x' }));
      const again = new KeyboardEvent('keydown', { key: 'Tab', cancelable: true });
      code().dispatchEvent(again);
      expect(again.defaultPrevented).toBe(true);
    });

    it('counts UTF-8 bytes against the limit: normal, warning from 90 %, over the limit with a message', async () => {
      await setup();
      await type('x'.repeat(50));
      expect(q('.hte-size')?.textContent).toContain('reports.templates.html.editor.size');
      expect(c.sizeState()).toBe('ok');
      await type('x'.repeat(95));
      expect(q('.hte-size')?.classList.contains('hte-size--warn')).toBe(true);
      await type('తె'.repeat(20));
      expect(c.bytes()).toBe(120);
      expect(q('.hte-size')?.classList.contains('hte-size--over')).toBe(true);
      expect(q('.hte-too-large')?.textContent).toContain('reports.templates.html.editor.tooLarge');
      expect(code().getAttribute('aria-invalid')).toBe('true');
    });

    it('page settings write the model; a stored zone the browser does not list is still offered', async () => {
      await setup();
      const paper = q<HTMLSelectElement>('select.hte-paper')!;
      paper.value = 'LETTER';
      paper.dispatchEvent(new Event('change'));
      const orientation = q<HTMLSelectElement>('select.hte-orientation')!;
      orientation.value = 'LANDSCAPE';
      orientation.dispatchEvent(new Event('change'));
      const zone = q<HTMLSelectElement>('select.hte-zone')!;
      zone.value = 'UTC';
      zone.dispatchEvent(new Event('change'));
      expect([c.paperSize(), c.orientation(), c.timeZone()]).toEqual(['LETTER', 'LANDSCAPE', 'UTC']);
      expect(orientation.textContent).toContain('reports.templates.html.orientations.landscape');
      fixture.componentRef.setInput('timeZone', 'Europe/Legacy');
      await refresh(fixture);
      expect(c.zones()).toEqual(['Europe/Legacy', 'Asia/Kolkata', 'UTC']);
    });
  });

  describe('preview', () => {
    it('previews automatically 1.5 s after the last change, restarting the wait on every keystroke', async () => {
      await setup();
      vi.useFakeTimers();
      typeNow('<p>1</p>');
      vi.advanceTimersByTime(1000);
      typeNow('<p>12</p>');
      expect(q('.hte-cancel-btn')).toBeTruthy();
      expect(text()).toContain('reports.templates.html.preview.pending');
      vi.advanceTimersByTime(1499);
      expect(post.htmlTemplatePreview).not.toHaveBeenCalled();
      vi.advanceTimersByTime(1);
      expect(post.htmlTemplatePreview).toHaveBeenCalledTimes(1);
      expect(post.htmlTemplatePreview).toHaveBeenCalledWith({ htmlBody: '<p>12</p>', paperSize: 'A4', orientation: 'PORTRAIT' });
    });

    it('the Cancel button stops a pending preview; turning automatic preview off stops it too', async () => {
      await setup();
      vi.useFakeTimers();
      typeNow('<p>1</p>');
      q('.hte-cancel-btn')!.click();
      vi.advanceTimersByTime(3000);
      expect(post.htmlTemplatePreview).not.toHaveBeenCalled();

      typeNow('<p>2</p>');
      const auto = q<HTMLInputElement>('.hte-auto input')!;
      auto.checked = false;
      auto.dispatchEvent(new Event('change'));
      TestBed.tick();
      vi.advanceTimersByTime(3000);
      expect(post.htmlTemplatePreview).not.toHaveBeenCalled();
      typeNow('<p>3</p>');
      vi.advanceTimersByTime(3000);
      expect(post.htmlTemplatePreview).not.toHaveBeenCalled();
    });

    it('the Preview button renders at once, is disabled for an empty body and shows a loading state', async () => {
      await setup();
      expect(q<HTMLButtonElement>('.hte-preview-btn')!.disabled).toBe(true);
      expect(text()).toContain('reports.templates.html.preview.empty');
      const pending = new Subject<ReportsApiEnvelope<HtmlPreviewResponse>>();
      post.htmlTemplatePreview.mockReturnValueOnce(pending);
      fixture.componentRef.setInput('productName', 'PAY');
      fixture.componentRef.setInput('templateName', 'Daily');
      await type('<p>x</p>');
      q<HTMLButtonElement>('.hte-preview-btn')!.click();
      await refresh(fixture);
      expect(post.htmlTemplatePreview).toHaveBeenCalledWith({ htmlBody: '<p>x</p>', paperSize: 'A4', orientation: 'PORTRAIT', productName: 'PAY', templateName: 'Daily' });
      expect(root().querySelector('.hte-frame .spinner-border')).toBeTruthy();
      expect(text()).toContain('reports.templates.html.preview.loading');
      pending.next(answer());
      await refresh(fixture);
      expect(q('iframe.hte-pdf')).toBeTruthy();
      expect(text()).toContain('reports.templates.html.preview.meta');
      expect(c.bytesText(2048)).toBe('2.0 KB');
      expect(text()).toContain('reports.templates.html.warnings.none');
    });

    it('lists removals as errors that block saving and other findings as hints, with unknown placeholders by name', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '<p>x</p>');
      post.htmlTemplatePreview.mockReturnValue(of(answer({
        saveable: false,
        warnings: [
          { code: 'REMOVED_ELEMENT', removal: true, message: 'Removed <script>', detail: 'script' },
          { code: 'NEW_CODE', removal: true, message: 'Server text for a new code', detail: null },
          { code: 'UNKNOWN_PLACEHOLDER', removal: false, message: 'Unknown', detail: 'reprotName' },
          { code: 'HTML_PARSE_ISSUE', removal: false, message: 'Parser repaired', detail: 'line 3' },
        ],
      })));
      c.previewNow();
      await refresh(fixture);
      const removals = root().querySelectorAll('.hte-check--removal');
      const hints = root().querySelectorAll('.hte-check--hint');
      expect(removals).toHaveLength(2);
      expect(hints).toHaveLength(2);
      expect(removals[0].textContent).toContain('reports.templates.html.warnings.removedTag');
      expect(removals[0].textContent).toContain('reports.templates.html.warnings.codes.removedElement');
      expect(removals[0].querySelector('code')?.textContent).toBe('script');
      expect(removals[1].textContent).toContain('Server text for a new code');
      expect(hints[0].textContent).toContain('reports.templates.html.warnings.hintTag');
      expect(q('.hte-unknown')?.textContent).toContain('reports.templates.html.warnings.unknownPlaceholders');
      expect(c.joinNames(['a', 'b'], ', ')).toBe('a, b');
      expect(text()).not.toContain('reports.templates.html.warnings.none');
    });

    it('shows a translated error per code, and the server message only for the generic one', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '<p>x</p>');
      post.htmlTemplatePreview.mockReturnValue(throwError(() => ({ status: 422, error: { responseObject: { code: 'HTML_TEMPLATE_LIMIT', message: 'too many', details: { limit: 'PAGES', allowed: 200 } } } })));
      c.previewNow();
      await refresh(fixture);
      expect(q('.hte-error')?.textContent).toContain('reports.templates.html.errors.limitPages');
      expect(q('.hte-error__server')).toBeNull();
      post.htmlTemplatePreview.mockReturnValue(throwError(() => ({ status: 500, error: { responseObject: { code: 'INTERNAL_ERROR', message: 'Database down' } } })));
      c.previewNow();
      await refresh(fixture);
      expect(q('.hte-error')?.textContent).toContain('reports.templates.html.errors.generic');
      expect(q('.hte-error__server')?.textContent).toContain('Database down');
    });

    it('shows field errors next to their control and other field errors with the checks', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '<p>x</p>');
      c.preview.applySaveError({
        code: 'HTML_TEMPLATE_INVALID', status: 400, messageKey: 'reports.templates.html.errors.invalid', params: {}, serverMessage: null,
        fieldErrors: [
          { field: 'htmlBody', message: 'Unclosed section rows' },
          { field: 'paperSize', message: 'Unsupported paper size' },
          { field: 'orientation', message: 'Unsupported orientation' },
          { field: 'reportFormat', message: 'PDF only' },
        ],
        removed: [{ code: 'REMOVED_URL', message: 'url', detail: 'https://evil.example' }],
      });
      await refresh(fixture);
      expect(q('.hte-body-error')?.textContent).toContain('Unclosed section rows');
      expect(q('select.hte-paper')?.classList.contains('is-invalid')).toBe(true);
      expect(text()).toContain('Unsupported orientation');
      const removals = root().querySelectorAll('.hte-check--removal');
      expect(removals).toHaveLength(2);
      expect(removals[1].textContent).toContain('reports.templates.html.fields.reportFormat');
      expect(q('.hte-error')?.textContent).toContain('reports.templates.html.errors.invalid');
    });

    it('open and download act on the current PDF', async () => {
      await setup(Object.values(REPORTS_PRIVILEGES), '<p>x</p>');
      const open = vi.spyOn(c.preview, 'openInNewTab').mockImplementation(() => undefined);
      const download = vi.spyOn(c.preview, 'download').mockImplementation(() => undefined);
      expect(q<HTMLButtonElement>('.hte-open-btn')!.disabled).toBe(true);
      c.previewNow();
      await refresh(fixture);
      q<HTMLButtonElement>('.hte-open-btn')!.click();
      q<HTMLButtonElement>('.hte-download-btn')!.click();
      expect(open).toHaveBeenCalled();
      expect(download).toHaveBeenCalled();
      expect(errors).toEqual([]);
    });
  });
});
