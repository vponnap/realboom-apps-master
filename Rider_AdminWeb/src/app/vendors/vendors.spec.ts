import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub, ROU_DOC_UPLOAD_TEST_PROVIDERS } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { VendorDetailDialog } from './vendor-detail-dialog/vendor-detail-dialog';
import { VendorRecord, Vendors } from './vendors';

const vendor = (over: Partial<VendorRecord> = {}): VendorRecord =>
  ({ vendor_id: 'v1', business_name: 'Acme', owner_name: 'Olu', phone: '9', email: 'a@x.com', city: 'Hyd', status: 'APPROVED', ...over }) as VendorRecord;

describe('Vendors screen', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const matDialog = { open: vi.fn() };
  let closed: Subject<unknown>;
  let fixture: ComponentFixture<Vendors>;
  let c: Vendors;

  const rows = [
    { vendor_id: 'v1', businessName: 'Zeta', owner_name: 'Olu', phoneNumber: '111', email: 'z@x.com', city: 'Hyd', status: 'APPROVED', total_vehicles: 3, driver_count: 2, total_earnings: { code: 'INR', value: 1500 } },
    { id: 'v2', business_name: 'Alpha', owner_name: 'Bo', phone: '222', email: '', city: 'Blr', status: 'pending_review', total_vehicles: 1 },
  ];

  beforeEach(async () => {
    closed = new Subject<unknown>();
    api.get.mockReset().mockReturnValue(of({ content: rows, totalElements: 30 }));
    api.post.mockReset().mockReturnValue(of({}));
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    notify.success.mockReset();
    notify.error.mockReset();
    matDialog.open.mockReset().mockImplementation(() => ({ afterClosed: () => closed.asObservable() }));
    await TestBed.configureTestingModule({
      declarations: [Vendors],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialog, useValue: matDialog },
        { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub([]) },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Vendors);
    c = fixture.componentInstance;
  });

  it('loads approved vendors, normalizing fields, and builds stat cards', () => {
    c.ngOnInit();
    expect(api.get).toHaveBeenCalledWith('/admin/vendors', { status: 'APPROVED', page: 0, size: 20 });
    expect(c.allVendors[0]).toMatchObject({ business_name: 'Zeta', phone: '111', vendor_id: 'v1', status: 'approved' });
    expect(c.allVendors[1]).toMatchObject({ vendor_id: 'v2', business_name: 'Alpha' });
    expect(c.total).toBe(30);
    expect(c.totalPages).toBe(2);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.loading).toBe(false);
    expect(c.totalVehiclesOnPage).toBe(4);
    expect(c.totalDriversOnPage).toBe(2);
    expect(c.statCards.map((s) => s.value)).toEqual([30, 0, 4, 2]);
  });

  it('renders every table column', () => {
    c.ngOnInit();
    const col = Object.fromEntries(c.columns.map((x) => [x.key, x]));
    const [a, b] = c.allVendors;
    expect(col['business_name'].render).toBeUndefined();
    expect(col['phone'].render!(a)).toBe('111 · z@x.com');
    expect(col['phone'].render!(b)).toBe('222');
    expect(col['total_vehicles'].render!(a)).toBe('3');
    expect(col['total_vehicles'].render!({ ...b, total_vehicles: undefined })).toBe('0');
    expect(col['driver_count'].render!(b)).toBe('0');
    expect(col['total_earnings'].render!(a)).toBe('₹1,500.00');
    expect(col['total_earnings'].render!(b)).toBe('₹0.00');
    // A legacy bare number (rolling deploy) is still shown as money.
    expect(col['total_earnings'].render!({ ...a, total_earnings: 20 as unknown as VendorRecord['total_earnings'] })).toBe('₹20.00');
    expect(col['status'].render!(a)).toBe('adminVendors.status.approved');
    expect(col['status'].render!({ ...a, status: 'on_hold' })).toBe('on hold');
  });

  it('handles empty and failing loads', () => {
    api.get.mockReturnValue(of({}));
    c.loadAll();
    expect(c.allVendors).toEqual([]);
    expect(c.total).toBe(0);
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'boom' } })));
    c.loadAll();
    expect(c.hasError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('boom');
    api.get.mockReturnValue(throwError(() => ({})));
    c.loadAll();
    expect(notify.error).toHaveBeenLastCalledWith('adminVendors.toast.loadFailed');
  });

  it('loads the pending tab and reports its errors', () => {
    c.setTab('pending');
    expect(api.get).toHaveBeenCalledWith('/admin/vendors/pending-approval', { page: 0, size: 20 });
    expect(c.pendingTotal).toBe(30);
    expect(c.total).toBe(30);
    expect(c.displayedVendors).toBe(c.pendingVendors);
    api.get.mockReturnValue(of({}));
    c.loadPending();
    expect(c.pendingVendors).toEqual([]);
    expect(c.pendingTotal).toBe(0);
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.loadPending();
    expect(notify.error).toHaveBeenCalledWith('bad');
    api.get.mockReturnValue(throwError(() => ({})));
    c.loadPending();
    expect(notify.error).toHaveBeenLastCalledWith('adminVendors.toast.pendingLoadFailed');
  });

  it('pages and resizes', () => {
    c.ngOnInit();
    api.get.mockClear();
    c.onPage(0);
    expect(api.get).not.toHaveBeenCalled();
    c.onPage(1);
    expect(c.page).toBe(2);
    expect(api.get).toHaveBeenCalledWith('/admin/vendors', { status: 'APPROVED', page: 1, size: 20 });
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(c.limit).toBe(50);
  });

  it('filters by search text across fields', () => {
    c.ngOnInit();
    c.search = '  ALPHA ';
    expect(c.displayedVendors.map((v) => v.vendor_id)).toEqual(['v2']);
    c.search = 'nomatch';
    expect(c.displayedVendors).toEqual([]);
  });

  it('sorts by each column and direction; empty column keeps API order', () => {
    c.ngOnInit();
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v1', 'v2']);
    c.setSort('business');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v2', 'v1']);
    c.toggleSortDirection();
    expect(c.sortDirection).toBe('desc');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v1', 'v2']);
    c.toggleSortDirection();
    expect(c.sortDirection).toBe('asc');
    c.setSort('city');
    expect(c.sortedVendors.map((v) => v.city)).toEqual(['Blr', 'Hyd']);
    c.setSort('vehicles');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v2', 'v1']);
    c.setSort('drivers');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v2', 'v1']);
    c.setSort('earnings');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v2', 'v1']);
    c.setSort('');
    expect(c.sortedVendors.map((v) => v.vendor_id)).toEqual(['v1', 'v2']);
  });

  it('toggles and closes the row menu', () => {
    const event = { stopPropagation: vi.fn() } as unknown as Event;
    c.toggleMenu('v1', event);
    expect(c.openMenuId).toBe('v1');
    expect(event.stopPropagation).toHaveBeenCalled();
    c.toggleMenu('v1', event);
    expect(c.openMenuId).toBeNull();
    c.toggleMenu('v2', event);
    c.closeMenu();
    expect(c.openMenuId).toBeNull();
  });

  it('maps status badges and labels', () => {
    expect(c.getStatusBadge('APPROVED')).toBe('badge-success');
    expect(c.getStatusBadge('weird')).toBe('badge-secondary');
    expect(c.formatStatus('Pending_Review')).toBe('pending review');
    expect(c.formatStatus(undefined as unknown as string)).toBe('');
    expect(c.statusKey('Suspended')).toBe('adminVendors.status.suspended');
    expect(c.statusKey('x')).toBeNull();
  });

  it('opens the detail panel and reloads after a refresh result only', () => {
    c.ngOnInit();
    c.openDetail(c.allVendors[0]);
    expect(matDialog.open).toHaveBeenCalledWith(VendorDetailDialog, expect.objectContaining({ data: { vendor: c.allVendors[0] }, height: '100vh' }));
    api.get.mockClear();
    closed.next('other');
    expect(api.get).not.toHaveBeenCalled();
    closed.next('refresh');
    expect(api.get).toHaveBeenCalledTimes(1);
    c.activeTab = 'pending';
    c.openDetail(c.allVendors[0]);
    closed.next('refresh');
    expect(api.get).toHaveBeenLastCalledWith('/admin/vendors/pending-approval', expect.anything());
  });

  it('suspends a vendor after confirmation', () => {
    c.ngOnInit();
    const event = { stopPropagation: vi.fn() } as unknown as Event;
    c.suspendVendor(c.allVendors[0], event);
    expect(appDialog.confirm).toHaveBeenCalled();
    expect(api.post).toHaveBeenCalledWith('/admin/vendors/v1/suspend');
    expect(notify.success).toHaveBeenCalledWith('adminVendors.toast.suspended');
    expect(c.actionVendorId).toBeNull();
  });

  it('does not suspend when cancelled, without an id, or reports failures', () => {
    c.ngOnInit();
    const event = { stopPropagation: vi.fn() } as unknown as Event;
    appDialog.confirm.mockReturnValue(of(false));
    c.suspendVendor(c.allVendors[0], event);
    expect(api.post).not.toHaveBeenCalled();
    c.suspendVendor({ ...c.allVendors[0], vendor_id: '', id: undefined }, event);
    expect(appDialog.confirm).toHaveBeenCalledTimes(1);
    appDialog.confirm.mockReturnValue(of(true));
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'nope' } })));
    c.suspendVendor(c.allVendors[0], event);
    expect(notify.error).toHaveBeenCalledWith('nope');
    api.post.mockReturnValue(throwError(() => undefined));
    c.suspendVendor({ ...c.allVendors[0], business_name: '', businessName: 'B' }, event);
    expect(notify.error).toHaveBeenLastCalledWith('adminVendors.toast.suspendFailed');
  });
});

describe('VendorDetailDialog', () => {
  const api = { post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn(), warning: vi.fn() };
  const ref = { close: vi.fn() };
  let fixture: ComponentFixture<VendorDetailDialog>;
  let c: VendorDetailDialog;

  const setup = async (v: VendorRecord) => {
    await TestBed.configureTestingModule({
      declarations: [VendorDetailDialog],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: { vendor: v } },
        { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub([]) },
        ...ROU_DOC_UPLOAD_TEST_PROVIDERS,
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(VendorDetailDialog);
    c = fixture.componentInstance;
    c.ngOnInit();
  };

  beforeEach(() => {
    api.post.mockReset().mockReturnValue(of({}));
    Object.values(notify).forEach((f) => f.mockReset());
    ref.close.mockReset();
  });

  it('exposes vendor id (falling back to id) and pending state', async () => {
    await setup(vendor({ status: 'pending_review' }));
    expect(c.vendorId).toBe('v1');
    expect(c.isPending).toBe(true);
    c.vendor = { ...c.vendor, vendor_id: '', id: 'alt' };
    expect(c.vendorId).toBe('alt');
    c.vendor = { ...c.vendor, vendor_id: '', id: undefined };
    expect(c.vendorId).toBe('');
    expect(c.getStatusBadge('approved')).toBe('badge-success');
    expect(c.getStatusBadge('zzz')).toBe('badge-secondary');
    expect(c.formatStatus('pending_review')).toBe('pending review');
    expect(c.formatStatus(undefined as unknown as string)).toBe('');
    expect(c.statusKey('APPROVED')).toBe('adminVendors.status.approved');
    expect(c.statusKey('x')).toBeNull();
    expect(c.statusKey(undefined as unknown as string)).toBeNull();
    c.close();
    expect(ref.close).toHaveBeenCalledWith();
  });

  it('approves with optional notes and closes with refresh', async () => {
    await setup(vendor({ status: 'pending_review' }));
    c.openApproval('approve');
    expect(c.isApprove).toBe(true);
    c.approvalForm.patchValue({ notes: '  fine ' });
    c.submitApproval();
    expect(api.post).toHaveBeenCalledWith('/admin/vendors/v1/approve', { notes: 'fine' });
    expect(notify.success).toHaveBeenCalledWith('adminVendors.detail.toast.approved');
    expect(ref.close).toHaveBeenCalledWith('refresh');
    expect(c.submitting).toBe(false);
  });

  it('requires a reason to reject and sends it', async () => {
    await setup(vendor({ status: 'pending_review' }));
    c.openApproval('reject');
    c.submitApproval();
    expect(api.post).not.toHaveBeenCalled();
    c.approvalForm.patchValue({ notes: '   ' });
    c.approvalForm.get('notes')!.clearValidators();
    c.approvalForm.get('notes')!.updateValueAndValidity();
    c.submitApproval();
    expect(notify.warning).toHaveBeenCalledWith('adminVendors.detail.toast.reasonRequired');
    c.approvalForm.patchValue({ notes: 'bad docs' });
    c.submitApproval();
    expect(api.post).toHaveBeenCalledWith('/admin/vendors/v1/reject', { reason: 'bad docs' });
    expect(notify.success).toHaveBeenCalledWith('adminVendors.detail.toast.rejected');
  });

  it('cancels the approval flow and ignores submits while submitting', async () => {
    await setup(vendor());
    c.openApproval('reject');
    c.cancelApproval();
    expect(c.approvalAction).toBeNull();
    c.openApproval('approve');
    c.submitting = true;
    c.submitApproval();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('reports approve and reject failures', async () => {
    await setup(vendor());
    c.openApproval('approve');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'server says no' } })));
    c.submitApproval();
    expect(notify.error).toHaveBeenCalledWith('server says no');
    expect(c.submitting).toBe(false);
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitApproval();
    expect(notify.error).toHaveBeenLastCalledWith('adminVendors.detail.toast.approveFailed');
    c.openApproval('reject');
    c.approvalForm.patchValue({ notes: 'x' });
    c.submitApproval();
    expect(notify.error).toHaveBeenLastCalledWith('adminVendors.detail.toast.rejectFailed');
    expect(ref.close).not.toHaveBeenCalled();
  });

  it('falls back to the raw id when vendor_id is missing on submit', async () => {
    await setup({ ...vendor(), vendor_id: '', id: 'raw' });
    c.openApproval('approve');
    c.submitApproval();
    expect(api.post).toHaveBeenCalledWith('/admin/vendors/raw/approve', { notes: '' });
  });
});
