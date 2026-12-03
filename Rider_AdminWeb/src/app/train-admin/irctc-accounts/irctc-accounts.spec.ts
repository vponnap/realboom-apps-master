import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { createInContext, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { TrainAdminIrctcAccounts } from './irctc-accounts';
import { IrctcAccountAdmin, IrctcAccountPage } from './irctc-accounts.models';
import { TrainIrctcAccountsService } from './irctc-accounts.service';

const account = (over: Partial<IrctcAccountAdmin> = {}): IrctcAccountAdmin =>
  partial<IrctcAccountAdmin>({ id: 1, userId: 'u', userName: 'Asha', userPhone: '90', irctcUserLogin: 'asha1', isPrimary: true, status: 'ACTIVE', createdAt: '2026-10-01T10:00:00Z', ...over });

const page = (): IrctcAccountPage => ({ items: [account()], total: 3, page: 1, pageSize: 20, statusCounts: { All: 3, Active: 2, Deleted: 1 } });

describe('TrainAdminIrctcAccounts', () => {
  const service = { list: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed') };

  beforeEach(() => {
    vi.useFakeTimers();
    service.list.mockReset().mockReturnValue(of(page()));
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: TrainIrctcAccountsService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
      ],
    });
  });

  afterEach(() => vi.useRealTimers());

  function create(): TrainAdminIrctcAccounts {
    const c = createInContext(TrainAdminIrctcAccounts);
    c.ngOnInit();
    return c;
  }

  it('loads accounts and tab counts', () => {
    const c = create();
    expect(c.rows).toHaveLength(1);
    expect(c.count('Active')).toBe(2);
    expect(c.count('Deleted')).toBe(1);
    expect(c.total).toBe(3);
    c.ngOnDestroy();
  });

  it('switches tab once, resets to page one with the status filter', () => {
    const c = create();
    c.selectTab('All');
    expect(service.list).toHaveBeenCalledTimes(1);
    c.selectTab('Deleted');
    expect(service.list).toHaveBeenLastCalledWith(1, c.pageSize, { status: 'Deleted', query: '' });
  });

  it('debounces the search and changes page size', () => {
    const c = create();
    c.query = 'asha';
    c.onQueryChange();
    vi.advanceTimersByTime(2000);
    expect(service.list).toHaveBeenLastCalledWith(1, c.pageSize, { status: 'All', query: 'asha' });
    c.setPageSize(100);
    expect(service.list).toHaveBeenLastCalledWith(1, 100, { status: 'All', query: 'asha' });
    c.ngOnDestroy();
  });

  it('shows an error on failure', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
  });

  it('labels statuses and renders columns including missing values', () => {
    const c = create();
    expect(c.statusLabel('ZZZ')).toBe('ZZZ');
    expect(c.statusLabel('active')).toBeTruthy();
    expect(c.owner(account({ userName: null }))).toBe('90');
    const blank = account({ userName: null, userPhone: null, createdAt: null, isPrimary: false });
    for (const col of c.columns) {
      if (!col.render) continue; // plain columns read the field directly
      expect(typeof col.render(account())).toBe('string');
      expect(typeof col.render(blank)).toBe('string');
    }
    expect(c.columns.find((x) => x.key === 'createdAt')?.render?.(blank)).toBe('adminShared.fields.none');
    expect(c.columns.find((x) => x.key === 'isPrimary')?.render?.(blank)).toBe('adminShared.fields.no');
  });
});
