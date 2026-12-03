import { HttpErrorResponse } from '@angular/common/http';
import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { AuditEvent } from '../audit-events/audit-events.models';
import { AuditEventsService } from '../audit-events/audit-events.service';
import { NotificationService } from '../shared/services/notification-service';
import { UserNamesService } from '../shared/services/user-names.service';
import { Audit } from './audit';
import { AUDIT_TABS } from './audit.constants';
import { AuditLog } from './audit.models';

const EMPTY_FILTER = { userId: '', role: '', feature: '', screenKey: '', outcome: '', channel: '', method: '', path: '', correlationId: '', from: '', to: '' };

const event = (id: number, over: Partial<AuditEvent> = {}): AuditEvent =>
  ({ id, eventType: 'ACCESS', occurredAt: '2026-01-01T00:00:00Z', outcome: 'SUCCESS', userId: `user-${id}-abcdefgh`, userType: 'STAFF', method: 'GET', path: '/x', feature: 'users', ...over }) as AuditEvent;

describe('Audit screen', () => {
  const events = {
    defaultFilter: vi.fn(),
    toLocalInput: vi.fn(),
    search: vi.fn(),
    getPayload: vi.fn(),
    exportCsv: vi.fn(),
  };
  const notify = { success: vi.fn(), error: vi.fn() };
  const names = { resolve: vi.fn() };
  const tz = { formatLocale: vi.fn() };
  let query: Record<string, string>;
  let fixture: ComponentFixture<Audit>;
  let c: Audit;

  const totals: Record<string, number> = { all: 10, success: 8, failure: 2 };

  beforeEach(async () => {
    query = {};
    events.defaultFilter.mockReset().mockReturnValue({ ...EMPTY_FILTER, from: 'default-from' });
    events.toLocalInput.mockReset().mockReturnValue('today-input');
    events.search.mockReset().mockImplementation((f: { outcome: string }, _t: unknown, _p: number, size: number) =>
      of({ content: size === 1 ? [] : [event(1), event(2, { eventType: 'DOMAIN' })], totalElements: f.outcome ? totals[f.outcome.toLowerCase()] : totals['all'] }),
    );
    events.getPayload.mockReset().mockReturnValue(of({ requestHeaders: { a: '1' }, requestBody: '{"k":1}' }));
    events.exportCsv.mockReset().mockReturnValue(of(new Blob(['a,b'])));
    notify.success.mockReset();
    notify.error.mockReset();
    names.resolve.mockReset().mockImplementation((ids: string[]) =>
      of(new Map(ids.filter(Boolean).slice(0, 1).map((id) => [id, { id, displayName: 'Dana', userName: 'dana', email: 'd@x.com' }]))),
    );
    tz.formatLocale.mockReset().mockReturnValue('FORMATTED');
    await TestBed.configureTestingModule({
      declarations: [Audit],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: AuditEventsService, useValue: events },
        { provide: NotificationService, useValue: notify },
        { provide: UserNamesService, useValue: names },
        { provide: RouTimezoneService, useValue: tz },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: (k: string) => query[k] ?? null } } } },
        { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub([]) },
      ],
    }).compileComponents();
  });

  const init = () => {
    fixture = TestBed.createComponent(Audit);
    c = fixture.componentInstance;
    c.ngOnInit();
  };

  it('loads logs and stats, mapping events and resolving actor names', () => {
    init();
    expect(c.logs).toHaveLength(2);
    expect(c.total).toBe(10);
    expect(c.logs[0].adminUserName).toBe('Dana');
    expect(c.logs[1].adminUserName).toBeNull();
    expect(c.auditStats).toEqual({ totalLogs: 10, todayCount: 10, successCount: 8, failureCount: 2, successRate: 80 });
    expect(c.statCards.map((s) => s.value)).toEqual([10, 10, '80%', 2]);
    expect(c.statsLoading).toBe(false);
    expect(c.isLoading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(events.search).toHaveBeenCalledWith(expect.objectContaining({ from: '', to: '', userId: '', feature: '' }), null, 0, 20);
  });

  it('computes a zero success rate for an empty trail', () => {
    events.search.mockReturnValue(of({ content: [], totalElements: 0 }));
    init();
    expect(c.auditStats!.successRate).toBe(0);
    expect(c.logs).toEqual([]);
  });

  it('tolerates a page without content and a failing stats query', () => {
    events.search.mockImplementation((_f: unknown, _t: unknown, _p: number, size: number) =>
      size === 1 ? throwError(() => new Error('x')) : of({}),
    );
    init();
    expect(c.logs).toEqual([]);
    expect(c.total).toBe(0);
    expect(c.auditStats).toBeNull();
    expect(c.statsLoading).toBe(false);
  });

  it('reports a failed list load', () => {
    events.search.mockImplementation((_f: unknown, _t: unknown, _p: number, size: number) =>
      size === 1 ? of({ content: [], totalElements: 0 }) : throwError(() => new Error('x')),
    );
    init();
    expect(c.hasError).toBe(true);
    expect(c.logs).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('adminAudit.messages.loadFailed');
  });

  it('opens the tab and outcome filter from query parameters', () => {
    query = { tab: 'DOCUMENTS', outcome: 'failure' };
    init();
    expect(c.activeTab.id).toBe('DOCUMENTS');
    expect(c.outcomeFilter).toBe('FAILURE');
    expect(events.search).toHaveBeenCalledWith(expect.objectContaining({ feature: 'dms', outcome: 'FAILURE' }), 'DOMAIN', 0, 20);
    c.clearOutcomeFilter();
    expect(c.outcomeFilter).toBe('');
  });

  it('ignores unknown tabs and outcomes', () => {
    query = { tab: 'NOPE', outcome: 'weird' };
    init();
    expect(c.activeTab).toBe(AUDIT_TABS[0]);
    expect(c.outcomeFilter).toBe('');
  });

  it('switches tabs only when the tab differs', () => {
    init();
    events.search.mockClear();
    c.selectTab(AUDIT_TABS[0]);
    expect(events.search).not.toHaveBeenCalled();
    c.selectedLog = c.logs[0];
    c.page = 3;
    c.selectTab(AUDIT_TABS[2]);
    expect(c.activeTab.id).toBe('ACCESS');
    expect(c.selectedLog).toBeNull();
    expect(c.page).toBe(1);
    expect(events.search).toHaveBeenCalledWith(expect.anything(), 'ACCESS', 0, 20);
  });

  it('turns the form into a query filter', () => {
    init();
    c.filterForm.patchValue({ from_date: '2026-01-01', to_date: '2026-01-31', action: 'create', actor: ' u1 ' });
    c.applyFilters();
    expect(events.search).toHaveBeenLastCalledWith(
      expect.objectContaining({ from: '2026-01-01T00:00', to: '2026-01-31T23:59', userId: 'u1', method: 'POST', path: '' }),
      null, 0, 20,
    );
    c.filterForm.patchValue({ action: 'login' });
    c.applyFilters();
    expect(events.search).toHaveBeenLastCalledWith(expect.objectContaining({ method: '', path: 'login' }), null, 0, 20);
  });

  it('clears filters', () => {
    query = { outcome: 'denied' };
    init();
    c.filterForm.patchValue({ actor: 'x' });
    c.clearFilters();
    expect(c.filterForm.value.actor).toBe('');
    expect(c.outcomeFilter).toBe('');
    expect(c.page).toBe(1);
  });

  it('pages, resizes and refreshes', () => {
    init();
    events.search.mockClear();
    c.onPage(2);
    expect(events.search).toHaveBeenLastCalledWith(expect.anything(), null, 1, 20);
    c.onPageSize(50);
    expect(events.search).toHaveBeenLastCalledWith(expect.anything(), null, 0, 50);
    events.search.mockClear();
    c.refresh();
    expect(events.search).toHaveBeenCalledTimes(5);
  });

  it('exports the screen rows as JSON and the trail as CSV', () => {
    const create = vi.spyOn(window.URL, 'createObjectURL').mockReturnValue('blob:x');
    const revoke = vi.spyOn(window.URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    // All spec files share one window: if another spec left these spies in place, spyOn hands back that same spy with its old
    // calls, so start the counts from zero (the order the files run in differs between machines).
    create.mockClear();
    revoke.mockClear();
    click.mockClear();
    try {
      init();
      c.exportData('json');
      expect(create).toHaveBeenCalledTimes(1);
      expect(notify.success).toHaveBeenCalledWith('adminAudit.messages.exportDownloaded');
      expect(c.isExporting).toBe(false);
      c.exportData('csv');
      expect(events.exportCsv).toHaveBeenCalledWith(expect.anything(), null, false);
      expect(click).toHaveBeenCalledTimes(2);
      expect(revoke).toHaveBeenCalledTimes(2);
      c.isExporting = true;
      c.exportData('csv');
      expect(events.exportCsv).toHaveBeenCalledTimes(1);
      c.isExporting = false;
      events.exportCsv.mockReturnValue(throwError(() => new Error('x')));
      c.exportData('csv');
      expect(notify.error).toHaveBeenCalledWith('adminAudit.messages.exportFailed');
      expect(c.isExporting).toBe(false);
    } finally {
      create.mockRestore();
      revoke.mockRestore();
      click.mockRestore();
    }
  });

  it('opens an access event and loads its payload', () => {
    init();
    const row = c.logs[0];
    c.viewLog(row);
    expect(events.getPayload).toHaveBeenCalledWith(1);
    expect(c.selectedLog!.payloadState).toBe('loaded');
    expect(c.selectedLog!.requestBody).toBe('{"k":1}');
    c.closeDetail();
    expect(c.selectedLog).toBeNull();
  });

  it('skips the payload for non-access events or non-numeric ids and resolves names for the selection', () => {
    init();
    events.getPayload.mockClear();
    c.viewLog({ ...c.logs[1], adminUserName: 'x' });
    expect(events.getPayload).not.toHaveBeenCalled();
    c.viewLog({ ...c.logs[0], id: 'abc', adminUserName: null });
    expect(events.getPayload).not.toHaveBeenCalled();
    expect(c.selectedLog!.adminUserName).toBe('Dana');
  });

  it('maps payload failures to a state and ignores a selection that changed', () => {
    init();
    events.getPayload.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    c.viewLog(c.logs[0]);
    expect(c.selectedLog!.payloadState).toBe('forbidden');
    events.getPayload.mockReturnValue(throwError(() => new Error('x')));
    c.viewLog(c.logs[0]);
    expect(c.selectedLog!.payloadState).toBe('error');
    const other = c.logs[1];
    events.getPayload.mockImplementation(() => {
      c.selectedLog = other;
      return throwError(() => new HttpErrorResponse({ status: 404 }));
    });
    c.viewLog(c.logs[0]);
    expect(c.selectedLog).toBe(other);
    events.getPayload.mockImplementation(() => {
      c.selectedLog = other;
      return of({});
    });
    c.viewLog(c.logs[0]);
    expect(c.selectedLog).toBe(other);
  });

  it('renders each table column', () => {
    init();
    const col = Object.fromEntries(c.columns.map((x) => [x.key, x]));
    const log = { ...c.logs[0], httpMethod: 'GET', endpoint: '/x', resourceId: 'abcdefghijklmnop' } as AuditLog;
    expect(col['timestamp'].render!(log)).toBe('FORMATTED');
    expect(col['actor'].render!(log)).toBe('Dana · d@x.com');
    expect(col['role'].render!({ ...log, adminRole: 'STAFF_ADMIN' })).toBe('STAFF ADMIN');
    expect(col['role'].render!({ ...log, adminRole: null, role: null })).toBe('adminShared.fields.none');
    expect(col['action'].render!(log)).toBe(log.action);
    expect(col['endpoint'].render!(log)).toBe('GET /x');
    expect(col['endpoint'].render!({ ...log, httpMethod: null, endpoint: null })).toBe('adminShared.fields.none');
    expect(col['resource'].render!(log)).toBe('users #ijklmnop');
    expect(col['resource'].render!({ ...log, resourceType: null, resource_type: null, resourceId: null, resource_id: null })).toBe('adminShared.fields.none');
    expect(col['result'].render!(log)).toBe('adminAudit.result.success');
  });

  it('builds the detail key/value groups', () => {
    init();
    const log = { ...c.logs[0], durationMs: 12, details: { channel: 'sms', someCustom_key: 5 } as unknown as Record<string, string> };
    expect(c.actorItems(log).map((i) => i.value)).toContain(log.adminUserId);
    expect(c.actionItems(log).find((i) => i.copyable)!.value).toBe('1');
    expect(c.sourceItems(log).find((i) => i.mono && i.value === '12 ms')).toBeDefined();
    expect(c.sourceItems({ ...log, durationMs: null }).some((i) => i.value === null)).toBe(true);
    expect(c.detailItems(log)).toEqual([
      { label: 'adminAudit.detailKeys.channel', value: 'sms', mono: true },
      { label: 'Some custom key', value: '5', mono: true },
    ]);
    expect(c.detailRows({ ...log, details: null })).toEqual([]);
    expect(c.headerItems({ b: '2', a: '1' })).toEqual([{ label: 'a', value: '1', mono: true }, { label: 'b', value: '2', mono: true }]);
    expect(c.headerItems(null)).toEqual([]);
    expect(c.headerList(undefined)).toEqual([]);
  });

  it('falls back to snake_case fields in the detail groups', () => {
    init();
    const legacy = { log_id: 'L1', admin_user_id: 'legacy-user-id-1234', role: 'R', resource_type: 'T', resource_id: 'RID', ip_address: '1.1.1.1', action: 'a', timestamp: 't', success: false } as AuditLog;
    expect(c.actorItems(legacy).find((i) => i.copyable)!.value).toBe('legacy-user-id-1234');
    expect(c.actionItems(legacy).filter((i) => i.copyable).pop()!.value).toBe('L1');
    expect(c.displayRole(legacy)).toBe('R');
    expect(c.displayResourceType(legacy)).toBe('T');
    expect(c.displayResourceId(legacy)).toBe('RID');
    expect(c.displayIp(legacy)).toBe('1.1.1.1');
    expect(c.displayResult(legacy)).toBe('failed');
    expect(c.displayResult({ ...legacy, success: undefined })).toBe('success');
    expect(c.displayResult({ ...legacy, result: 'denied' })).toBe('denied');
  });

  it('formats text helpers', () => {
    init();
    expect(c.formatPayload(null)).toBe('—');
    expect(c.formatPayload({ a: 1 })).toBe('{\n  "a": 1\n}');
    expect(c.bodyText('')).toBe('—');
    expect(c.bodyText('{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(c.formatRole(null)).toBe('');
    expect(c.formatResourceId(null)).toBe('');
    expect(c.formatResourceId('short')).toBe('short');
    expect(c.formatResourceId('c4317e09-5a1b-4c3d-9e2f-0a1b2c3d4e5f')).toBe('#' + 'c4317e09-5a1b-4c3d-9e2f-0a1b2c3d4e5f'.slice(-8));
    expect(c.formatResourceId('admin.finance')).toBe('admin.finance');
    expect(c.formatResourceId('access_management.franchise_admin_members')).toBe('access_management.franchise_admin_members');
    expect(c.resultTone('success')).toBe('success');
    expect(c.resultTone('true')).toBe('success');
    expect(c.resultTone('failed')).toBe('danger');
    expect(c.getResultLabel('failure')).toBe('adminAudit.result.failed');
    expect(c.getResultLabel('denied')).toBe('denied');
  });

  it('names actors: name, email, short id, system; and the sub line', () => {
    init();
    const base = { log_id: '1', action: 'a', timestamp: 't', admin_user_id: null, role: null, resource_type: null, resource_id: null, ip_address: null } as AuditLog;
    expect(c.displayActor({ ...base, adminUserName: 'N' })).toBe('N');
    expect(c.displayActor({ ...base, adminUserEmail: 'e@x' })).toBe('e@x');
    expect(c.displayActor({ ...base, adminUserId: 'abcdefghijkl' })).toBe('#efghijkl');
    expect(c.displayActor({ ...base, admin_user_id: 'zyxwvutsrq' })).toBe('#xwvutsrq');
    expect(c.displayActor(base)).toBe('adminAudit.table.system');
    expect(c.displayActorSub({ ...base, adminUserName: 'N', adminUserEmail: 'e@x' })).toBe('e@x');
    expect(c.displayActorSub({ ...base, adminUserName: 'N', adminUserId: 'abcdefghijkl' })).toBe('#efghijkl');
    expect(c.displayActorSub({ ...base, adminUserName: 'N' })).toBeNull();
    expect(c.displayActorSub({ ...base, sourceService: 'svc' })).toBe('svc');
    expect(c.displayActorSub({ ...base, sourceService: 'svc', adminUserId: 'u' })).toBeNull();
    expect(c.displayActorSub(base)).toBeNull();
  });
});
