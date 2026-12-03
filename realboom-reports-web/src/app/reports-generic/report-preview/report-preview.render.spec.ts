import { HttpClient } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateModule } from '@ngx-translate/core';
import LuckyExcel from 'luckyexcel';
import { ROU_PRIVILEGES_STORAGE_KEY } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { LuckysheetLoaderService } from './luckysheet-loader.service';
import { ReportPreviewComponent } from './report-preview.component';

type Spy = ReturnType<typeof vi.fn>;

describe('ReportPreviewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportPreviewComponent>;
  let c: ReportPreviewComponent;
  let post: { previewReport: Spy };
  let toaster: { success: Spy; error: Spy };
  let http: { get: Spy };
  let dialogRef: { close: Spy };
  let loader: { load: Spy; release: Spy };
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(element: unknown, body: Blob | null = new Blob(['x'], { type: 'application/pdf' }), privileges: string[] = Object.values(REPORTS_PRIVILEGES)): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: privileges }));
    post = { previewReport: vi.fn(() => of({ body })) };
    toaster = { success: vi.fn(), error: vi.fn() };
    http = { get: vi.fn(() => of(new Blob(['y']))) };
    dialogRef = { close: vi.fn() };
    loader = { load: vi.fn(() => Promise.resolve({})), release: vi.fn() };
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('about:blank');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        { provide: RPT_DIALOG_DATA, useValue: element === undefined ? {} : { element } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: HttpClient, useValue: http },
        { provide: LuckysheetLoaderService, useValue: loader },
      ],
    });
    fixture = TestBed.createComponent(ReportPreviewComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    vi.useRealTimers();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the PDF in a frame with the file name as title', async () => {
    await open({ fileName: 'daily.pdf', filePath: '/d', productName: 'P', reportFormat: 'PDF', fileStorageChannel: 'SFTP' });
    expect(root().querySelector('h2')?.textContent).toBe('daily.pdf');
    expect(root().querySelector('.preview-kicker')?.textContent).toBe('PDF');
    expect(root().querySelector('iframe.pdf-frame')).toBeTruthy();
    expect(post.previewReport).toHaveBeenCalledWith(APIPath.PREVIEW_REPORT, { requestObject: { fileName: 'daily.pdf', filePath: '/d', productName: 'P', fileStorageChannel: 'SFTP', reportFormat: 'PDF' } });
    expect(c.previewMode).toBe('PDF');
    root().querySelector<HTMLButtonElement>('.close-button')!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('shows the sheet container for a CSV and fills it once luckysheet and the container exist', async () => {
    vi.useFakeTimers();
    const create = vi.fn();
    const destroy = vi.fn();
    (window as unknown as { luckysheet: unknown }).luckysheet = { create, destroy };
    try {
      await open({ fileName: 'a.csv', csvFileName: 'a-csv.csv', csvFilePath: '/csv/a.csv', reportFormat: 'CSV' }, new Blob(['h1,h2\n1\n'], { type: 'text/csv' }));
      expect(post.previewReport.mock.calls[0][1].requestObject).toMatchObject({ fileName: 'a-csv.csv', filePath: '/csv/a.csv' });
      await vi.advanceTimersByTimeAsync(500);
      await refresh(fixture);
      expect(root().querySelector('#report-preview-sheet')).toBeTruthy();
      await vi.advanceTimersByTimeAsync(1000);
      expect(create).toHaveBeenCalledTimes(1);
      const arg = create.mock.calls[0][0];
      expect(arg.container).toBe('report-preview-sheet');
      expect(arg.data[0].data[1].map((cell: { v: string }) => cell.v)).toEqual(['1', '']);
      expect(destroy).toHaveBeenCalled();
    } finally {
      delete (window as unknown as { luckysheet?: unknown }).luckysheet;
    }
  });

  it('says the preview is not available without the preview privilege', async () => {
    await open({ fileName: 'a.pdf', reportFormat: 'PDF' }, null, [REPORTS_PRIVILEGES.generatedQuery]);
    expect(post.previewReport).not.toHaveBeenCalled();
    expect(root().textContent).toContain('reports.preview.notAvailable');
  });

  it('tells the user when the details are missing', async () => {
    await open(undefined);
    expect(post.previewReport).not.toHaveBeenCalled();
    expect(toaster.error).toHaveBeenCalled();
    expect(root().querySelector('h2')?.textContent).toBe('reports.preview.defaultTitle');
    expect(root().querySelector('.preview-kicker')?.textContent).toBe('reports.preview.kickerFallback');
  });

  it('shows the loading state while the file is requested', async () => {
    await open({ fileName: 'a.pdf', reportFormat: 'PDF' });
    c.isLoading = true;
    await refresh(fixture);
    expect(root().textContent).toContain('reports.preview.loading');
    expect(root().querySelector('iframe')).toBeNull();
  });

  describe('answers', () => {
    it('reports an empty file and a failing call', async () => {
      await open({ fileName: 'a.pdf', reportFormat: 'PDF' }, new Blob([]));
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.noFile');
      post.previewReport.mockReturnValue(of({ body: 'not a blob' }));
      c.previewReport(c.reportsmetadata);
      expect(toaster.error).toHaveBeenCalledTimes(2);
      post.previewReport.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
      c.previewReport(c.reportsmetadata);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
      post.previewReport.mockReturnValue(throwError(() => ({})));
      c.previewReport(c.reportsmetadata);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.loadFailed');
      expect(c.isLoading).toBe(false);
    });

    it('follows a presigned URL answered as JSON and reports a failed download', async () => {
      const json = (o: unknown) => new Blob([JSON.stringify(o)], { type: 'application/json' });
      await open({ fileName: 'a.pdf', reportFormat: 'PDF' }, json({ responseObject: { presignedUrl: 'http://s3/a' } }));
      await vi.waitFor(() => expect(http.get).toHaveBeenCalledWith('http://s3/a', { responseType: 'blob' }));
      await vi.waitFor(() => expect(toaster.success).toHaveBeenCalled());
      http.get.mockReturnValue(throwError(() => new Error('x')));
      post.previewReport.mockReturnValue(of({ body: json({ presignedUrl: 'http://s3/b' }) }));
      c.previewReport(c.reportsmetadata);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.fetchFileFailed'));
    });

    it('reports a JSON answer without a URL and one that is not JSON', async () => {
      await open({ fileName: 'a.pdf', reportFormat: 'PDF' }, new Blob([JSON.stringify({ message: 'nope' })], { type: 'application/json' }));
      await vi.waitFor(() => expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'nope'));
      post.previewReport.mockReturnValue(of({ body: new Blob([JSON.stringify({})], { type: 'application/json' }) }));
      c.previewReport(c.reportsmetadata);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.unexpectedResponse'));
      post.previewReport.mockReturnValue(of({ body: new Blob(['{{'], { type: 'application/json' }) }));
      c.previewReport(c.reportsmetadata);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledTimes(3));
    });
  });

  describe('spreadsheet previews', () => {
    it('reads an xlsx with luckyexcel and creates the sheet', async () => {
      vi.useFakeTimers();
      const create = vi.fn();
      (window as unknown as { luckysheet: unknown }).luckysheet = { create };
      const container = document.createElement('div');
      container.id = 'report-preview-sheet';
      document.body.appendChild(container);
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [{ name: 's' }], info: { name: 'Book' } })) as never);
      try {
        await open({ fileName: 'a.xlsx', reportFormat: 'XLSX' }, new Blob(['x']));
        await vi.advanceTimersByTimeAsync(1500);
        expect(create).toHaveBeenCalledWith(expect.objectContaining({ title: 'Book', data: [{ name: 's' }] }));
      } finally {
        container.remove();
        delete (window as unknown as { luckysheet?: unknown }).luckysheet;
      }
    });

    it('reports an unreadable workbook, a failing library and an empty CSV', async () => {
      const read = vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({})) as never);
      await open({ fileName: 'a.xlsx', reportFormat: 'XLSX' }, new Blob(['x']));
      await vi.waitFor(() => expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.excelReadFailed'));
      read.mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [{}] })) as never);
      loader.load.mockImplementation(() => Promise.reject(new Error('no lib')));
      post.previewReport.mockReturnValue(of({ body: new Blob(['x']) }));
      c.previewReport(c.reportsmetadata);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledTimes(2));
      c.reportsmetadata.reportFormat = 'CSV';
      c.reportsmetadata.fileName = 'a.csv';
      post.previewReport.mockReturnValue(of({ body: new Blob(['\n\n'], { type: 'text/csv' }) }));
      c.previewReport(c.reportsmetadata);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reports.preview.toasts.csvEmpty'));
    });
  });

  it('cleans up the object URL, the poll and luckysheet when destroyed, tolerating a failing destroy', async () => {
    const destroy = vi.fn(() => {
      throw new Error('boom');
    });
    (window as unknown as { luckysheet: unknown }).luckysheet = { destroy };
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    try {
      await open({ fileName: 'a.pdf', reportFormat: 'PDF' });
      fixture.destroy();
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('about:blank');
      expect(loader.release).toHaveBeenCalled();
      expect(warn).toHaveBeenCalled();
    } finally {
      delete (window as unknown as { luckysheet?: unknown }).luckysheet;
    }
  });
});
