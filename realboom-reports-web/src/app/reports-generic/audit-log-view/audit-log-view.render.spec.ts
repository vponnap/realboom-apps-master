import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { refresh } from '../../../testing/render-harness';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { AuditLogViewComponent } from './audit-log-view.component';

const ENTRY = {
  id: 'a1', resource: '/api/v1/reports/x', ip: '10.0.0.7', loggedDateTime: '2025-01-02T03:04:05Z',
  requestBody: btoa('{"req":1}'), responseBody: btoa('{"resp":2}'),
  trace: { method: 'POST', principal: 'alice', status: 201, timeTaken: 42, requestHeaders: { accept: ['json'] }, responseHeaders: { 'content-type': ['application/json'] } },
};

describe('AuditLogViewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<AuditLogViewComponent>;
  let dialogRef: { close: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        { provide: RPT_DIALOG_DATA, useValue: { element: { id: 'a1' } } },
        { provide: RptDialogRef, useValue: dialogRef },
        { provide: PostService, useValue: { doPostInq: vi.fn(() => of({ success: true, message: 'ok', responseObject: structuredClone(ENTRY) })) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    });
    fixture = TestBed.createComponent(AuditLogViewComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  });

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  it('shows the request, the decoded bodies and the headers of the trace', () => {
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    ['/api/v1/reports/x', '10.0.0.7', 'POST', 'alice', '201', 'req', 'resp', 'accept', 'content-type'].forEach((t) => expect(text).toContain(t));
  });

  it('marks a successful status with the success style', () => {
    const badge = (fixture.nativeElement as HTMLElement).querySelector('.badge-status')!;
    expect(badge.classList.contains('success')).toBe(true);
    fixture.componentInstance.auditLogEntry.trace!.status = 500;
    fixture.componentRef.changeDetectorRef.detectChanges();
    expect(badge.classList.contains('error')).toBe(true);
  });

  it('closes from the icon', () => {
    (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.close-icon')!.click();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
