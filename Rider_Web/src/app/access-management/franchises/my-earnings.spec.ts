import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { EMPTY, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { NotificationService } from '../../shared/services/notification-service';
import { FranchiseApi } from './franchise-api';
import { EarningsAccount, EarningsEntry, MyEarnings as MyEarningsView } from './franchise.models';
import { MyEarnings } from './my-earnings';

const entry = (id: string): EarningsEntry => ({
  entryId: id, journalId: `j-${id}`, journalType: 'SALE', direction: 'CREDIT', amount: { code: 'INR', value: 50 }, appCode: 'RIDE',
  postedAt: '2026-01-02T10:00:00Z', description: null, referenceType: 'SALE', referenceId: 'evt-1', journalStatus: 'POSTED',
});
const franchiseAccount: EarningsAccount = {
  ownerType: 'FRANCHISE', ownerId: 'f1', franchiseCode: 'RBM-1', settled: { code: 'INR', value: 300 }, pending: { code: 'INR', value: 50 },
  reserved: { code: 'INR', value: 60 }, available: { code: 'INR', value: 240 },
};
const agentAccount: EarningsAccount = { ...franchiseAccount, ownerType: 'AGENT', ownerId: 'u1', franchiseCode: null };
const earnings: MyEarningsView = { accounts: [agentAccount, franchiseAccount] };

const api = { myEntries: vi.fn(), myEarnings: vi.fn() };
const notify = { success: vi.fn(), error: vi.fn() };
let granted: Set<string> | null = null;
const access = {
  changes$: EMPTY,
  can: (codes: string | readonly string[]) => granted === null || [codes].flat().some((c) => granted?.has(c)),
};

function create() {
  const fixture = TestBed.createComponent(MyEarnings);
  fixture.detectChanges();
  return { fixture, component: fixture.componentInstance };
}

describe('MyEarnings', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    granted = null;
    api.myEntries.mockReturnValue(of({ items: [entry('1')], page: 0, size: 20, totalElements: 1 }));
    api.myEarnings.mockReturnValue(of(earnings));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      declarations: [MyEarnings],
      imports: [FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      providers: [
        { provide: FranchiseApi, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    });
  });

  it('shows each account\'s pending apart from available, from the wallet, and the agent account\'s settled entries', () => {
    const { component, fixture } = create();

    expect(component.accounts).toEqual([agentAccount, franchiseAccount]);
    expect(component.entries).toHaveLength(1);
    expect(api.myEntries).toHaveBeenCalledWith({ account: 'AGENT', state: 'AVAILABLE', from: '', to: '' }, 0, 20);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('accessManagement.myEarnings.walletNotice');
    expect(text).toContain('accessManagement.myEarnings.accountsTitle');
  });

  it('reads the pending entries of a franchise the person owns for a period', () => {
    const { component } = create();
    component.selectedAccount = 'FRANCHISE:f1';
    component.state = 'PENDING';
    component.from = '2026-01-01';
    component.to = '2026-01-31';

    component.load();

    expect(api.myEntries).toHaveBeenLastCalledWith(
      { account: 'FRANCHISE', franchiseId: 'f1', state: 'PENDING', from: '2026-01-01', to: '2026-01-31' }, 0, 20);
  });

  it('opens on the first account the person has when they have no agent account', () => {
    api.myEarnings.mockReturnValue(of({ accounts: [franchiseAccount] }));

    const { component } = create();

    expect(component.selectedAccount).toBe('FRANCHISE:f1');
    expect(api.myEntries).toHaveBeenLastCalledWith(expect.objectContaining({ account: 'FRANCHISE', franchiseId: 'f1' }), 0, 20);
  });

  it('reports the wallet being unreachable instead of showing zero', () => {
    api.myEarnings.mockReturnValue(throwError(() => ({ status: 503 })));

    const { component } = create();

    expect(component.hasError).toBe(true);
    expect(component.accounts).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('accessManagement.myEarnings.errorMessage');
  });

  it('reports a failure to load the entries', () => {
    api.myEntries.mockReturnValue(throwError(() => new Error('down')));

    const { component } = create();

    expect(component.hasError).toBe(true);
    expect(component.isLoading).toBe(false);
  });

  it('reads nothing it has no privilege for', () => {
    granted = new Set<string>();

    const { component } = create();

    expect(api.myEarnings).not.toHaveBeenCalled();
    expect(api.myEntries).not.toHaveBeenCalled();
    expect(component.entries).toEqual([]);
  });

  it('pages, changes the page size and never goes before the first page', () => {
    api.myEntries.mockReturnValue(of({ items: [entry('1')], page: 0, size: 20, totalElements: 45 }));
    const { component } = create();

    expect(component.isFirstPage).toBe(true);
    component.goToPage(-3);
    expect(component.page).toBe(0);
    component.goToPage(2);
    expect(component.isLast).toBe(true);
    component.onPageSizeChange(50);
    expect(component.page).toBe(0);
    expect(api.myEntries).toHaveBeenLastCalledWith(expect.anything(), 0, 50);
  });

  it('names accounts, views and directions in the user\'s language and shows unknown codes as they are', () => {
    const { component } = create();
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      accessManagement: { myEarnings: { agentAccount: 'My agent earnings', franchiseAccount: 'Franchise {{code}}', states: { PENDING: 'Pending' },
        directions: { CREDIT: 'Credit' } } },
    });
    translate.use('en');

    expect(component.accountLabel(agentAccount)).toBe('My agent earnings');
    expect(component.accountLabel(franchiseAccount)).toBe('Franchise RBM-1');
    expect(component.accountLabel({ ...franchiseAccount, franchiseCode: null })).toBe('Franchise f1');
    expect(component.stateLabel('PENDING')).toBe('Pending');
    expect(component.stateLabel('ODD')).toBe('ODD');
    expect(component.directionLabel('CREDIT')).toBe('Credit');
    expect(component.directionLabel('SIDEWAYS')).toBe('SIDEWAYS');
    expect(component.directionLabel(null)).toBe('');
  });
});
