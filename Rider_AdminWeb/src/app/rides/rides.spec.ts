import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../testing/component-test.helpers';
import { ApiErrorService } from '../shared/services/api-error.service';
import { ApiService } from '../shared/services/api-service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { NotificationService } from '../shared/services/notification-service';
import { RideDetailPage } from './ride-detail/ride-detail';
import { Ride } from './rides.models';
import { normaliseRideStatus } from './rides.constants';
import { Rides } from './rides';
import { RidesViewService } from './rides-view.service';

const ALL = ['ADMIN_RIDE_EXPORT', 'ADMIN_RIDE_FORCE_COMPLETE', 'ADMIN_RIDE_REASSIGN', 'ADMIN_RIDE_CANCEL', 'ADMIN_RIDE_OVERRIDE_CANCELLATION_FEE'];

const ride = (id: string, over: Partial<Ride> = {}): Ride => ({
  id, pickupAddress: 'A', dropAddress: 'B', vehicleType: 'Auto', status: 'COMPLETED', createdAt: '2030-01-01T00:00:00Z', ...over,
});

const tz = { formatLocale: (v: string) => `fmt:${v}`, effectiveTimezone: () => 'UTC', formatDateTime: (v: unknown) => String(v) };

describe('rides constants', () => {
  it('normalises status codes', () => {
    expect(normaliseRideStatus(' IN_Progress ')).toBe('in_progress');
    expect(normaliseRideStatus(null)).toBe('');
    expect(normaliseRideStatus(undefined)).toBe('');
  });
});

describe('RidesViewService', () => {
  let view: RidesViewService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: RouTimezoneService, useValue: tz }],
    });
    view = TestBed.inject(RidesViewService);
  });

  it('maps status to tone, icon and label, falling back for unknown codes', () => {
    expect(view.tone('COMPLETED')).toBe('success');
    expect(view.tone('weird')).toBe('neutral');
    expect(view.statusIcon('cancelled')).toBe('bi-x-circle-fill');
    expect(view.statusIcon('weird')).toBe('');
    expect(view.statusLabel('in_progress')).toBe('adminRides.status.inProgress');
    expect(view.statusLabel('half_done')).toBe('HALF DONE');
    expect(view.statusLabel(null)).toBe('—');
  });

  it('formats ids, dates, money, distance and coordinates', () => {
    expect(view.shortId('1234567890')).toBe('12345678');
    expect(view.shortId(null)).toBe('—');
    expect(view.formatDate('d')).toBe('fmt:d');
    expect(view.formatDate(undefined)).toBe('—');
    expect(view.formatFare({ code: 'INR', value: 12.5 })).toBe('₹12.50');
    expect(view.formatFare({ code: 'USD', value: 3 })).toBe('$3.00');
    expect(view.formatFare({ code: 'INR', value: 0 })).toBe('₹0.00');
    // A legacy bare number (rolling deploy) is shown in the app currency.
    expect(view.formatFare(12.5)).toBe('₹12.50');
    expect(view.formatFare({ code: 'INR', value: null })).toBe('—');
    expect(view.formatFare(null)).toBe('—');
    expect(view.formatDistance(3)).toBe('3.00 km');
    expect(view.formatDistance(undefined)).toBe('—');
    expect(view.formatCoordinate(1.5)).toBe('1.500000');
    expect(view.formatCoordinate(null)).toBe('—');
  });

  it('builds the detail rows', () => {
    const r = ride('r1', {
      user: { id: 'u1', name: 'Uma', phone: '1' }, userId: 'uu',
      driver: { id: 'd1', name: 'Dev' }, driverId: 'dd',
      totalFare: { code: 'INR', value: 10 }, baseFare: { code: 'INR', value: 8 }, tipAmount: { code: 'INR', value: 2 }, distanceKm: 4,
      surgeMultiplier: 1.5, fareOverridden: true, overriddenFare: { code: 'INR', value: 9 }, overrideReason: 'why',
      requestedAt: '2030-01-01T00:01:00Z', startedAt: null, completedAt: '2030-01-01T01:00:00Z',
    });
    expect(view.summaryItems(r).map((i) => i.value)).toEqual(['r1', 'Auto']);
    expect(view.passengerItems(r).find((i) => i.labelKey?.endsWith('.id'))!.value).toBe('u1');
    expect(view.driverItems(r).find((i) => i.labelKey?.endsWith('.id'))!.value).toBe('d1');
    const bare = ride('r2', { userId: 'uu', driverId: 'dd' });
    expect(view.passengerItems(bare).find((i) => i.labelKey?.endsWith('.id'))!.value).toBe('uu');
    expect(view.driverItems(bare).find((i) => i.labelKey?.endsWith('.id'))!.value).toBe('dd');
    const fare = view.fareItems(r);
    expect(fare.map((i) => i.value)).toEqual(['₹10.00', '₹8.00', '₹2.00', '4.00 km', 'x1.5', '₹9.00', 'why']);
    expect(view.fareItems(ride('r3'))).toHaveLength(4);
    expect(view.fareItems(ride('r3', { surgeMultiplier: 1 }))).toHaveLength(4);
    expect(view.timelineSteps(r).map((s) => s.tone)).toEqual(['created', 'created', 'completed']);
    expect(view.rideCurrency(ride('r4', { totalFare: { code: 'USD', value: 5 } }))).toBe('USD');
    expect(view.rideCurrency(null)).toBe('INR');
  });
});

describe('Rides screen', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const envelope = { download: vi.fn() };
  const apiErrors = { notify: vi.fn(), messageFor: vi.fn() };
  const router = { navigate: vi.fn() };
  const route = {};
  let access: PrivilegeStub;
  let fixture: ComponentFixture<Rides>;
  let c: Rides;

  const rows = () => [
    ride('aaaaaaaa-1', { status: 'IN_PROGRESS', user: { id: 'u', name: 'Uma' }, driver: { id: 'd', name: 'Dev' }, totalFare: { code: 'INR', value: 50 }, tipAmount: { code: 'INR', value: 5 } }),
    ride('bbbbbbbb-2', { status: 'cancelled', userId: 'uid', driverId: 'driver-long-id' }),
    ride('cccccccc-3', { status: 'scheduled', pickupAddress: '', dropAddress: '', vehicleType: '' }),
    ride('dddddddd-4', { status: 'completed', tipAmount: { code: 'INR', value: 0 } }),
  ];

  beforeEach(async () => {
    access = new PrivilegeStub(ALL);
    api.get.mockReset().mockReturnValue(of({ content: rows(), totalElements: 40, currentPage: 0, pageSize: 20 }));
    api.post.mockReset().mockReturnValue(of({}));
    notify.success.mockClear();
    notify.error.mockClear();
    envelope.download.mockReset().mockReturnValue(of('rides.csv'));
    apiErrors.notify.mockClear();
    router.navigate.mockClear();
    await TestBed.configureTestingModule({
      declarations: [Rides],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: EnvelopeHttpService, useValue: envelope },
        { provide: ApiErrorService, useValue: apiErrors },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: route },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Rides);
    c = fixture.componentInstance;
  });

  afterEach(() => {
    vi.useRealTimers();
    fixture.destroy();
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads the first page and derives counts and stat cards', () => {
    fixture.detectChanges();
    expect(api.get).toHaveBeenCalledWith('/admin/rides', { page: 0, size: c.pageSize });
    expect(c.rides).toHaveLength(4);
    expect(c.total).toBe(40);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.inProgressCount).toBe(1);
    expect(c.completedCount).toBe(1);
    expect(c.cancelledCount).toBe(1);
    expect(c.statCards.map((s) => s.value)).toEqual([40, 1, 1, 1]);
    expect(c.activeStatus).toBe('');
  });

  it('builds table cells', () => {
    fixture.detectChanges();
    const cell = (key: string, r: Ride) => c.columns.find((x) => x.key === key)!.render!(r);
    const [live, cancelled, scheduled] = c.rides;
    expect(cell('id', live)).toBe('aaaaaaaa');
    expect(cell('createdAt', live)).toBe('fmt:2030-01-01T00:00:00Z');
    expect(cell('user.name', live)).toBe('Uma · Dev');
    expect(cell('user.name', cancelled)).toBe('uid · driver-l');
    expect(cell('user.name', scheduled)).toBe('rides.table.unknown · rides.table.unassigned');
    expect(cell('pickupAddress', live)).toBe('A → B');
    expect(cell('pickupAddress', scheduled)).toBe('— → —');
    expect(cell('vehicleType', live)).toBe('Auto');
    expect(cell('vehicleType', scheduled)).toBe('—');
    expect(cell('totalFare', live)).toBe('₹50.00 (rides.table.tip ₹5.00)');
    expect(cell('totalFare', c.rides[3])).toBe('—');
    expect(cell('status', live)).toBe('adminRides.status.inProgress');
  });

  it('sends every filter, converting dates to day bounds', () => {
    fixture.detectChanges();
    c.filterForm.patchValue({ status: 'completed', city: 'Hyd', vehicle_type: 'Auto', driver_id: 'd', user_id: 'u', from: '2030-01-02', to: '2030-01-03' });
    c.page = 3;
    c.applyFilters();
    expect(c.page).toBe(1);
    const params = api.get.mock.lastCall![1];
    expect(params).toMatchObject({ page: 0, status: 'completed', city: 'Hyd', vehicle_type: 'Auto', driver_id: 'd', user_id: 'u' });
    expect(new Date(params.from).getHours()).toBe(0);
    expect(new Date(params.to).getHours()).toBe(23);
  });

  it('blocks an inverted date range', () => {
    fixture.detectChanges();
    api.get.mockClear();
    c.filterForm.patchValue({ from: '2030-02-01', to: '2030-01-01' });
    expect(c.dateRangeInvalid).toBe(true);
    c.applyFilters();
    expect(notify.error).toHaveBeenCalledWith('adminShared.validation.dateOrder');
    expect(api.get).not.toHaveBeenCalled();
    c.exportCsv();
    expect(notify.error).toHaveBeenCalledTimes(2);
    expect(envelope.download).not.toHaveBeenCalled();
  });

  it('clears filters, selects a status tab, pages and changes page size', () => {
    fixture.detectChanges();
    c.selectStatus('cancelled');
    expect(c.activeStatus).toBe('cancelled');
    expect(api.get.mock.lastCall![1]).toMatchObject({ status: 'cancelled' });
    c.clearFilters();
    expect(c.activeStatus).toBe('');
    expect(api.get.mock.lastCall![1]).toEqual({ page: 0, size: c.pageSize });
    api.get.mockClear();
    c.onPage(1);
    expect(api.get).not.toHaveBeenCalled();
    c.onPage(2);
    expect(api.get.mock.lastCall![1]).toMatchObject({ page: 1 });
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(api.get.mock.lastCall![1]).toMatchObject({ page: 0, size: 50 });
  });

  it('shows an error on a failed load but keeps rows on a failed silent refresh', () => {
    vi.useFakeTimers();
    fixture.detectChanges();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    c.loadRides();
    expect(c.hasError).toBe(true);
    expect(notify.error).toHaveBeenCalledWith('rides.messages.fetchFailed');
    api.get.mockReturnValue(of({ content: rows(), totalElements: 4 }));
    c.loadRides();
    expect(c.hasError).toBe(false);
    notify.error.mockClear();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    vi.advanceTimersByTime(5000);
    expect(notify.error).not.toHaveBeenCalled();
    expect(c.hasError).toBe(false);
    expect(c.rides).toHaveLength(4);
  });

  it('tolerates a payload without content and skips refresh while loading', () => {
    vi.useFakeTimers();
    api.get.mockReturnValue(of({}));
    fixture.detectChanges();
    expect(c.rides).toEqual([]);
    expect(c.total).toBe(0);
    api.get.mockClear();
    c.isLoading = true;
    vi.advanceTimersByTime(5000);
    expect(api.get).not.toHaveBeenCalled();
    c.isLoading = false;
    vi.advanceTimersByTime(5000);
    expect(api.get).toHaveBeenCalledTimes(1);
    fixture.destroy();
    api.get.mockClear();
    vi.advanceTimersByTime(10000);
    expect(api.get).not.toHaveBeenCalled();
  });

  it('opens the detail page and classifies rides', () => {
    fixture.detectChanges();
    c.openDetail(c.rides[0]);
    expect(router.navigate).toHaveBeenCalledWith(['aaaaaaaa-1'], { relativeTo: route });
    expect(c.isLive(c.rides[0])).toBe(true);
    expect(c.isScheduled(c.rides[2])).toBe(true);
    expect(c.isCancelled(c.rides[1])).toBe(true);
    expect(c.isLive(c.rides[1])).toBe(false);
  });

  it('routes the action select to the right modal and resets the select', () => {
    const sel = document.createElement('select');
    sel.value = 'x';
    c.onActionChange('r1', 'force_complete', sel);
    expect(c.forceCompleteRideId).toBe('r1');
    c.onActionChange('r2', 'reassign', sel);
    expect(c.reassignRideId).toBe('r2');
    c.onActionChange('r3', 'cancel', sel);
    expect(c.cancelRideId).toBe('r3');
    c.onActionChange('r4', 'other', sel);
    expect(c.cancelRideId).toBe('r3');
    expect(sel.value).toBe('');
  });

  it('exports the filtered rides as CSV and reports failures', () => {
    fixture.detectChanges();
    c.filterForm.patchValue({ status: 'completed', vehicle_type: 'Auto', driver_id: 'd', user_id: 'u', from: '2030-01-02', to: '2030-01-03' });
    c.exportCsv();
    const [url, name, params] = envelope.download.mock.lastCall!;
    expect(url).toMatch(/\/admin\/rides\/export$/);
    expect(name).toBe('rides.csv');
    expect(params).toMatchObject({ status: 'completed', vehicle_type: 'Auto', driver_id: 'd', user_id: 'u' });
    expect(params.from).toBeTruthy();
    expect(params.to).toBeTruthy();
    expect(c.exporting).toBe(false);
    const err = new Error('nope');
    envelope.download.mockReturnValue(throwError(() => err));
    c.exportCsv();
    expect(apiErrors.notify).toHaveBeenCalledWith(err, 'rides.messages.exportFailed');
    c.exporting = true;
    envelope.download.mockClear();
    c.exportCsv();
    expect(envelope.download).not.toHaveBeenCalled();
  });

  it('overrides a cancellation fee', () => {
    fixture.detectChanges();
    c.openFeeModal(c.rides[1]);
    expect(c.feeRideId).toBe('bbbbbbbb-2');
    c.feeAmount = '';
    expect(c.feeAmountValid).toBe(false);
    c.feeAmount = '-1';
    expect(c.feeAmountValid).toBe(false);
    c.feeAmount = 'abc';
    expect(c.feeAmountValid).toBe(false);
    c.feeAmount = '25';
    c.feeReason = '  ';
    c.submitFee();
    expect(api.post).not.toHaveBeenCalled();
    c.feeReason = ' goodwill ';
    c.submitFee();
    expect(api.post).toHaveBeenCalledWith('/admin/rides/bbbbbbbb-2/cancellation-fee', { fee: { code: 'INR', value: 25 }, reason: 'goodwill' });
    expect(notify.success).toHaveBeenCalledWith('rides.messages.feeSuccess');
    expect(c.feeRideId).toBeNull();
    c.openFeeModal(c.rides[1]);
    c.feeAmount = '0';
    c.feeReason = 'r';
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'denied' } })));
    c.submitFee();
    expect(notify.error).toHaveBeenCalledWith('denied');
    expect(c.feeLoading).toBe(false);
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitFee();
    expect(notify.error).toHaveBeenLastCalledWith('rides.messages.feeFailed');
    c.feeLoading = true;
    c.closeFeeModal();
    expect(c.feeRideId).toBe('bbbbbbbb-2');
    c.submitFee();
    expect(api.post).toHaveBeenCalledTimes(3);
  });

  it('force-completes a ride with an optional fare override', () => {
    fixture.detectChanges();
    c.openForceCompleteModal('r1');
    c.submitForceComplete();
    expect(api.post).not.toHaveBeenCalled();
    c.forceCompleteReason = 'stuck';
    c.submitForceComplete();
    expect(api.post).toHaveBeenLastCalledWith('/admin/rides/r1/force-complete', { reason: 'stuck' });
    expect(notify.success).toHaveBeenCalledWith('rides.messages.forceCompleteSuccess');
    expect(c.forceCompleteRideId).toBeNull();
    c.openForceCompleteModal('r1');
    c.forceCompleteReason = 'stuck';
    c.forceCompleteOverrideFare = '12.5';
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.submitForceComplete();
    expect(api.post).toHaveBeenLastCalledWith('/admin/rides/r1/force-complete', { reason: 'stuck', overrideFare: { code: 'INR', value: 12.5 } });
    expect(notify.error).toHaveBeenCalledWith('bad');
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitForceComplete();
    expect(notify.error).toHaveBeenLastCalledWith('rides.messages.forceCompleteFailed');
    c.forceCompleteLoading = true;
    c.closeForceCompleteModal();
    expect(c.forceCompleteRideId).toBe('r1');
    c.forceCompleteLoading = false;
    c.closeForceCompleteModal();
    expect(c.forceCompleteRideId).toBeNull();
  });

  it('reassigns a ride to another driver', () => {
    fixture.detectChanges();
    c.openReassignModal('r1');
    c.reassignNewDriverId = 'd9';
    c.submitReassign();
    expect(api.post).not.toHaveBeenCalled();
    c.reassignReason = 'sick';
    c.submitReassign();
    expect(api.post).toHaveBeenLastCalledWith('/admin/rides/r1/reassign', { newDriverId: 'd9', reason: 'sick' });
    expect(notify.success).toHaveBeenCalledWith('rides.messages.reassignSuccess');
    expect(c.reassignRideId).toBeNull();
    c.openReassignModal('r1');
    c.reassignNewDriverId = 'd9';
    c.reassignReason = 'sick';
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.submitReassign();
    expect(notify.error).toHaveBeenCalledWith('bad');
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitReassign();
    expect(notify.error).toHaveBeenLastCalledWith('rides.messages.reassignFailed');
    c.reassignLoading = true;
    c.closeReassignModal();
    expect(c.reassignRideId).toBe('r1');
    c.reassignLoading = false;
    c.closeReassignModal();
    expect(c.reassignRideId).toBeNull();
  });

  it('cancels a ride with the penalty choice', () => {
    fixture.detectChanges();
    c.openCancelModal('r1');
    c.submitCancel();
    expect(api.post).not.toHaveBeenCalled();
    c.cancelReason = 'no show';
    c.cancelApplyPenalty = true;
    c.submitCancel();
    expect(api.post).toHaveBeenLastCalledWith('/admin/rides/r1/cancel', { reason: 'no show', applyPenalty: true });
    expect(notify.success).toHaveBeenCalledWith('rides.messages.cancelSuccess');
    expect(c.cancelRideId).toBeNull();
    c.openCancelModal('r1');
    c.cancelReason = 'x';
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad' } })));
    c.submitCancel();
    expect(notify.error).toHaveBeenCalledWith('bad');
    api.post.mockReturnValue(throwError(() => ({})));
    c.submitCancel();
    expect(notify.error).toHaveBeenLastCalledWith('rides.messages.cancelFailed');
    c.cancelLoading = true;
    c.closeCancelModal();
    expect(c.cancelRideId).toBe('r1');
    c.cancelLoading = false;
    c.closeCancelModal();
    expect(c.cancelRideId).toBeNull();
  });

  it('shows actions only with their privileges', () => {
    fixture.detectChanges();
    redraw();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.bi-filetype-csv')).not.toBeNull();
    access.grant([]);
    redraw();
    expect(el.querySelector('.bi-filetype-csv')).toBeNull();
    access.grant(['ADMIN_RIDE_EXPORT']);
    redraw();
    expect(el.querySelector('.bi-filetype-csv')).not.toBeNull();
  });
});

describe('RideDetailPage', () => {
  const api = { get: vi.fn() };
  const errors = { messageFor: vi.fn() };
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let fixture: ComponentFixture<RideDetailPage>;
  let c: RideDetailPage;

  beforeEach(async () => {
    params = new BehaviorSubject(convertToParamMap({ id: 'r-1' }));
    api.get.mockReset().mockReturnValue(of(ride('r-1', { driverId: 'd1', cancelReason: 'x', cancelledBy: 'admin', surgeMultiplier: 2 })));
    errors.messageFor.mockReset().mockReturnValue('friendly');
    await TestBed.configureTestingModule({
      declarations: [RideDetailPage],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ApiErrorService, useValue: errors },
        { provide: ActivatedRoute, useValue: { paramMap: params.asObservable() } },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: new PrivilegeStub() },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(RideDetailPage);
    c = fixture.componentInstance;
  });

  afterEach(() => fixture.destroy());

  it('loads the ride from the route id and renders it', () => {
    fixture.detectChanges();
    expect(api.get).toHaveBeenCalledWith('/admin/rides/r-1');
    expect(c.rideId).toBe('r-1');
    expect(c.ride?.id).toBe('r-1');
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('admin');
  });

  it('reloads when the id changes and on demand, ignoring a missing id', () => {
    fixture.detectChanges();
    params.next(convertToParamMap({ id: 'r-2' }));
    expect(api.get).toHaveBeenLastCalledWith('/admin/rides/r-2');
    c.load();
    expect(api.get).toHaveBeenCalledTimes(3);
    api.get.mockClear();
    params.next(convertToParamMap({}));
    expect(c.rideId).toBe('');
    expect(c.ride).toBeNull();
    expect(api.get).not.toHaveBeenCalled();
  });

  it('reports not found for a 404', () => {
    api.get.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    fixture.detectChanges();
    expect(c.notFound).toBe(true);
    expect(c.errorMessage).toBe('');
    expect(c.loading).toBe(false);
  });

  it('shows a friendly message for other failures and recovers on refresh', () => {
    api.get.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    fixture.detectChanges();
    expect(c.notFound).toBe(false);
    expect(c.errorMessage).toBe('friendly');
    expect(errors.messageFor).toHaveBeenCalledWith(expect.any(HttpErrorResponse), 'rides.detail.loadFailed');
    api.get.mockReturnValue(of(ride('r-1')));
    c.load();
    expect(c.errorMessage).toBe('');
    expect(c.ride?.id).toBe('r-1');
    api.get.mockReturnValue(throwError(() => new Error('plain')));
    c.load();
    expect(c.notFound).toBe(false);
    expect(c.errorMessage).toBe('friendly');
  });

  it('drops an in-flight load when a newer one starts and stops after destroy', () => {
    const first = new Subject<Ride>();
    api.get.mockReturnValueOnce(first.asObservable());
    fixture.detectChanges();
    api.get.mockReturnValue(of(ride('r-1', { vehicleType: 'Bike' })));
    c.load();
    first.next(ride('r-1', { vehicleType: 'Stale' }));
    expect(c.ride?.vehicleType).toBe('Bike');
    fixture.destroy();
    api.get.mockClear();
    params.next(convertToParamMap({ id: 'r-9' }));
    expect(api.get).not.toHaveBeenCalled();
  });

  it('has partial helper type sanity', () => {
    expect(partial<Ride>({ id: 'x' }).id).toBe('x');
  });
});
