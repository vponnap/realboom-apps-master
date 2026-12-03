import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { DomSanitizer } from '@angular/platform-browser';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { ReportPreviewComponent } from './report-preview.component';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { LoaderService } from '../../shared/service/loader.service';

describe('ReportPreviewComponent', () => {
  let post: { previewReport: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let http: { get: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };

  function create(data: unknown): ReportPreviewComponent {
    return TestBed.runInInjectionContext(
      () =>
        new ReportPreviewComponent(
          data,
          dialogRef as unknown as RptDialogRef<ReportPreviewComponent>,
          post as unknown as PostService,
          toaster as unknown as ToastService,
          http as unknown as HttpClient,
          new LoaderService(),
          { bypassSecurityTrustResourceUrl: (u: string) => u } as unknown as DomSanitizer,
        ),
    );
  }

  beforeEach(() => {
    localStorage.clear();
    post = { previewReport: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    http = { get: vi.fn() };
    dialogRef = { close: vi.fn() };
    (URL as unknown as { createObjectURL: () => string }).createObjectURL = () => 'blob:test';
    (URL as unknown as { revokeObjectURL: () => void }).revokeObjectURL = () => undefined;
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  afterEach(() => localStorage.clear());

  it('reports missing details and requests nothing', () => {
    const c = create({});
    c.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.preview.toasts.previewFailed', 'reports.preview.toasts.detailsMissing');
    expect(post.previewReport).not.toHaveBeenCalled();
  });

  it('requests nothing without the preview privilege', () => {
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: [REPORTS_PRIVILEGES.generatedQuery] }));
    const c = create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } });
    c.ngOnInit();
    expect(post.previewReport).not.toHaveBeenCalled();
    expect(c.previewMode).toBeNull();
  });

  it('shows a PDF in the frame', () => {
    post.previewReport.mockReturnValue(of({ body: new Blob(['x'], { type: 'application/pdf' }) }));
    const c = create({ element: { fileName: 'a.pdf', filePath: '/p', productName: 'P', fileStorageChannel: 'S3', reportFormat: 'PDF' } });
    c.ngOnInit();
    expect(post.previewReport).toHaveBeenCalledWith(APIPath.PREVIEW_REPORT, {
      requestObject: { fileName: 'a.pdf', filePath: '/p', productName: 'P', fileStorageChannel: 'S3', reportFormat: 'PDF' },
    });
    expect(c.previewMode).toBe('PDF');
    expect(c.pdfPreviewUrl).toBe('blob:test');
    expect(c.previewTitle).toBe('a.pdf');
    expect(toaster.success).toHaveBeenCalledWith('reports.preview.toasts.retrieve', 'reports.preview.toasts.loaded');
  });

  it('asks for the CSV companion file when the report is a CSV', () => {
    post.previewReport.mockReturnValue(of({ body: new Blob([], { type: 'text/csv' }) }));
    const c = create({ element: { fileName: 'a.zip', filePath: '/p.zip', csvFileName: 'a.csv', csvFilePath: '/p.csv', reportFormat: 'csv' } });
    c.ngOnInit();
    const payload = post.previewReport.mock.calls[0][1] as { requestObject: { fileName: string; filePath: string; reportFormat: string } };
    expect(payload.requestObject.fileName).toBe('a.csv');
    expect(payload.requestObject.filePath).toBe('/p.csv');
    expect(payload.requestObject.reportFormat).toBe('CSV');
  });

  it('reports an empty or missing file', () => {
    post.previewReport.mockReturnValue(of({ body: new Blob([]) }));
    create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } }).ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.preview.toasts.previewFailed', 'reports.preview.toasts.noFile');
  });

  it('reports a failed call with the API message or the fallback text', () => {
    post.previewReport.mockReturnValueOnce(throwError(() => ({ errorMessage: 'down' })));
    create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } }).ngOnInit();
    expect(toaster.error).toHaveBeenLastCalledWith('reports.preview.toasts.apiFailed', 'down');
    post.previewReport.mockReturnValueOnce(throwError(() => ({})));
    create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } }).ngOnInit();
    expect(toaster.error).toHaveBeenLastCalledWith('reports.preview.toasts.apiFailed', 'reports.preview.toasts.loadFailed');
  });

  it('follows a presigned URL answered as JSON', async () => {
    const json = new Blob([JSON.stringify({ responseObject: { presignedUrl: 'https://s3/x' } })], { type: 'application/json' });
    post.previewReport.mockReturnValue(of({ body: json }));
    http.get.mockReturnValue(of(new Blob(['pdf'], { type: 'application/pdf' })));
    const c = create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } });
    c.ngOnInit();
    await vi.waitFor(() => expect(http.get).toHaveBeenCalledWith('https://s3/x', { responseType: 'blob' }));
    await vi.waitFor(() => expect(c.previewMode).toBe('PDF'));
  });

  it('shows the message of a JSON answer without a URL', async () => {
    const json = new Blob([JSON.stringify({ message: 'gone' })], { type: 'application/json' });
    post.previewReport.mockReturnValue(of({ body: json }));
    create({ element: { fileName: 'a.pdf', filePath: '/p', reportFormat: 'PDF' } }).ngOnInit();
    await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledWith('reports.preview.toasts.apiFailed', 'gone'));
  });

  it('close closes the dialog', () => {
    create({}).close();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
