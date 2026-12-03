import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { Drivers } from './drivers';
import { DriverReviewDialog } from './driver-review-dialog/driver-review-dialog';
import { DriverReviewsService } from './driver-reviews.service';
import { Driver, DriverReviewDialogResult, OpenReviewItem } from './drivers.models';

const driver = (id: string, over: Partial<Driver> = {}): Driver =>
  partial<Driver>({ id, fullName: `Driver ${id}`, phone: `90000000${id}`, vehicle_number: `KA0${id}`, status: 'ACTIVE', bgv_status: 'pending', ...over });

describe('Drivers list', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const dialog = { confirm: vi.fn() };
  let reviewResult: DriverReviewDialogResult | undefined;
  const matDialog = { open: vi.fn(() => ({ afterClosed: () => of(reviewResult) })) };
  const reviewsApi = { openDriverReviews: vi.fn() };
  const reviewItems: OpenReviewItem[] = [
    { typeCode: 'DRIVER', subjectId: '1', stepName: 'Verify documents', reference: 'DRV-2026-000001' },
    { typeCode: 'DRIVER', subjectId: 'applicant-9', stepName: 'Final approval', reference: 'DRV-2026-000009', answers: { fullName: 'Ravi', mobile: '+919876543210' } },
  ];
  const notify = { success: vi.fn(), error: vi.fn() };
  const router = { navigate: vi.fn(() => Promise.resolve(true)), navigateByUrl: vi.fn(() => Promise.resolve(true)) };
  let query: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let access: PrivilegeStub;

  beforeEach(async () => {
    access = new PrivilegeStub(['ADMIN_DRIVER_ONBOARDING_REGISTER', 'ADMIN_DRIVER_SUSPEND', 'ADMIN_DRIVER_REACTIVATE']);
    query = new BehaviorSubject(convertToParamMap({}));
    api.get.mockReset().mockReturnValue(of({ content: [driver('1'), driver('2', { status: 'suspended', vendorId: 'v1' })], totalElements: 12 }));
    api.post.mockReset().mockReturnValue(of({}));
    reviewsApi.openDriverReviews.mockReset().mockReturnValue(of(reviewItems));
    dialog.confirm.mockReset().mockReturnValue(of(true));
    matDialog.open.mockClear();
    reviewResult = undefined;
    notify.success.mockClear();
    notify.error.mockClear();
    router.navigate.mockClear();
    router.navigateByUrl.mockClear();
    await TestBed.configureTestingModule({
      declarations: [Drivers],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), SharedUiModule, RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: DriverReviewsService, useValue: reviewsApi },
        { provide: AppDialogService, useValue: dialog },
        { provide: MatDialog, useValue: matDialog },
        { provide: NotificationService, useValue: notify },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: { queryParamMap: query } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
  });

  function create(): Drivers {
    const fixture = TestBed.createComponent(Drivers);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads the pending tab first with page parameters and normalizes drivers', () => {
    const c = create();
    expect(api.get).toHaveBeenCalledWith('/admin/drivers/pending', { page: 0, size: c.pageSize });
    expect(c.drivers.map((d) => d.status)).toEqual(['ACTIVE', 'SUSPENDED']);
    expect(c.totalPending).toBe(12);
    expect(c.total).toBe(12);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.activeCount).toBe(1);
    expect(c.suspendedCount).toBe(1);
    expect(c.statCards.map((s) => s.value)).toEqual([2, 12, 1, 1]);
  });

  it('shows the review step of each pending driver and lists applicants whose review is open but who have no driver account yet', () => {
    access.grant(['ONBOARDING_ADMIN_REVIEW_LIST']);
    const c = create();
    expect(reviewsApi.openDriverReviews).toHaveBeenCalledTimes(1);
    const cell = (d: Driver) => c.columns.find((col) => col.key === 'reviewStep')?.render?.(d);
    expect(cell(c.drivers[0])).toBe('Verify documents · DRV-2026-000001');
    expect(cell(c.drivers[1])).toBe('—');
    const applicant = c.drivers[2];
    expect(c.drivers).toHaveLength(3);
    expect(applicant.reviewOnly).toBe(true);
    expect(cell(applicant)).toBe('Final approval · DRV-2026-000009');
    expect(c.total).toBe(13);
    expect(c.totalPending).toBe(13);
    c.openDriver(applicant);
    expect(matDialog.open).toHaveBeenCalledWith(DriverReviewDialog, expect.objectContaining({ data: { driver: applicant } }));
    expect(router.navigate).not.toHaveBeenCalled();
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('opens a KYC-pending driver in the review dialog and reads the list again once a decision was saved', () => {
    reviewResult = 'decided';
    const c = create();
    api.get.mockClear();

    c.openDriver(c.drivers[0]);

    expect(matDialog.open).toHaveBeenCalledWith(DriverReviewDialog, expect.objectContaining({ data: { driver: c.drivers[0] }, maxWidth: '96vw' }));
    expect(api.get).toHaveBeenCalledWith('/admin/drivers/pending', expect.anything());
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('does not reload when the review dialog is closed without a decision', () => {
    const c = create();
    api.get.mockClear();

    c.openReview(c.drivers[0]);

    expect(api.get).not.toHaveBeenCalled();
  });

  it('opens the driver page, or the Workflow screen for an applicant, when the dialog asks for it', () => {
    access.grant(['ONBOARDING_ADMIN_REVIEW_LIST']);
    reviewResult = 'openPage';
    const c = create();

    c.openReview(c.drivers[0]);
    expect(router.navigate).toHaveBeenCalledWith(['1'], expect.anything());

    c.openReview(c.drivers[2]);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/workflow/tasks');
  });

  it('adds applicants only on the first page and never on the All Drivers tab', () => {
    access.grant(['ONBOARDING_ADMIN_REVIEW_LIST']);
    const c = create();
    c.onPage(2);
    expect(c.drivers.some((d) => d.reviewOnly)).toBe(false);
    c.setTab('all');
    expect(c.columns.some((col) => col.key === 'reviewStep')).toBe(false);
    expect(reviewItems.length).toBe(2);
    expect(c.drivers.some((d) => d.reviewOnly)).toBe(false);
  });

  it('has no review column, no review call and no applicant rows without the privilege', () => {
    const c = create();
    expect(c.columns.some((col) => col.key === 'reviewStep')).toBe(false);
    expect(reviewsApi.openDriverReviews).not.toHaveBeenCalled();
    expect(c.drivers.some((d) => d.reviewOnly)).toBe(false);
  });

  it('passes the vendor filter from the query string and switches tabs', () => {
    query.next(convertToParamMap({ vendor_id: 'v9' }));
    const c = create();
    expect(api.get).toHaveBeenCalledWith('/admin/drivers/pending', expect.objectContaining({ vendorId: 'v9' }));
    c.searchTerm = 'x';
    c.setTab('all');
    expect(c.searchTerm).toBe('');
    expect(api.get).toHaveBeenLastCalledWith('/admin/drivers', expect.objectContaining({ vendorId: 'v9', page: 0 }));
    expect(c.statCards[0].value).toBe(12);
  });

  it('searches by name, phone and vehicle number', () => {
    const c = create();
    c.searchTerm = 'DRIVER 2';
    expect(c.rows.map((d) => d.id)).toEqual(['2']);
    c.searchTerm = '900000001';
    expect(c.rows.map((d) => d.id)).toEqual(['1']);
    c.searchTerm = 'ka02';
    expect(c.rows.map((d) => d.id)).toEqual(['2']);
    c.searchTerm = '';
    expect(c.rows).toHaveLength(2);
  });

  it('shows an error toast and clears rows when loading fails', () => {
    api.get.mockReturnValue(throwError(() => ({ error: { detail: 'server says no' } })));
    const c = create();
    expect(c.hasError).toBe(true);
    expect(c.drivers).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('server says no');
    api.get.mockReturnValue(throwError(() => ({ message: 'boom' })));
    c.loadDrivers();
    expect(notify.error).toHaveBeenLastCalledWith('boom');
    api.get.mockReturnValue(throwError(() => ({})));
    c.loadDrivers();
    expect(notify.error).toHaveBeenLastCalledWith('adminDrivers.toast.loadFailed');
    expect(c.loading).toBe(false);
  });

  it('pages and resizes', () => {
    const c = create();
    api.get.mockClear();
    c.onPage(1);
    expect(api.get).not.toHaveBeenCalled();
    c.onPage(3);
    expect(api.get).toHaveBeenLastCalledWith('/admin/drivers/pending', { page: 2, size: c.pageSize });
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(api.get).toHaveBeenLastCalledWith('/admin/drivers/pending', { page: 0, size: 50 });
  });

  it('navigates to a driver from the All Drivers tab and to onboarding', () => {
    const c = create();
    c.setTab('all');
    c.openDriver(c.drivers[0]);
    expect(matDialog.open).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['1'], expect.anything());
    router.navigate.mockClear();
    c.openDriver(partial<Driver>({ status: 'X' }));
    expect(router.navigate).not.toHaveBeenCalled();
    expect(c.idOf(partial<Driver>({ driver_id: 'dd' }))).toBe('dd');
    c.navigateToOnboard();
    expect(router.navigate).toHaveBeenCalledWith(['onboard'], expect.anything());
    expect(c.isKycPending(partial<Driver>({ status: 'UNDER_REVIEW' }))).toBe(true);
  });

  it('suspends and activates after confirmation', () => {
    const c = create();
    const event = { stopPropagation: vi.fn() } as unknown as Event;
    c.suspendDriver(c.drivers[0], event);
    expect(api.post).toHaveBeenCalledWith('/admin/drivers/1/suspend', { reason: expect.any(String) });
    expect(notify.success).toHaveBeenCalledWith('adminDrivers.toast.suspended');
    c.activateDriver(c.drivers[1], event);
    expect(api.post).toHaveBeenCalledWith('/admin/drivers/2/reactivate');
    expect(event.stopPropagation).toHaveBeenCalledTimes(2);
    expect(c.actionDriverId).toBeNull();
  });

  it('does nothing when the confirmation is declined, the id is missing, and reports failures', () => {
    const c = create();
    const event = { stopPropagation: vi.fn() } as unknown as Event;
    dialog.confirm.mockReturnValue(of(false));
    c.suspendDriver(c.drivers[0], event);
    expect(api.post).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValue(of(true));
    c.suspendDriver(partial<Driver>({ status: 'ACTIVE' }), event);
    expect(dialog.confirm).toHaveBeenCalledTimes(1);
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'denied' } })));
    c.suspendDriver(c.drivers[0], event);
    expect(notify.error).toHaveBeenLastCalledWith('denied');
    api.post.mockReturnValue(throwError(() => ({})));
    c.activateDriver(c.drivers[0], event);
    expect(notify.error).toHaveBeenLastCalledWith('adminDrivers.toast.activateFailed');
  });

  it('renders every column text', () => {
    const c = create();
    const d = c.drivers[0];
    const cell = (k: string, row: Driver = d): string | undefined => c.columns.find((x) => x.key === k)?.render?.(row);
    expect(cell('nameAndPhone')).toContain('Driver 1');
    expect(cell('nameAndPhone', partial<Driver>({ status: 'A' }))).toContain('adminDrivers.noNameOnRecord');
    expect(cell('vehicle')).toContain('KA01');
    expect(cell('vendor')).toBeTruthy();
    expect(cell('bgv')).toBeTruthy();
    expect(cell('bgv', partial<Driver>({ status: 'A', bgv_status: 'odd' }))).toBe('odd');
    expect(cell('status')).toBeTruthy();
    expect(cell('status', partial<Driver>({ status: 'WEIRD_ONE' }))).toBe('weird one');
  });

  it('shows the onboarding and per-driver actions only for granted privileges', () => {
    const fixture = TestBed.createComponent(Drivers);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const buttons = (): string[] => Array.from(root.querySelectorAll('button')).map((b) => (b.textContent ?? '') + (b.getAttribute('aria-label') ?? '') + (b.getAttribute('title') ?? ''));
    const before = buttons().length;
    expect(before).toBeGreaterThan(0);
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(buttons().length).toBeLessThan(before);
    expect(root.querySelector('button.btn-primary')).toBeNull();
  });
});
