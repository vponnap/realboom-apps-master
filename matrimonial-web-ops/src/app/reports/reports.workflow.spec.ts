import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { OpsReport } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { Reports } from './reports';
import { REPORTS_PRIVILEGES, buildReportsColumns } from './reports.constants';

const REPORT = (extra: Partial<OpsReport> = {}) =>
  ({
    id: 'r1',
    reportedProfileId: 'p1',
    reporterProfileId: 'p2',
    reason: 'SPAM',
    notes: 'bad',
    status: 'PENDING',
    enforcementAction: null,
    createdAt: '2026-01-05T10:00:00',
    ...extra,
  }) as OpsReport;
const NS = 'matrimonyOps.reports.';

describe('Reports workflows', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let appDialog: { confirm: ReturnType<typeof vi.fn>; confirmWithSelection: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(): Reports {
    TestBed.configureTestingModule({
      declarations: [Reports],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(Reports);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [REPORT()], last: false, totalElements: 21 })),
      post: vi.fn().mockReturnValue(of({})),
    };
    appDialog = {
      confirm: vi.fn().mockReturnValue(of('why')),
      confirmWithSelection: vi.fn().mockReturnValue(of({ notes: 'proved', selected: 'WARNING' })),
    };
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the pending reports', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/reports', { status: 'PENDING', page: 0, size: 20 });
    expect(page.reports).toHaveLength(1);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(21);
  });

  it('shows a translated error when the load fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.errorMessage).toBe(`${NS}errors.load`);
    expect(page.loading).toBe(false);
  });

  it('switches tab (all removes the status filter), pages and resizes', () => {
    const page = create();
    page.setTab('pending');
    expect(api.get).toHaveBeenCalledTimes(1);
    page.page = 4;
    page.setTab('all');
    expect(api.get).toHaveBeenLastCalledWith('/ops/reports', { status: undefined, page: 0, size: 20 });
    page.goToPage(2);
    expect(api.get).toHaveBeenLastCalledWith('/ops/reports', { status: undefined, page: 2, size: 20 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/ops/reports', { status: undefined, page: 0, size: 50 });
  });

  it('dismisses with optional notes, toasts and reloads', () => {
    const page = create();
    page.dismiss(REPORT());
    expect(api.post).toHaveBeenCalledWith('/ops/reports/r1/dismiss', { notes: 'why' });
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.dismissed`);
    expect(api.get).toHaveBeenCalledTimes(2);
    expect(page.actingId).toBeNull();
  });

  it('dismisses without notes when none were typed', () => {
    appDialog.confirm.mockReturnValue(of(''));
    const page = create();
    page.dismiss(REPORT());
    expect(api.post).toHaveBeenCalledWith('/ops/reports/r1/dismiss', { notes: undefined });
  });

  it('does nothing when the dismiss dialog is cancelled, and toasts when it fails', () => {
    const page = create();
    appDialog.confirm.mockReturnValueOnce(of(null));
    page.dismiss(REPORT());
    expect(api.post).not.toHaveBeenCalled();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.dismiss(REPORT());
    expect(toast.error).toHaveBeenCalledWith(`${NS}toasts.dismissFailed`);
    expect(page.actingId).toBeNull();
  });

  it('takes action with the chosen enforcement and required notes', () => {
    const page = create();
    page.takeAction(REPORT());
    const dialog = appDialog.confirmWithSelection.mock.calls[0][0];
    expect(dialog.selectOptions.map((o: { value: string }) => o.value)).toEqual(['NONE', 'WARNING', 'SUSPEND_ACCOUNT']);
    expect(dialog).toMatchObject({ destructive: true, selectRequired: true, notesRequired: true });
    expect(api.post).toHaveBeenCalledWith('/ops/reports/r1/action', { notes: 'proved', enforcementAction: 'WARNING' });
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.actioned`);
  });

  it('does nothing when the action dialog is cancelled, and toasts when it fails', () => {
    const page = create();
    appDialog.confirmWithSelection.mockReturnValueOnce(of(null));
    page.takeAction(REPORT());
    expect(api.post).not.toHaveBeenCalled();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.takeAction(REPORT());
    expect(toast.error).toHaveBeenCalledWith(`${NS}toasts.actionFailed`);
    expect(page.actingId).toBeNull();
  });

  it('gates dismiss and action separately', () => {
    privileges.granted = new Set([REPORTS_PRIVILEGES.action]);
    const page = create();
    page.dismiss(REPORT());
    expect(appDialog.confirm).not.toHaveBeenCalled();
    page.takeAction(REPORT());
    expect(appDialog.confirmWithSelection).toHaveBeenCalled();
  });

  it('rebuilds columns and empty text on a language change', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { reports: { columns: { reason: 'Why' }, empty: 'No reports' } } });
    expect(page.columns[2].label).toBe('Why');
    expect(page.emptyMessage).toBe('No reports');
  });
});

describe('report columns', () => {
  const columns = buildReportsColumns((key) => `t:${key}`);
  const render = (index: number, report: OpsReport) => columns[index].render!(report);

  it('translates known reasons and statuses, and falls back to raw codes', () => {
    expect(render(2, REPORT())).toBe(`t:${NS}reasons.SPAM`);
    expect(render(2, REPORT({ reason: 'NEW_REASON' as never }))).toBe('NEW_REASON');
    expect(render(4, REPORT())).toBe(`t:${NS}statuses.PENDING`);
    expect(render(4, REPORT({ status: 'WEIRD' as never }))).toBe('WEIRD');
  });

  it('shows enforcement, blank for none or missing', () => {
    expect(render(5, REPORT())).toBe('—');
    expect(render(5, REPORT({ enforcementAction: 'NONE' }))).toBe('—');
    expect(render(5, REPORT({ enforcementAction: 'WARNING' }))).toBe(`t:${NS}enforcement.WARNING`);
    expect(render(5, REPORT({ enforcementAction: 'OTHER' as never }))).toBe('OTHER');
  });

  it('shows notes and date', () => {
    expect(render(3, REPORT())).toBe('bad');
    expect(render(3, REPORT({ notes: null as never }))).toBe('—');
    expect(render(6, REPORT())).toBe('Jan 5, 2026');
  });
});
