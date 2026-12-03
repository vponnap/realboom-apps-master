import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { RptDialogService } from '../dialog/rpt-dialog.service';
import { HttpClient } from '@angular/common/http';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogService, RouTimezoneService } from 'rou-shared-lib';
import { BehaviorSubject, of } from 'rxjs';

import { LoaderService } from '../service/loader.service';
import { NotificationService } from '../service/notification.service';
import { PostService } from '../service/post.service';
import { TableSearchviewService } from '../service/table-searchview.service';
import { ToastService } from '../service/toast.service';
import { CommonTableComponent } from './common-table.component';

describe('CommonTableComponent', () => {
  const doPostGetAll = vi.fn();
  const doPostGetAllWithSearch = vi.fn();
  const doPostInq = vi.fn();
  const confirm = vi.fn();
  const toaster = { success: vi.fn(), error: vi.fn() };
  const open = vi.fn();

  function create(routeData: Record<string, unknown>, params: Record<string, string> = {}): CommonTableComponent {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: RouAppDialogService, useValue: { confirm } },
        { provide: RouTimezoneService, useValue: { formatDateTime: (v: unknown, f: string) => `${String(v)}|${f}` } },
      ],
    });
    return TestBed.runInInjectionContext(
      () =>
        new CommonTableComponent(
          new TableSearchviewService(),
          { params: new BehaviorSubject(params), snapshot: { data: routeData } } as unknown as ActivatedRoute,
          { doPostGetAll, doPostGetAllWithSearch, doPostInq, getBaseUrl: () => '' } as unknown as PostService,
          { navigate: vi.fn() } as unknown as Router,
          { open } as unknown as RptDialogService,
          {} as HttpClient,
          toaster as unknown as ToastService,
          new LoaderService(),
          {} as NotificationService,
        ),
    );
  }

  beforeEach(() => {
    vi.resetAllMocks();
    doPostGetAll.mockReturnValue(of({ success: true, responseObject: { content: [{ id: 'a' }, { id: 'b' }], totalElements: 25 } }));
    doPostGetAllWithSearch.mockReturnValue(of({ success: true, responseObject: { records: [{ id: 'z' }], total: 1 } }));
  });

  it('reads the list name from the route data when there is no id param, and loads the first page', () => {
    const c = create({ tableId: 'REPORTS' });
    expect(c.tableID).toBe('REPORTS');
    expect(doPostGetAll).toHaveBeenCalledWith('@search/report', 0, 10);
    expect(c.rows).toHaveLength(2);
    expect(c.totalElements).toBe(25);
    expect(c.privileges?.download).toBe('REPORTS_GENERATED_DOWNLOAD_CREATE');
  });

  it('an id route param wins over the route data', () => {
    const c = create({ tableId: 'REPORTS' }, { id: 'AUDITLOG' });
    expect(c.tableID).toBe('AUDITLOG');
  });

  it('builds translated columns without the action column and formats date columns through the timezone service', () => {
    const c = create({ tableId: 'AUDITLOG' });
    expect(c.columns.map((col) => col.key)).toEqual(['timestamp', 'resource', 'userId', 'statusCode', 'isSuccess']);
    const timestamp = c.columns[0].render?.({ timestamp: '2026-01-02T03:04:05Z' });
    expect(timestamp).toBe('2026-01-02T03:04:05Z|dd/MM/yyyy hh:mm a');
    expect(c.columns[0].render?.({ timestamp: '' })).toBe('-');
    expect(c.columns[1].render).toBeUndefined();
    expect(c.columns.every((col) => col.sortable && col.tooltip)).toBe(true);
  });

  it('computes the footer range and goes to a page through the 1-based current page', () => {
    const c = create({ tableId: 'REPORTS' });
    expect(c.totalPages).toBe(3);
    expect(c.hasMore).toBe(true);
    c.onFooterPage(1);
    expect(c.currentPage).toBe(2);
    expect(doPostGetAll).toHaveBeenLastCalledWith('@search/report', 1, 10);
    c.onFooterPage(7);
    expect(c.currentPage).toBe(2);
  });

  it('builds the search body from the filters (mapped fields only, dates as yyyy-MM-dd) and shows the records', () => {
    const c = create({ tableId: 'REPORTS' });
    c.filters = Object.assign(c.filters, { productName: 'P1', fileName: '', fileGeneratedDate: new Date(2026, 0, 5), unknownField: 'x' });
    c.search();
    const [path, page, size, body] = doPostGetAllWithSearch.mock.calls[0];
    expect(path).toBe('@search/report');
    expect([page, size]).toEqual([0, 10]);
    expect(body.requestObject.group.group[0].group).toEqual([
      { field: 'productName', operator: 'EQUAL', value: 'P1' },
      { field: 'fileGeneratedDate', operator: 'EQUAL', value: '2026-01-05' },
    ]);
    expect(body.searchAfter).toBeNull();
    expect(c.isSearchActive).toBe(true);
    expect(c.rows).toEqual([{ id: 'z' }]);
    expect(c.totalElements).toBe(1);
  });

  it('converts d/m/y strings and rejects other values in convertDateToYMD', () => {
    const c = create({ tableId: 'REPORTS' });
    expect(c.convertDateToYMD('05/01/2026')).toBe('2026-01-05');
    // A native date input value is sent as it is (no UTC shift).
    expect(c.convertDateToYMD('2026-01-05')).toBe('2026-01-05');
    expect(c.convertDateToYMD('')).toBe('');
    expect(c.convertDateToYMD(42)).toBe('');
    expect(c.convertDateToYMD('not a date')).toBe('');
  });

  it('delete asks for confirmation, deletes only when confirmed and removes the row', () => {
    confirm.mockReturnValue(of(false));
    const c = create({ tableId: 'SYSTEM_CONFIGURATION' });
    c.deleteRecord({ id: 'a' }, 0);
    expect(doPostInq).not.toHaveBeenCalled();
    confirm.mockReturnValue(of(true));
    doPostInq.mockReturnValue(of({ message: 'ok' }));
    const row = c.rows[0];
    c.deleteRecord(row, 0);
    expect(doPostInq).toHaveBeenCalledWith('/system-configuration/delete', 'a');
    expect(c.rows.map((r) => r.id)).toEqual(['b']);
    expect(c.totalElements).toBe(24);
  });

  it('clearing the search reloads the first page and leaves search mode', () => {
    const c = create({ tableId: 'REPORTS' });
    c.search();
    c.clearSearch();
    expect(c.isSearchActive).toBe(false);
    expect(c.currentPage).toBe(1);
    expect(doPostGetAll).toHaveBeenLastCalledWith('@search/report', 0, 10);
  });
});
