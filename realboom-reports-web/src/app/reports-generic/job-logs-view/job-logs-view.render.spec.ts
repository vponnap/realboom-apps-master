import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { JobLogsViewComponent } from './job-logs-view.component';

const JOB = {
  id: 'job-1', productName: 'Switch', fileName: 'orders.pdf', filePath: '/reports/orders.pdf', fileStorageChannel: 'SFTP', deliveryChannel: 'NMS',
  processingStatus: 'COMPLETED', deliveryStatus: 'SENT', attemptCount: 1, maxRetries: 3, triggeredBy: 'SCHEDULER', reportCode: 'RC-9', reportVersion: 4,
  totalExecutionDurationMs: 1234, totalRecordsProcessed: 5000, fileSizeBytes: 2048, tps: 400,
  executionSteps: [
    { stage: 'FETCH', status: 'COMPLETED', durationMs: 100, threadName: 'worker-1', message: 'fetched rows' },
    { stage: 'RENDER', status: 'FAILED', durationMs: 50, threadName: 'worker-2', message: 'render failed' },
  ],
};

describe('JobLogsViewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<JobLogsViewComponent>;
  let dialogRef: { close: ReturnType<typeof vi.fn> };
  const root = () => fixture.nativeElement as HTMLElement;

  async function open(job: object): Promise<void> {
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'job-1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: { doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: job })) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    fixture = TestBed.createComponent(JobLogsViewComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  it('shows the job summary and one row per execution step', async () => {
    await open(JOB);
    const text = root().textContent ?? '';
    ['Switch', 'orders.pdf', 'SFTP', 'COMPLETED', 'worker-1', 'fetched rows', 'render failed'].forEach((t) => expect(text).toContain(t));
    expect(root().querySelectorAll('tbody tr').length).toBe(2);
  });

  it('renders no step rows for a job without steps and closes from the icon', async () => {
    await open({ ...JOB, executionSteps: [] });
    expect(root().querySelectorAll('tbody tr').length).toBe(0);
    root().querySelector<HTMLElement>('.close-icon')!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
