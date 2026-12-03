import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { createInContext } from '../../testing/component-test.helpers';
import { AuthService } from '../shared/services/auth-service';
import { NotificationService } from '../shared/services/notification-service';
import { AUDIT_EMPTY_FILTER, AUDIT_TABS } from './audit-events.constants';
import { AuditEvents } from './audit-events';
import { auditRowModel } from './audit-events.format';
import { AuditEvent, AuditPage } from './audit-events.models';
import { AuditEventsService } from './audit-events.service';

const ev = (id: number, over: Partial<AuditEvent> = {}): AuditEvent =>
  ({ id, eventType: 'ACCESS', occurredAt: `2026-01-0${id}T00:00:00Z`, outcome: 'SUCCESS', userId: 'user-abcdef', userType: 'STAFF', role: 'AUDITOR', method: 'GET', path: '/p', statusCode: 200, durationMs: 5, appChannel: 'WEB', ...over }) as AuditEvent;

const page = (content: AuditEvent[], total = content.length): AuditPage<AuditEvent> =>
  ({ content, totalElements: total, totalPages: 1, size: 20, number: 0, numberOfElements: content.length, first: true, last: true, empty: !content.length });

describe('AuditEvents screen', () => {
  const api = {
    defaultFilter: vi.fn(),
    getFacets: vi.fn(),
    search: vi.fn(),
    exportCsv: vi.fn(),
    classifyError: vi.fn(),
  };
  const auth = { canAccess: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const tz = { formatDateTime: vi.fn() };
  let c: AuditEvents;

  const build = () => {
    c = createInContext(AuditEvents);
    c.ngOnInit();
  };

  beforeEach(() => {
    api.defaultFilter.mockReset().mockImplementation(() => ({ ...AUDIT_EMPTY_FILTER, from: 'default' }));
    api.getFacets.mockReset().mockReturnValue(of({ eventTypes: [], roles: ['R'], features: [], screenKeys: [], outcomes: [], channels: [] }));
    api.search.mockReset().mockReturnValue(of(page([ev(1), ev(2, { outcome: 'FAILURE' }), ev(3, { outcome: 'DENIED' })], 141)));
    api.exportCsv.mockReset().mockReturnValue(of(new Blob(['x'])));
    api.classifyError.mockReset().mockReturnValue('failed');
    auth.canAccess.mockReset().mockImplementation((p: string) => p === 'view_payload_stub');
    notify.success.mockReset();
    notify.error.mockReset();
    tz.formatDateTime.mockReset().mockReturnValue('TIME');
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AuditEventsService, useValue: api },
        { provide: AuthService, useValue: auth },
        { provide: NotificationService, useValue: notify },
        { provide: RouTimezoneService, useValue: tz },
      ],
    });
  });

  afterEach(() => {
    c.ngOnDestroy();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('loads facets and the first page, newest first, with stat cards', () => {
    build();
    expect(c.facets?.roles).toEqual(['R']);
    expect(api.search).toHaveBeenCalledWith(expect.objectContaining({ from: 'default' }), null, 0, c.size);
    expect(c.events.map((e) => e.id)).toEqual([3, 2, 1]);
    expect(c.rows).toHaveLength(3);
    expect(c.total).toBe(141);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.totalPages).toBe(3);
    expect(c.outcomeCount('FAILURE')).toBe(1);
    expect(c.showOutcomeStats).toBe(true);
    expect(c.statCards.map((s) => s.value)).toEqual([141, 1, 1, 1]);
  });

  it('keeps working without facets', () => {
    api.getFacets.mockReturnValue(throwError(() => new Error('x')));
    build();
    expect(c.facets).toBeNull();
    expect(c.events).toHaveLength(3);
  });

  it('reports a failed load and recovers on the next one', () => {
    api.search.mockReturnValueOnce(throwError(() => new Error('x')));
    build();
    expect(c.hasError).toBe(true);
    expect(c.events).toEqual([]);
    expect(c.total).toBe(0);
    expect(c.loading).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminAuditEvents.messages.loadFailed');
    c.load();
    expect(c.hasError).toBe(false);
    expect(c.events).toHaveLength(3);
  });

  it('flips the sort direction over the loaded rows', () => {
    build();
    c.toggleSort();
    expect(c.sortDirection).toBe('asc');
    expect(c.events.map((e) => e.id)).toEqual([1, 2, 3]);
    expect(c.rows.map((r) => r.event.id)).toEqual([1, 2, 3]);
    c.toggleSort();
    expect(c.sortDirection).toBe('desc');
  });

  it('switches tabs: new columns, page one, selection cleared; same tab is a no-op', () => {
    build();
    api.search.mockClear();
    c.selectTab(AUDIT_TABS[0]);
    expect(api.search).not.toHaveBeenCalled();
    c.page = 2;
    c.selected = ev(1);
    const screenTab = AUDIT_TABS.find((t) => t.id === 'SCREEN_VIEW')!;
    c.selectTab(screenTab);
    expect(c.page).toBe(1);
    expect(c.selected).toBeNull();
    expect(c.columns.map((col) => col.key)).toEqual(['time', 'screenKey', 'user', 'channel']);
    expect(api.search).toHaveBeenCalledWith(expect.anything(), 'SCREEN_VIEW', 0, c.size);
    expect(c.showOutcomeStats).toBe(false);
    expect(c.statCards).toHaveLength(1);
    expect(c.trackTab(0, screenTab)).toBe('SCREEN_VIEW');
  });

  it('applies and resets filters, pages and page sizes', () => {
    build();
    api.search.mockClear();
    const filter = { ...AUDIT_EMPTY_FILTER, userId: 'u' };
    c.page = 3;
    c.onApply(filter);
    expect(c.filter).toBe(filter);
    expect(c.page).toBe(1);
    expect(api.search).toHaveBeenLastCalledWith(filter, null, 0, c.size);
    c.onReset();
    expect(c.filter.from).toBe('default');
    c.goToPage(0);
    c.goToPage(99);
    c.goToPage(1);
    expect(api.search).toHaveBeenCalledTimes(2);
    c.goToPage(2);
    expect(c.page).toBe(2);
    expect(api.search).toHaveBeenLastCalledWith(expect.anything(), null, 1, c.size);
    c.onPageSizeChange('50' as unknown as number);
    expect(c.size).toBe(50);
    expect(c.page).toBe(1);
  });

  it('cancels an in-flight load when a newer one starts', () => {
    build();
    const first = new Subject<AuditPage<AuditEvent>>();
    const second = new Subject<AuditPage<AuditEvent>>();
    api.search.mockReturnValueOnce(first).mockReturnValueOnce(second);
    c.load();
    c.load();
    first.next(page([ev(9)], 1));
    expect(c.events.map((e) => e.id)).not.toContain(9);
    second.next(page([ev(8)], 1));
    second.complete();
    expect(c.events.map((e) => e.id)).toEqual([8]);
  });

  it('opens an event, remembering focus and scroll, and closes back to the list', () => {
    vi.useFakeTimers();
    build();
    const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const button = document.createElement('button');
    document.body.appendChild(button);
    const focus = vi.spyOn(button, 'focus');
    button.focus();
    focus.mockClear();
    c.openRow(c.rows[0]);
    expect(c.selected).toBe(c.rows[0].event);
    expect(scrollTo).toHaveBeenCalledWith({ top: 0 });
    c.open(c.events[1]);
    expect(scrollTo).toHaveBeenCalledTimes(1);
    expect(c.selected).toBe(c.events[1]);
    c.close();
    expect(c.selected).toBeNull();
    vi.runAllTimers();
    expect(scrollTo).toHaveBeenCalledTimes(2);
    expect(focus).toHaveBeenCalledWith({ preventScroll: true });
    button.remove();
  });

  it('opens with no focused element and closes without a return target', () => {
    vi.useFakeTimers();
    build();
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    vi.spyOn(document, 'activeElement', 'get').mockReturnValue(null);
    c.open(c.events[0]);
    c.close();
    vi.runAllTimers();
    expect(c.selected).toBeNull();
  });

  it('shows the related chain on the all tab with the correlation id and no date range', () => {
    build();
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    c.selectTab(AUDIT_TABS[2]);
    c.selected = ev(1);
    api.search.mockClear();
    c.showRelated('corr-9');
    expect(c.activeTab.id).toBe('ALL');
    expect(c.filter.correlationId).toBe('corr-9');
    expect(c.filter.from).toBe('');
    expect(c.selected).toBeNull();
    expect(api.search).toHaveBeenCalledTimes(1);
  });

  it('exports CSV with the right file name and notifies', () => {
    build();
    const create = vi.spyOn(window.URL, 'createObjectURL').mockReturnValue('blob:x');
    const revoke = vi.spyOn(window.URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const names: string[] = [];
    const append = vi.spyOn(document.body, 'appendChild').mockImplementation(((node: Node) => {
      names.push((node as HTMLAnchorElement).download);
      return node;
    }) as typeof document.body.appendChild);
    c.exportCsv(false);
    c.exportCsv(true);
    expect(names[0]).toMatch(/^audit-events-\d{4}-\d{2}-\d{2}\.csv$/);
    expect(names[1]).toMatch(/^audit-events-payloads-/);
    expect(api.exportCsv).toHaveBeenCalledWith(c.filter, null, true);
    expect(create).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalled();
    expect(click).toHaveBeenCalledTimes(2);
    expect(notify.success).toHaveBeenCalledWith('adminAuditEvents.messages.exportDownloaded');
    expect(c.exporting).toBe(false);
    append.mockRestore();
  });

  it('ignores a second export while one runs and reports forbidden or failed exports', () => {
    build();
    const pending = new Subject<Blob>();
    api.exportCsv.mockReturnValue(pending);
    c.exportCsv(false);
    expect(c.exporting).toBe(true);
    c.exportCsv(false);
    expect(api.exportCsv).toHaveBeenCalledTimes(1);
    api.classifyError.mockReturnValue('forbidden');
    pending.error(new Error('403'));
    expect(notify.error).toHaveBeenCalledWith('adminAuditEvents.messages.exportForbidden');
    expect(c.exporting).toBe(false);
    api.classifyError.mockReturnValue('failed');
    api.exportCsv.mockReturnValue(throwError(() => new Error('x')));
    c.exportCsv(false);
    expect(notify.error).toHaveBeenLastCalledWith('adminAuditEvents.messages.exportFailed');
  });

  it('reads the payload privileges from the auth service', () => {
    build();
    expect(auth.canAccess).toHaveBeenCalledTimes(2);
    expect(c.canViewPayload).toBe(false);
    expect(c.canExportPayloads).toBe(false);
  });

  it('renders every column type of every tab as text', () => {
    build();
    const rich = ev(5, { details: { templateCode: 'OTP' }, userType: 'CUSTOMER', userId: 'cust-12345' });
    const bare = ev(6, { outcome: null, userId: null, userType: null, role: null, appChannel: null, sourceService: null, durationMs: null, path: null, statusCode: null, method: null, details: {} });
    const render = (tabId: string, key: string, e: AuditEvent): string => {
      c.selectTab(AUDIT_TABS.find((t) => t.id === tabId)!);
      return c.columns.find((x) => x.key === key)!.render!(auditRowModel(e));
    };
    const none = 'adminShared.fields.none';

    expect(render('ALL', 'time', rich)).toBe('TIME');
    expect(render('ALL', 'eventType', rich)).toBe('adminAuditEvents.eventTypes.ACCESS');
    expect(render('ALL', 'summary', rich)).toBe('GET /p');
    expect(render('ALL', 'actor', rich)).toBe('adminAuditEvents.userTypes.CUSTOMER · cust-123');
    expect(render('ALL', 'result', rich)).toBe('adminAuditEvents.outcomes.SUCCESS · 200');
    expect(render('ALL', 'source', rich)).toBe('adminAuditEvents.channels.WEB');
    expect(render('ALL', 'source', bare)).toBe(none);
    expect(render('ALL', 'result', bare)).toBe(none);
    expect(render('ALL', 'summary', bare)).toBe(none);
    expect(render('ALL', 'actor', bare)).toBe('adminAuditEvents.userTypes.SYSTEM');

    expect(render('ACCESS', 'method', rich)).toBe('GET');
    expect(render('ACCESS', 'path', bare)).toBe(none);
    expect(render('ACCESS', 'outcome', rich)).toBe('adminAuditEvents.outcomes.SUCCESS');
    expect(render('ACCESS', 'outcome', bare)).toBe(none);
    expect(render('ACCESS', 'duration', rich)).toBe('5 adminAuditEvents.common.ms');
    expect(render('ACCESS', 'duration', bare)).toBe(none);
    expect(render('ACCESS', 'user', rich)).toBe('cust-123 · adminAuditEvents.userTypes.CUSTOMER');
    expect(render('ACCESS', 'user', bare)).toBe('adminAuditEvents.userTypes.SYSTEM');
    expect(render('COMMUNICATION', 'template', rich)).toBe('OTP');
  });
});
