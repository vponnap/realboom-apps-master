import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { vi } from 'vitest';
import { PageView } from '../shared/models/api-envelopes.models';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { CUSTOMER_SEARCH_DEBOUNCE_MS } from './customers.constants';
import { AdminCustomer } from './customers.models';
import { CustomersService } from './customers.service';
import { Customers } from './customers';

function customer(id: string, status: string, over: Partial<AdminCustomer> = {}): AdminCustomer {
  return {
    id, name: `Customer ${id}`, phoneNumber: '9000000000', email: null, city: 'Mumbai', status,
    suspendedUntil: null, suspensionReason: null, suspendedBy: null, createdAt: '2026-01-01T00:00:00Z', updatedAt: null, ...over,
  };
}

function view(items: AdminCustomer[]): PageView<AdminCustomer> {
  return { items, total: items.length, page: 1, pageSize: 20, totalPages: 1 };
}

describe('Customers', () => {
  let service: { list: ReturnType<typeof vi.fn>; block: ReturnType<typeof vi.fn>; unblock: ReturnType<typeof vi.fn>; stats: ReturnType<typeof vi.fn> };
  let canSeeStats: boolean;
  let errors: { messageFor: ReturnType<typeof vi.fn>; notify: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };
  let tz: { formatDateTime: ReturnType<typeof vi.fn>; formatLocale: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    tz = { formatDateTime: vi.fn((v: string) => `d:${v}`), formatLocale: vi.fn((v: string) => `l:${v}`) };
    vi.useFakeTimers();
    service = { list: vi.fn(() => of(view([customer('c1', 'ACTIVE'), customer('c2', 'SUSPENDED')]))), block: vi.fn(), unblock: vi.fn(), stats: vi.fn(() => of({ total: 10, active: 7, suspended: 2, banned: 1 })) };
    canSeeStats = false;
    errors = { messageFor: vi.fn(() => 'load failed'), notify: vi.fn() };
    notifier = { success: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: CustomersService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: { can: (code: string) => canSeeStats && code === 'CUSTOMER_ADMIN_STATS' } },
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  function create(): Customers {
    const c = TestBed.runInInjectionContext(() => new Customers());
    c.ngOnInit();
    return c;
  }

  it('loads the first page with no filters', () => {
    const c = create();

    expect(service.list).toHaveBeenCalledWith(1, 20, '', '');
    expect(c.rows).toHaveLength(2);
    c.ngOnDestroy();
  });

  it('shows a load failure', () => {
    service.list.mockReturnValue(throwError(() => new Error('down')));

    const c = create();

    expect(c.errorMessage).toBe('load failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('searches after the user stops typing, back on page one, and not on every key', () => {
    const c = create();
    c.page = 4;
    service.list.mockClear();

    // the template two-way binds `search` and then reports each change
    c.search = 'as';
    c.onSearchInput('as');
    c.search = 'asha';
    c.onSearchInput('asha');
    expect(service.list).not.toHaveBeenCalled();
    vi.advanceTimersByTime(CUSTOMER_SEARCH_DEBOUNCE_MS);

    expect(service.list).toHaveBeenCalledTimes(1);
    expect(service.list).toHaveBeenCalledWith(1, 20, 'asha', '');
    c.ngOnDestroy();
  });

  it('offers block only for an active customer and unblock only for a suspended one', () => {
    const c = create();

    expect(c.canBlock(customer('a', 'ACTIVE'))).toBe(true);
    expect(c.canBlock(customer('b', 'SUSPENDED'))).toBe(false);
    expect(c.canBlock(customer('c', 'BANNED'))).toBe(false);
    expect(c.canUnblock(customer('b', 'SUSPENDED'))).toBe(true);
    expect(c.canUnblock(customer('a', 'ACTIVE'))).toBe(false);
    expect(c.canUnblock(customer('c', 'BANNED'))).toBe(false);
    c.ngOnDestroy();
  });

  it('does nothing when confirmed without a reason, a customer or an action', () => {
    const c = create();

    c.confirm('');
    c.open(customer('c1', 'ACTIVE'));
    c.confirm('spam');
    c.ask('block');
    c.confirm('');

    expect(service.block).not.toHaveBeenCalled();
    expect(service.unblock).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('blocks with the reason, updates the row and the drawer, and tells the user', () => {
    const blocked = customer('c1', 'SUSPENDED', { suspensionReason: 'fraud' });
    service.block.mockReturnValue(of(blocked));
    const c = create();
    c.open(c.rows[0]);
    c.ask('block');

    c.confirm('fraud');

    expect(service.block).toHaveBeenCalledWith('c1', { reason: 'fraud' });
    expect(c.rows[0]).toEqual(blocked);
    expect(c.selected).toEqual(blocked);
    expect(c.pending).toBeNull();
    expect(c.saving).toBe(false);
    expect(notifier.success).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('unblocks with the reason', () => {
    service.unblock.mockReturnValue(of(customer('c2', 'ACTIVE')));
    const c = create();
    c.open(c.rows[1]);
    c.ask('unblock');

    c.confirm('verified');

    expect(service.unblock).toHaveBeenCalledWith('c2', { reason: 'verified' });
    expect(c.rows[1].status).toBe('ACTIVE');
    c.ngOnDestroy();
  });

  it('keeps the row and the confirmation open when the server refuses', () => {
    service.block.mockReturnValue(throwError(() => new Error('403')));
    const c = create();
    c.open(c.rows[0]);
    c.ask('block');

    c.confirm('fraud');

    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(c.rows[0].status).toBe('ACTIVE');
    expect(c.pending).toBe('block');
    expect(c.saving).toBe(false);
    c.ngOnDestroy();
  });

  it('cannot be closed while a block is being saved', () => {
    const c = create();
    c.open(c.rows[0]);
    c.saving = true;

    c.close();

    expect(c.selected).not.toBeNull();
    c.saving = false;
    c.close();
    expect(c.selected).toBeNull();
    c.ngOnDestroy();
  });

  it('does not ask for the counts when the user lacks the stats privilege', () => {
    const c = create();

    expect(service.stats).not.toHaveBeenCalled();
    expect(c.stats).toBeNull();
    c.ngOnDestroy();
  });

  it('shows the counts when allowed, and keeps the list working if they fail', () => {
    canSeeStats = true;
    const c = create();
    expect(c.stats).toEqual({ total: 10, active: 7, suspended: 2, banned: 1 });

    service.stats.mockReturnValue(throwError(() => new Error('down')));
    c.ngOnDestroy();
    const d = create();
    expect(d.stats).toBeNull();
    expect(d.rows).toHaveLength(2);
    d.ngOnDestroy();
  });

  it('refreshes the counts after a block', () => {
    canSeeStats = true;
    service.block.mockReturnValue(of(customer('c1', 'SUSPENDED')));
    const c = create();
    c.open(c.rows[0]);
    c.ask('block');

    c.confirm('fraud');

    expect(service.stats).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('sends the end of the chosen day for a temporary block, and nothing for an open-ended one', () => {
    service.block.mockReturnValue(of(customer('c1', 'SUSPENDED')));
    const c = create();
    c.open(c.rows[0]);
    c.ask('block');
    c.until = '2026-12-31';

    c.confirm('fraud');
    expect(service.block).toHaveBeenLastCalledWith('c1', { reason: 'fraud', until: '2026-12-31T23:59:59Z' });

    c.open(c.rows[0]);
    c.ask('block');
    expect(c.until).toBe('');
    c.confirm('again');
    expect(service.block).toHaveBeenLastCalledWith('c1', { reason: 'again' });
    c.ngOnDestroy();
  });

  it('shows block details only for a customer that is not active', () => {
    const c = create();

    const active = c.detailItems(customer('a', 'ACTIVE')).map((i) => i.labelKey);
    const blocked = c.detailItems(customer('b', 'SUSPENDED', { suspensionReason: 'x' })).map((i) => i.labelKey);

    expect(active).not.toContain('adminCustomers.detail.blockReason');
    expect(blocked).toContain('adminCustomers.detail.blockReason');
    expect(blocked).toContain('adminCustomers.detail.blockedUntil');
    c.ngOnDestroy();
  });

  it('pages and resizes', () => {
    const c = create();
    c.onPage(3);
    expect(service.list).toHaveBeenLastCalledWith(3, 20, '', '');
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(service.list).toHaveBeenLastCalledWith(1, 50, '', '');
    c.status = 'SUSPENDED';
    c.onFilter();
    expect(service.list).toHaveBeenLastCalledWith(1, 50, '', 'SUSPENDED');
    c.ngOnDestroy();
  });

  it('cancels a pending confirmation', () => {
    const c = create();
    c.ask('block');
    c.until = '2026-12-31';
    c.cancelAsk();
    expect(c.pending).toBeNull();
    c.ngOnDestroy();
  });

  it('builds the stat cards from the counts and none when they fail', () => {
    canSeeStats = true;
    const c = create();
    expect(c.statCards.length).toBeGreaterThan(0);
    expect(c.statCards.map((x) => x.value)).toContain(7);
    service.stats.mockReturnValue(throwError(() => new Error('x')));
    c.ngOnDestroy();
    const d = create();
    expect(d.statCards).toEqual([]);
    d.ngOnDestroy();
  });

  it('reports an unblock failure with the unblock message', () => {
    service.unblock.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.open(c.rows[1]);
    c.ask('unblock');
    c.confirm('ok');
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminCustomers.errors.unblock');
    c.ngOnDestroy();
  });

  it('leaves other rows untouched when one is updated, and announces unblocking', () => {
    service.unblock.mockReturnValue(of(customer('c2', 'ACTIVE')));
    const c = create();
    c.open(c.rows[1]);
    c.ask('unblock');
    c.confirm('ok');
    expect(c.rows[0].id).toBe('c1');
    expect(notifier.success).toHaveBeenCalledWith('adminCustomers.toast.unblocked');
    c.ngOnDestroy();
  });

  it('labels and tones statuses with fallbacks', () => {
    const c = create();
    expect(c.statusLabel('MYSTERY')).toBe('MYSTERY');
    expect(c.statusLabel('ACTIVE')).toBe('ACTIVE');
    expect(typeof c.tone('ACTIVE')).toBe('string');
    expect(typeof c.tone('MYSTERY')).toBe('string');
    c.ngOnDestroy();
  });

  it('renders list cells with values and fallbacks', () => {
    const c = create();
    const render = (key: string, row: AdminCustomer) => c.columns.find((col) => col.key === key)!.render!(row);
    const full = customer('c1', 'ACTIVE', { email: 'a@x.com' });
    expect(render('name', full)).toBe('Customer c1 · c1');
    expect(render('phoneNumber', full)).toBe('9000000000 · a@x.com');
    expect(render('city', full)).toBe('Mumbai');
    expect(render('status', full)).toBe('ACTIVE');
    expect(render('createdAt', full)).toBe('d:2026-01-01T00:00:00Z');
    const bare = customer('c9', 'ACTIVE', { name: '', phoneNumber: '', city: '', createdAt: '' });
    const none = 'adminShared.fields.none';
    expect(render('name', bare)).toBe(`${none} · c9`);
    expect(render('phoneNumber', bare)).toBe(`${none} · ${none}`);
    expect(render('city', bare)).toBe(none);
    expect(render('createdAt', bare)).toBe(none);
    c.ngOnDestroy();
  });

  it('lists block details with the end date or the open-ended text', () => {
    const c = create();
    const until = c.detailItems(customer('b', 'SUSPENDED', { suspendedUntil: '2026-12-31T00:00:00Z', suspendedBy: 'admin', updatedAt: '2026-02-01T00:00:00Z' }));
    expect(until.find((i) => i.labelKey?.endsWith('blockedUntil'))?.value).toBe('l:2026-12-31T00:00:00Z');
    expect(until.find((i) => i.labelKey?.endsWith('blockedBy'))?.value).toBe('admin');
    expect(until.find((i) => i.labelKey?.endsWith('updatedAt'))?.value).toBe('l:2026-02-01T00:00:00Z');
    const open = c.detailItems(customer('b', 'BANNED'));
    expect(open.find((i) => i.labelKey?.endsWith('blockedUntil'))?.value).toBe('adminCustomers.detail.untilFurtherNotice');
    expect(open.find((i) => i.labelKey?.endsWith('updatedAt'))?.value).toBe('');
    tz.formatLocale.mockReturnValue('');
    expect(c.detailItems(customer('a', 'ACTIVE')).find((i) => i.labelKey?.endsWith('createdAt'))?.value).toBe('2026-01-01T00:00:00Z');
    c.ngOnDestroy();
  });
});
