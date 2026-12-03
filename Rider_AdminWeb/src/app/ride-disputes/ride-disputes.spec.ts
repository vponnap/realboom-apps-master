import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogData, RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PageView } from '../shared/models/api-envelopes.models';
import { PrivilegeStub, pageOf, partial } from '../../testing/component-test.helpers';
import { ApiErrorService } from '../shared/services/api-error.service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { RideDisputes } from './ride-disputes';
import {
  RIDE_DISPUTES_POLL_MS,
  RIDE_DISPUTE_FARE_FIELD,
  RIDE_DISPUTE_NOTE_FIELD,
  RIDE_DISPUTE_NO_VALUE,
  RIDE_DISPUTE_RESOLUTIONS,
  RIDE_DISPUTE_UPDATE_PRIVILEGE,
  ResolutionConfig,
} from './ride-disputes.constants';
import { DisputedRide } from './ride-disputes.models';
import { RideDisputesService } from './ride-disputes.service';

const ride = (id: string, over: Partial<DisputedRide> = {}): DisputedRide =>
  partial<DisputedRide>({
    id, status: 'RIDE_COMPLETED', cityCode: 'BLR', vehicleType: 'AUTO', customerId: 'c1', driverId: 'd1', pickupAddress: 'A', dropAddress: 'B',
    pickupLat: 12.9, pickupLng: 77.5, dropLat: 12.9716, dropLng: 77.5946, actualDropLat: 12.9716, actualDropLng: 77.6046,
    estimatedFare: { code: 'INR', value: 180 }, finalFare: null, waitingCharge: { code: 'INR', value: 6 }, paymentMethod: 'CASH', paymentStatus: 'PENDING', disputeStatus: 'OPEN',
    disputeReason: 'EARLY_DROP_TIMEOUT', disputeOpenedAt: '2026-11-08T09:00:00Z', disputeResolvedAt: null, disputeResolvedBy: null,
    disputeNote: null, earlyDropRequestedAt: '2026-11-08T08:55:00Z', createdAt: '2026-11-08T08:00:00Z', arrivedAtPickupAt: null,
    startedAt: null, completedAt: null, ...over,
  });

const config = (resolution: string): ResolutionConfig => RIDE_DISPUTE_RESOLUTIONS.find((c) => c.resolution === resolution) as ResolutionConfig;

describe('RideDisputes', () => {
  const service = { list: vi.fn(), resolve: vi.fn() };
  const errors = { messageFor: vi.fn(), notify: vi.fn() };
  const notifier = { success: vi.fn(), error: vi.fn() };
  const dialogs = { form: vi.fn() };
  const tz = { formatLocale: vi.fn(), effectiveTimezone: () => 'Asia/Kolkata', formatDateTime: () => '' };
  let privileges: PrivilegeStub;

  function configure(granted: string[]): void {
    privileges = new PrivilegeStub(granted);
    TestBed.configureTestingModule({
      declarations: [RideDisputes],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: RideDisputesService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: AppDialogService, useValue: dialogs },
        { provide: RouTimezoneService, useValue: tz },
        { provide: RouPrivilegeAccessService, useValue: privileges },
      ],
    });
  }

  function create(granted: string[] = [RIDE_DISPUTE_UPDATE_PRIVILEGE]): RideDisputes {
    configure(granted);
    const c = TestBed.runInInjectionContext(() => new RideDisputes());
    c.ngOnInit();
    return c;
  }

  beforeEach(() => {
    vi.useFakeTimers();
    service.list.mockReset().mockReturnValue(of(pageOf([ride('r1'), ride('r2', { disputeStatus: 'RESOLVED_ACCEPTED' })], 30)));
    service.resolve.mockReset().mockReturnValue(of(ride('r1', { disputeStatus: 'RESOLVED_ACCEPTED' })));
    errors.messageFor.mockReset().mockReturnValue('boom');
    errors.notify.mockReset();
    notifier.success.mockReset();
    notifier.error.mockReset();
    dialogs.form.mockReset().mockReturnValue(of({ [RIDE_DISPUTE_NOTE_FIELD]: '  fine  ' }));
    tz.formatLocale.mockReset().mockImplementation((v: unknown) => `t:${String(v)}`);
  });
  afterEach(() => vi.useRealTimers());

  it('loads the open queue first and keeps the totals', () => {
    const c = create();
    expect(service.list).toHaveBeenCalledWith('OPEN', 1, c.pageSize);
    expect(c.rows.map((r) => r.id)).toEqual(['r1', 'r2']);
    expect(c.total).toBe(30);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).toBeInstanceOf(Date);
    c.ngOnDestroy();
  });

  it('polls silently, but not while a dialog is open or a save runs, and stops on destroy', () => {
    const c = create();
    service.list.mockClear();
    vi.advanceTimersByTime(RIDE_DISPUTES_POLL_MS);
    expect(service.list).toHaveBeenCalledTimes(1);
    c.busy = true;
    vi.advanceTimersByTime(RIDE_DISPUTES_POLL_MS);
    c.busy = false;
    c.saving = true;
    vi.advanceTimersByTime(RIDE_DISPUTES_POLL_MS);
    expect(service.list).toHaveBeenCalledTimes(1);
    c.saving = false;
    c.ngOnDestroy();
    vi.advanceTimersByTime(RIDE_DISPUTES_POLL_MS * 2);
    expect(service.list).toHaveBeenCalledTimes(1);
  });

  it('shows the error text when loading fails; a silent reload keeps the loading flag off', () => {
    service.list.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('boom');
    expect(errors.messageFor).toHaveBeenCalledWith(expect.any(Error), 'adminRideDisputes.loadError');
    c.load(true);
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('drops a stale answer when a newer load starts', () => {
    const first = new Subject<PageView<DisputedRide>>();
    service.list.mockReturnValueOnce(first);
    const c = create();
    service.list.mockReturnValue(of(pageOf([ride('fresh')])));
    c.load();
    first.next(pageOf([ride('stale')]));
    expect(c.rows.map((r) => r.id)).toEqual(['fresh']);
    c.ngOnDestroy();
  });

  it('filters reset the page and the drawer; paging and sizing reload; an empty status means OPEN', () => {
    const c = create();
    c.open(c.rows[0]);
    c.page = 3;
    c.status = 'RESOLVED_REFUNDED';
    c.onFilter();
    expect(c.page).toBe(1);
    expect(c.selected).toBeNull();
    expect(service.list).toHaveBeenLastCalledWith('RESOLVED_REFUNDED', 1, c.pageSize);
    c.onPage(2);
    expect(service.list).toHaveBeenLastCalledWith('RESOLVED_REFUNDED', 2, c.pageSize);
    c.onPageSize(50);
    expect(service.list).toHaveBeenLastCalledWith('RESOLVED_REFUNDED', 1, 50);
    c.status = '';
    c.load();
    expect(service.list).toHaveBeenLastCalledWith('OPEN', 1, 50);
    c.ngOnDestroy();
  });

  it('keeps the drawer ride in step with a refresh, and keeps it when it left the page', () => {
    const c = create();
    c.open(c.rows[0]);
    service.list.mockReturnValue(of(pageOf([ride('r1', { finalFare: { code: 'INR', value: 99 } })])));
    c.load(true);
    expect(c.selected?.finalFare).toEqual({ code: 'INR', value: 99 });
    service.list.mockReturnValue(of(pageOf([ride('other')])));
    c.load(true);
    expect(c.selected?.id).toBe('r1');
    c.closeDrawer();
    expect(c.selected).toBeNull();
    c.ngOnDestroy();
  });

  it('accepts with the trimmed note, toasts, updates the drawer and reloads', () => {
    const c = create();
    c.open(c.rows[0]);
    service.list.mockClear();
    // the drawer shows the ride RideService returned; the reload that follows keeps it in step
    service.list.mockReturnValue(of(pageOf([ride('r1', { disputeStatus: 'RESOLVED_ACCEPTED' })])));
    c.resolve(c.rows[0], config('ACCEPT'));
    const data = dialogs.form.mock.calls[0][0] as RouAppDialogData;
    expect(data.fields?.map((f) => f.key)).toEqual([RIDE_DISPUTE_NOTE_FIELD]);
    expect(data.variant).toBe('primary');
    expect(service.resolve).toHaveBeenCalledWith('r1', { resolution: 'ACCEPT', note: 'fine' });
    expect(notifier.success).toHaveBeenCalledWith('adminRideDisputes.toast.accepted');
    expect(c.selected?.disputeStatus).toBe('RESOLVED_ACCEPTED');
    expect(service.list).toHaveBeenCalledTimes(1);
    expect(c.saving).toBe(false);
    expect(c.busy).toBe(false);
    c.ngOnDestroy();
  });

  it('adjust asks for the fare (prefilled with the charged fare) and sends it rounded', () => {
    dialogs.form.mockReturnValue(of({ [RIDE_DISPUTE_FARE_FIELD]: '120.456', [RIDE_DISPUTE_NOTE_FIELD]: 'agreed' }));
    const c = create();
    c.resolve(c.rows[0], config('ADJUST'));
    const data = dialogs.form.mock.calls[0][0] as RouAppDialogData;
    expect(data.fields?.[0]).toEqual(expect.objectContaining({ key: RIDE_DISPUTE_FARE_FIELD, type: 'number', min: 0, required: true, value: '180.00' }));
    expect(service.resolve).toHaveBeenCalledWith('r1', { resolution: 'ADJUST', finalFare: { code: 'INR', value: 120.46 }, note: 'agreed' });
    expect(notifier.success).toHaveBeenCalledWith('adminRideDisputes.toast.adjusted');
    c.ngOnDestroy();
  });

  it('adjust on a ride without any fare starts with an empty fare field', () => {
    service.list.mockReturnValue(of(pageOf([ride('r9', { estimatedFare: null })])));
    dialogs.form.mockReturnValue(of(null));
    const c = create();
    c.resolve(c.rows[0], config('ADJUST'));
    expect((dialogs.form.mock.calls[0][0] as RouAppDialogData).fields?.[0].value).toBe('');
    c.ngOnDestroy();
  });

  it('rejects a bad fare or note before calling the server', () => {
    const c = create();
    dialogs.form.mockReturnValue(of({ [RIDE_DISPUTE_FARE_FIELD]: '-1', [RIDE_DISPUTE_NOTE_FIELD]: 'x' }));
    c.resolve(c.rows[0], config('ADJUST'));
    expect(notifier.error).toHaveBeenLastCalledWith('adminRideDisputes.errors.invalidFare');
    dialogs.form.mockReturnValue(of({ [RIDE_DISPUTE_FARE_FIELD]: 'abc', [RIDE_DISPUTE_NOTE_FIELD]: 'x' }));
    c.resolve(c.rows[0], config('ADJUST'));
    expect(notifier.error).toHaveBeenLastCalledWith('adminRideDisputes.errors.invalidFare');
    dialogs.form.mockReturnValue(of({ [RIDE_DISPUTE_NOTE_FIELD]: '   ' }));
    c.resolve(c.rows[0], config('REFUND'));
    expect(notifier.error).toHaveBeenLastCalledWith('adminRideDisputes.errors.noteRequired');
    dialogs.form.mockReturnValue(of({}));
    c.resolve(c.rows[0], config('REFUND'));
    expect(notifier.error).toHaveBeenLastCalledWith('adminRideDisputes.errors.noteRequired');
    dialogs.form.mockReturnValue(of({ [RIDE_DISPUTE_NOTE_FIELD]: 'x'.repeat(501) }));
    c.resolve(c.rows[0], config('REFUND'));
    expect(notifier.error).toHaveBeenLastCalledWith('adminRideDisputes.errors.noteTooLong');
    expect(service.resolve).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('does nothing when the dialog is cancelled', () => {
    dialogs.form.mockReturnValue(of(null));
    const c = create();
    c.resolve(c.rows[0], config('REFUND'));
    expect((dialogs.form.mock.calls[0][0] as RouAppDialogData).variant).toBe('danger');
    expect(service.resolve).not.toHaveBeenCalled();
    expect(c.busy).toBe(false);
    c.ngOnDestroy();
  });

  it('a failed decision is reported through the error service and the list reloads', () => {
    service.resolve.mockReturnValue(throwError(() => new Error('409')));
    const c = create();
    service.list.mockClear();
    c.resolve(c.rows[0], config('REFUND'));
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminRideDisputes.errors.resolve');
    expect(c.saving).toBe(false);
    expect(service.list).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('a resolved ride, a running save or an open dialog block another decision', () => {
    const c = create();
    c.resolve(c.rows[1], config('ACCEPT'));
    c.saving = true;
    c.resolve(c.rows[0], config('ACCEPT'));
    c.saving = false;
    c.busy = true;
    c.resolve(c.rows[0], config('ACCEPT'));
    expect(dialogs.form).not.toHaveBeenCalled();
    expect(c.isOpen(null)).toBe(false);
    c.ngOnDestroy();
  });

  it('a view-only user (no RIDE_DISPUTE_UPDATE) cannot resolve', () => {
    const c = create([]);
    expect(c.canResolve).toBe(false);
    c.resolve(c.rows[0], config('ACCEPT'));
    expect(dialogs.form).not.toHaveBeenCalled();
    expect(service.resolve).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('labels fall back to the raw code and an empty value to the dash', () => {
    const c = create();
    // no texts are loaded in the test, so a known code also falls back to itself
    expect(c.statusLabel('OPEN')).toBe('OPEN');
    expect(c.statusLabel('NEW_CODE')).toBe('NEW_CODE');
    expect(c.statusLabel(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(c.reasonLabel('SOMETHING')).toBe('SOMETHING');
    expect(c.reasonLabel(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(c.paymentLabel('BNPL')).toBe('BNPL');
    expect(c.paymentLabel(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(c.statusTone('OPEN')).toBe('danger');
    expect(c.statusTone('X')).toBe('neutral');
    expect(c.formatDate(null)).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(c.formatDate('2026-11-08T09:00:00Z')).toBe('t:2026-11-08T09:00:00Z');
    tz.formatLocale.mockReturnValue('');
    expect(c.formatDate('garbage')).toBe(RIDE_DISPUTE_NO_VALUE);
    c.ngOnDestroy();
  });

  it('builds the cells, the drawer rows, the timeline and the map link', () => {
    const c = create();
    const r = ride('r1', { finalFare: { code: 'INR', value: 150 }, cityCode: null, customerId: null, driverId: null });
    const cell = (key: keyof DisputedRide): string => c.columns.find((col) => col.key === key)?.render?.(r) ?? '';
    expect(cell('id')).toBe('r1');
    expect(cell('cityCode')).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(cell('customerId')).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(cell('driverId')).toBe(RIDE_DISPUTE_NO_VALUE);
    expect(cell('actualDropLat')).toMatch(/km$/);
    expect(cell('disputeReason')).toBe('EARLY_DROP_TIMEOUT');
    expect(cell('estimatedFare')).toBe('₹180.00 / ₹150.00');
    expect(cell('waitingCharge')).toBe('₹6.00');
    expect(cell('paymentMethod')).toBe('CASH');
    expect(cell('disputeOpenedAt')).toBe('t:2026-11-08T09:00:00Z');
    expect(cell('disputeStatus')).toBe('OPEN');
    expect(c.columns.every((col) => col.label.startsWith('adminRideDisputes.cols.'))).toBe(true);

    const items = c.detailItems(r);
    expect(items.find((i) => i.labelKey === 'adminRideDisputes.detail.rideId')).toEqual(expect.objectContaining({ value: 'r1', copyable: true }));
    expect(items.find((i) => i.labelKey === 'adminRideDisputes.detail.disputeStatus')?.tone).toBe('danger');
    expect(items.find((i) => i.labelKey === 'adminRideDisputes.detail.finalFare')?.value).toBe('₹150.00');
    expect(c.timeline(r).map((s) => s.labelKey)).toEqual([
      'adminRideDisputes.timeline.requested', 'adminRideDisputes.timeline.earlyDrop', 'adminRideDisputes.timeline.disputeOpened',
    ]);
    expect(c.mapUrl(r)).toContain('origin=12.9716,77.5946');
    c.ngOnDestroy();
  });

  describe('rendered drawer', () => {
    function render(granted: string[]): HTMLElement {
      configure(granted);
      const fixture = TestBed.createComponent(RideDisputes);
      fixture.componentInstance.open(ride('r1'));
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    }
    const actionLabels = (el: HTMLElement): string[] =>
      Array.from(el.querySelectorAll('app-side-drawer button')).map((b) => (b.textContent ?? '').trim());

    it('shows Accept, Adjust and Waive to a user holding RIDE_DISPUTE_UPDATE', () => {
      const el = render([RIDE_DISPUTE_UPDATE_PRIVILEGE]);
      expect(actionLabels(el)).toEqual(['adminRideDisputes.actions.accept', 'adminRideDisputes.actions.adjust', 'adminRideDisputes.actions.refund']);
      expect(el.querySelector('a[href^="https://www.google.com/maps/dir/"]')).not.toBeNull();
    });

    it('shows no decision buttons to a view-only user', () => {
      const el = render(['RIDE_DISPUTE_LIST']);
      expect(actionLabels(el)).toEqual([]);
    });
  });
});
