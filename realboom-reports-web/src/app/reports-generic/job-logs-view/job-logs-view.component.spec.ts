import { TestBed } from '@angular/core/testing';
import { RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { JobLogsViewComponent } from './job-logs-view.component';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';

describe('JobLogsViewComponent', () => {
  let post: { doPostInq: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };

  function create(): JobLogsViewComponent {
    return TestBed.runInInjectionContext(
      () =>
        new JobLogsViewComponent(
          { element: { id: 'job-1' } },
          dialogRef as unknown as RptDialogRef<JobLogsViewComponent>,
          post as unknown as PostService,
          toaster as unknown as ToastService,
        ),
    );
  }

  beforeEach(() => {
    post = { doPostInq: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  it('loads the execution of the opened row, steps included', () => {
    post.doPostInq.mockReturnValue(
      of({ success: true, message: 'ok', responseObject: { reportCode: 'R1', executionSteps: [{ stage: 'FETCH', status: 'COMPLETED' }] } }),
    );
    const c = create();
    c.ngOnInit();
    expect(post.doPostInq).toHaveBeenCalledWith(APIPath.JOBLOGS_INQ, 'job-1');
    expect(c.reportsmetadata.reportCode).toBe('R1');
    expect(c.reportsmetadata.executionSteps).toHaveLength(1);
    expect(toaster.success).toHaveBeenCalledWith('reports.jobLogs.toasts.retrieve', 'ok');
  });

  it('keeps the empty model when the call is not successful', () => {
    post.doPostInq.mockReturnValue(of({ success: false, message: 'no' }));
    const c = create();
    c.ngOnInit();
    expect(c.reportsmetadata.reportCode).toBeUndefined();
    expect(toaster.success).not.toHaveBeenCalled();
  });

  it('shows an error toast when the call fails', () => {
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'bad' })));
    const c = create();
    c.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.jobLogs.toasts.apiFailed', 'bad');
    expect(c.isLoading).toBe(false);
  });

  it('cancel closes the dialog', () => {
    create().cancel();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
