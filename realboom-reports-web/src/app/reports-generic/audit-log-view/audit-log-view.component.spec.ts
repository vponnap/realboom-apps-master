import { TestBed } from '@angular/core/testing';
import { RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { of, throwError } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';
import { AuditLogViewComponent } from './audit-log-view.component';
import { AUDIT_LOG_DATE_FORMAT } from './audit-log-view.constants';
import { APIPath } from '../../shared/api-enum';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';

describe('AuditLogViewComponent', () => {
  let post: { doPostInq: ReturnType<typeof vi.fn> };
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let dialogRef: { close: ReturnType<typeof vi.fn> };

  function create(data: unknown = { element: { id: 'abc' } }): AuditLogViewComponent {
    return TestBed.runInInjectionContext(
      () => new AuditLogViewComponent(data, dialogRef as unknown as RptDialogRef<AuditLogViewComponent>, post as unknown as PostService, toaster as unknown as ToastService),
    );
  }

  beforeEach(() => {
    post = { doPostInq: vi.fn() };
    toaster = { success: vi.fn(), error: vi.fn() };
    dialogRef = { close: vi.fn() };
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });

  it('loads the trace of the opened row and decodes its bodies', () => {
    post.doPostInq.mockReturnValue(
      of({
        success: true,
        message: 'ok',
        responseObject: {
          resource: '/api/x',
          requestBody: window.btoa('{"in":1}'),
          responseBody: window.btoa('{"out":2}'),
          trace: { requestHeaders: { a: '1' }, responseHeaders: { b: '2' } },
        },
      }),
    );
    const c = create();
    c.ngOnInit();
    expect(post.doPostInq).toHaveBeenCalledWith(APIPath.TRACELOGS_INQ, 'abc');
    expect(c.reqHeader).toBe('{"a":"1"}');
    expect(c.respHeader).toBe('{"b":"2"}');
    expect(c.auditLogEntry.requestBody).toBe('{"in":1}');
    expect(c.auditLogEntry.responseBody).toBe('{"out":2}');
    expect(toaster.success).toHaveBeenCalledWith('reports.auditLog.toasts.retrieve', 'ok');
    expect(c.isLoading).toBe(false);
  });

  it('leaves absent bodies empty', () => {
    post.doPostInq.mockReturnValue(of({ success: true, message: 'ok', responseObject: { trace: {} } }));
    const c = create();
    c.ngOnInit();
    expect(c.auditLogEntry.requestBody).toBeNull();
    expect(c.auditLogEntry.responseBody).toBeNull();
  });

  it('shows an error toast when the call fails', () => {
    post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'bad' })));
    const c = create();
    c.ngOnInit();
    expect(toaster.error).toHaveBeenCalledWith('reports.auditLog.toasts.apiFailed', 'bad');
    expect(c.isLoading).toBe(false);
  });

  it('shows the timestamp through the timezone-aware date pipe pattern', () => {
    expect(create().dateFormat).toBe(AUDIT_LOG_DATE_FORMAT);
    expect(AUDIT_LOG_DATE_FORMAT).toBe('dd-MM-yyyy hh:mm:ss a');
  });

  it('cancel closes the dialog', () => {
    create().cancel();
    expect(dialogRef.close).toHaveBeenCalled();
  });
});
