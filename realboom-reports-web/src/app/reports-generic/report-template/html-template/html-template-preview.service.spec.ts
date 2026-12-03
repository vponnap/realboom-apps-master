import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Observable, of, Subject, throwError } from 'rxjs';
import { HtmlPreviewRequest, HtmlPreviewResponse, ReportsApiEnvelope } from '../../../shared/html-template.model';
import { PostService } from '../../../shared/service/post.service';
import { HtmlTemplatePreviewService } from './html-template-preview.service';

const REQUEST: HtmlPreviewRequest = { htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'PORTRAIT' };

function answer(partial: Partial<HtmlPreviewResponse> = {}): ReportsApiEnvelope<HtmlPreviewResponse> {
  return {
    success: true,
    responseObject: { contentType: 'application/pdf', fileName: 'preview.pdf', pdfBase64: btoa('%PDF'), sizeBytes: 4, pageCount: 2, saveable: true, warnings: [], ...partial },
  };
}

describe('HtmlTemplatePreviewService', () => {
  let service: HtmlTemplatePreviewService;
  let preview: ReturnType<typeof vi.fn>;
  let created: number;
  let revoked: string[];

  beforeEach(() => {
    created = 0;
    revoked = [];
    vi.spyOn(URL, 'createObjectURL').mockImplementation(() => `blob:pdf-${++created}`);
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation((url: string) => { revoked.push(url); });
    preview = vi.fn(() => of(answer()));
    TestBed.configureTestingModule({
      providers: [HtmlTemplatePreviewService, { provide: PostService, useValue: { htmlTemplatePreview: preview } }],
    });
    service = TestBed.inject(HtmlTemplatePreviewService);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('debounces: only the last of several quick changes is previewed, 1.5 s after it', () => {
    vi.useFakeTimers();
    service.schedule({ ...REQUEST, htmlBody: '<p>1</p>' });
    vi.advanceTimersByTime(1000);
    service.schedule({ ...REQUEST, htmlBody: '<p>2</p>' });
    expect(service.status()).toBe('pending');
    expect(service.busy()).toBe(true);
    vi.advanceTimersByTime(1499);
    expect(preview).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(preview).toHaveBeenCalledTimes(1);
    expect(preview).toHaveBeenCalledWith({ ...REQUEST, htmlBody: '<p>2</p>' });
    expect(service.status()).toBe('ready');
  });

  it('never keeps more than one request in flight: a newer preview aborts the older one', () => {
    const first = new Subject<ReportsApiEnvelope<HtmlPreviewResponse>>();
    const second = new Subject<ReportsApiEnvelope<HtmlPreviewResponse>>();
    preview.mockReturnValueOnce(first).mockReturnValueOnce(second);
    service.run(REQUEST);
    expect(first.observed).toBe(true);
    expect(service.status()).toBe('loading');
    service.run({ ...REQUEST, htmlBody: '<p>newer</p>' });
    expect(first.observed).toBe(false);
    expect(second.observed).toBe(true);
    second.next(answer({ pageCount: 3 }));
    expect(service.result()?.pageCount).toBe(3);
  });

  it('cancel stops a pending wait and a running request and keeps the last outcome', () => {
    vi.useFakeTimers();
    service.schedule(REQUEST);
    service.cancel();
    vi.advanceTimersByTime(5000);
    expect(preview).not.toHaveBeenCalled();
    expect(service.status()).toBe('idle');

    service.run(REQUEST);
    expect(service.status()).toBe('ready');
    const running = new Subject<ReportsApiEnvelope<HtmlPreviewResponse>>();
    preview.mockReturnValueOnce(running);
    service.run(REQUEST);
    service.cancel();
    expect(running.observed).toBe(false);
    expect(service.status()).toBe('ready');
    service.cancel();
    expect(service.status()).toBe('ready');
  });

  it('does nothing for a blank body, and scheduling a blank body cancels the wait', () => {
    vi.useFakeTimers();
    service.run({ ...REQUEST, htmlBody: '   ' });
    expect(preview).not.toHaveBeenCalled();
    service.schedule(REQUEST);
    service.schedule({ ...REQUEST, htmlBody: '' });
    vi.advanceTimersByTime(5000);
    expect(preview).not.toHaveBeenCalled();
    expect(service.status()).toBe('idle');
  });

  it('shows the PDF through an object URL and revokes each URL it replaces and on destroy', () => {
    service.run(REQUEST);
    expect(service.objectUrl()).toBe('blob:pdf-1');
    expect(service.frameUrl()).toBeTruthy();
    service.run(REQUEST);
    expect(service.objectUrl()).toBe('blob:pdf-2');
    expect(revoked).toEqual(['blob:pdf-1']);
    service.ngOnDestroy();
    expect(revoked).toEqual(['blob:pdf-1', 'blob:pdf-2']);
    expect(service.objectUrl()).toBeNull();
    expect(service.frameUrl()).toBeNull();
  });

  it('exposes the findings of the preview: unsaveable previews block saving', () => {
    preview.mockReturnValue(of(answer({
      saveable: false,
      warnings: [
        { code: 'REMOVED_ELEMENT', removal: true, message: 'script removed', detail: 'script' },
        { code: 'UNKNOWN_PLACEHOLDER', removal: false, message: 'unknown', detail: 'reprotName' },
      ],
    })));
    service.run(REQUEST);
    expect(service.issues().blocking).toBe(1);
    expect(service.issues().removals[0].detail).toBe('script');
    expect(service.issues().unknownPlaceholders).toEqual(['reprotName']);
  });

  it('treats an answer without success or PDF as an error with the server message', () => {
    preview.mockReturnValue(of({ success: false, message: 'renderer said no', responseObject: null } as unknown as ReportsApiEnvelope<HtmlPreviewResponse>));
    service.run(REQUEST);
    expect(service.status()).toBe('error');
    expect(service.error()?.serverMessage).toBe('renderer said no');
    preview.mockReturnValue(of(null as unknown as ReportsApiEnvelope<HtmlPreviewResponse>));
    service.run(REQUEST);
    expect(service.error()?.messageKey).toBe('reports.templates.html.errors.generic');
  });

  it('turns a failed call into an error view and keeps the previous PDF on screen', () => {
    service.run(REQUEST);
    preview.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503, error: { success: false, responseObject: { code: 'HTML_TEMPLATE_RENDER_BUSY' } } })));
    service.run(REQUEST);
    expect(service.status()).toBe('error');
    expect(service.error()?.messageKey).toBe('reports.templates.html.errors.busy');
    expect(service.objectUrl()).toBe('blob:pdf-1');
    service.cancel();
    expect(service.status()).toBe('error');
    service.noteEdit();
    expect(service.error()).not.toBeNull();
  });

  it('a refused save shows its findings until the author edits again', () => {
    service.applySaveError({
      code: 'HTML_TEMPLATE_INVALID', status: 400, messageKey: 'k', params: {}, serverMessage: null,
      fieldErrors: [{ field: 'htmlBody', message: 'bad' }], removed: [],
    });
    expect(service.status()).toBe('error');
    expect(service.issues().blocking).toBe(1);
    service.noteEdit();
    expect(service.error()).toBeNull();
    expect(service.status()).toBe('idle');
    expect(service.issues().blocking).toBe(0);

    service.run(REQUEST);
    service.applySaveError({ code: 'CONFLICT', status: 409, messageKey: 'k', params: {}, serverMessage: null, fieldErrors: [], removed: [] });
    service.noteEdit();
    expect(service.status()).toBe('ready');
  });

  it('a successful preview clears an earlier save error', () => {
    service.applySaveError({ code: 'HTML_TEMPLATE_INVALID', status: 400, messageKey: 'k', params: {}, serverMessage: null, fieldErrors: [], removed: [] });
    service.run(REQUEST);
    expect(service.error()).toBeNull();
    service.noteEdit();
    expect(service.status()).toBe('ready');
  });

  it('opens the PDF in a new tab and downloads it under the server file name', () => {
    const open = vi.spyOn(window, 'open').mockReturnValue(null);
    service.openInNewTab();
    service.download();
    expect(open).not.toHaveBeenCalled();
    service.run(REQUEST);
    service.openInNewTab();
    expect(open).toHaveBeenCalledWith('blob:pdf-1', '_blank');
    const names: string[] = [];
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { names.push(this.download); });
    service.download();
    expect(names).toEqual(['preview.pdf']);
    preview.mockReturnValue(of(answer({ fileName: '' })));
    service.run(REQUEST);
    service.download();
    expect(names).toEqual(['preview.pdf', 'html-template-preview.pdf']);
  });

  it('decodes the PDF with the content type of the answer, defaulting to application/pdf', () => {
    preview.mockReturnValue(of(answer({ contentType: '' })) as Observable<ReportsApiEnvelope<HtmlPreviewResponse>>);
    service.run(REQUEST);
    const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob;
    expect(blob.type).toBe('application/pdf');
  });
});
