import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, rouAmountOrNull, rouAmountValue } from 'rou-shared-lib';
import { endOfDayIso, isRangeInverted, startOfDayIso } from './rides-date-range.util';
import { environment } from '../../environments/environment';
import { ApiService } from '../shared/services/api-service';
import { ApiErrorService } from '../shared/services/api-error.service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { NotificationService } from '../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS } from '../shared/ui/ui.constants';
import {
  RIDES_REFRESH_INTERVAL_MS,
  RIDE_NO_VALUE,
  RIDE_STATUS_CANCELLED,
  RIDE_STATUS_COMPLETED,
  RIDE_STATUS_FILTER_OPTIONS,
  RIDE_STATUS_IN_PROGRESS,
  RIDE_STATUS_SCHEDULED,
  RIDE_STAT_CARDS,
  RIDE_TABLE_COLUMNS,
  RIDE_VEHICLE_TYPE_FILTER_OPTIONS,
  RideStatField,
  normaliseRideStatus,
} from './rides.constants';
import { Ride, RidesResponse } from './rides.models';
import { RidesViewService } from './rides-view.service';

@Component({
  selector: 'app-rides',
  templateUrl: './rides.html',
  styleUrl: './rides.scss',
  standalone: false,
})
export class Rides implements OnInit, OnDestroy {
  rides: Ride[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  isLoading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  private refreshTimer: ReturnType<typeof setInterval> | null = null;

  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly statusOptions = RIDE_STATUS_FILTER_OPTIONS;
  columns: RouCommonTableColumn<Ride>[] = [];
  readonly vehicleTypeOptions = RIDE_VEHICLE_TYPE_FILTER_OPTIONS;

  filterForm!: FormGroup;

  // Action modal state
  forceCompleteRideId: string | null = null;
  reassignRideId: string | null = null;
  cancelRideId: string | null = null;

  // Action form state
  forceCompleteReason = '';
  forceCompleteOverrideFare = '';
  /** Currency of the override fare being entered (the ride's own). */
  forceCompleteCurrency = '';
  forceCompleteLoading = false;

  reassignNewDriverId = '';
  reassignReason = '';
  reassignLoading = false;

  cancelReason = '';
  cancelApplyPenalty = false;
  cancelLoading = false;

  private readonly envelope = inject(EnvelopeHttpService);
  private readonly apiErrors = inject(ApiErrorService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  /** Status, money and date formatting shared with the ride page. */
  readonly view = inject(RidesViewService);

  exporting = false;

  feeRideId: string | null = null;
  /** Currency of the fee being entered (the ride's own). */
  feeCurrency = '';
  feeAmount = '';
  feeReason = '';
  feeLoading = false;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.filterForm = this.fb.group({
      status: [''],
      city: [''],
      vehicle_type: [''],
      driver_id: [''],
      user_id: [''],
      from: [''],
      to: [''],
    });
    this.loadRides();
    this.refreshTimer = setInterval(() => {
      if (!this.isLoading) this.loadRides(true);
    }, RIDES_REFRESH_INTERVAL_MS);
  }

  /** True while the chosen start day is after the end day; the search is blocked until it is fixed. */
  get dateRangeInvalid(): boolean {
    const fv = this.filterForm?.value;
    return isRangeInverted(fv?.from, fv?.to);
  }

  ngOnDestroy(): void {
    if (this.refreshTimer !== null) clearInterval(this.refreshTimer);
  }

  /**
   * Loads the current page. The periodic refresh passes `silent` so the table does not flash a loading state, and a
   * failed background refresh keeps the rows on screen instead of replacing them with an error.
   */
  loadRides(silent = false): void {
    if (!silent) {
      this.isLoading = true;
      this.hasError = false;
    }

    const fv = this.filterForm.value;
    const params: Record<string, any> = { page: this.page - 1, size: this.pageSize };
    if (fv.status) params['status'] = fv.status;
    if (fv.city) params['city'] = fv.city;
    if (fv.vehicle_type) params['vehicle_type'] = fv.vehicle_type;
    if (fv.driver_id) params['driver_id'] = fv.driver_id;
    if (fv.user_id) params['user_id'] = fv.user_id;
    const from = startOfDayIso(fv.from);
    const to = endOfDayIso(fv.to);
    if (from) params['from'] = from;
    if (to) params['to'] = to;

    this.api.get<RidesResponse>('/admin/rides', params)
      .pipe(finalize(() => this.finishLoading('isLoading')))
      .subscribe({
      next: (data) => {
        this.rides = data.content ?? [];
        this.total = data.totalElements ?? this.rides.length;
        this.hasError = false;
        this.lastUpdated = new Date();
      },
      error: () => {
        if (silent) return;
        this.hasError = true;
        this.notify.error(this.translate.instant('rides.messages.fetchFailed'));
      },
    });
  }

  applyFilters(): void {
    if (this.dateRangeInvalid) {
      this.notify.error(this.translate.instant('adminShared.validation.dateOrder'));
      return;
    }
    this.page = 1;
    this.loadRides();
  }

  clearFilters(): void {
    this.filterForm.reset({
      status: '',
      city: '',
      vehicle_type: '',
      driver_id: '',
      user_id: '',
      from: '',
      to: '',
    });
    this.page = 1;
    this.loadRides();
  }

  /** The status tab currently selected ('' = all). */
  get activeStatus(): string {
    return this.filterForm?.value?.status ?? '';
  }

  selectStatus(status: string): void {
    this.filterForm.patchValue({ status });
    this.applyFilters();
  }

  get inProgressCount(): number {
    return this.countOf(RIDE_STATUS_IN_PROGRESS);
  }
  get completedCount(): number {
    return this.countOf(RIDE_STATUS_COMPLETED);
  }
  get cancelledCount(): number {
    return this.countOf(RIDE_STATUS_CANCELLED);
  }

  /** Headline tiles: the overall total from the server plus per-status counts of the page on screen. */
  get statCards(): RouStatCardItem[] {
    const values: Record<RideStatField, number> = {
      total: this.total,
      inProgress: this.inProgressCount,
      completed: this.completedCount,
      cancelled: this.cancelledCount,
    };
    return RIDE_STAT_CARDS.map(card => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  private countOf(status: string): number {
    return this.rides.filter(r => normaliseRideStatus(r.status) === status).length;
  }

  /** Column headings and the plain-text cell renderers of the rides table. */
  private buildColumns(): RouCommonTableColumn<Ride>[] {
    const renderers: Record<string, (ride: Ride) => string> = {
      id: ride => this.view.shortId(ride.id),
      createdAt: ride => this.view.formatDate(ride.createdAt),
      'user.name': ride => `${this.passengerLabel(ride)} · ${this.driverLabel(ride)}`,
      pickupAddress: ride => `${ride.pickupAddress || RIDE_NO_VALUE} → ${ride.dropAddress || RIDE_NO_VALUE}`,
      vehicleType: ride => this.vehicleLabel(ride),
      totalFare: ride => this.fareLabel(ride),
      status: ride => this.view.statusLabel(ride.status),
    };
    return RIDE_TABLE_COLUMNS.map(col => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private passengerLabel(ride: Ride): string {
    return ride.user?.name || ride.userId || this.translate.instant('rides.table.unknown');
  }

  private driverLabel(ride: Ride): string {
    if (ride.driver?.name) return ride.driver.name;
    return ride.driverId ? this.view.shortId(ride.driverId) : this.translate.instant('rides.table.unassigned');
  }

  private fareLabel(ride: Ride): string {
    const fare = this.view.formatFare(ride.totalFare);
    if ((rouAmountValue(ride.tipAmount) ?? 0) > 0) {
      return `${fare} (${this.translate.instant('rides.table.tip')} ${this.view.formatFare(ride.tipAmount)})`;
    }
    return fare;
  }

  onPage(page: number): void {
    if (page === this.page) return;
    this.page = page;
    this.loadRides();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.loadRides();
  }

  /** Opens the ride on its own page (a child route of this screen). */
  openDetail(ride: Ride): void {
    void this.router.navigate([ride.id], { relativeTo: this.route });
  }

  vehicleLabel(ride: Ride): string {
    return ride.vehicleType || RIDE_NO_VALUE;
  }

  /** True for a ride that is on the road (the actions menu offers force-complete, reassign and cancel). */
  isLive(ride: Ride): boolean {
    return normaliseRideStatus(ride.status) === RIDE_STATUS_IN_PROGRESS;
  }

  isScheduled(ride: Ride): boolean {
    return normaliseRideStatus(ride.status) === RIDE_STATUS_SCHEDULED;
  }

  isCancelled(ride: Ride): boolean {
    return normaliseRideStatus(ride.status) === RIDE_STATUS_CANCELLED;
  }

  // Action select handler
  onActionChange(rideId: string, action: string, selectEl: HTMLSelectElement): void {
    selectEl.value = '';
    if (action === 'force_complete') {
      this.openForceCompleteModal(rideId);
    } else if (action === 'reassign') {
      this.openReassignModal(rideId);
    } else if (action === 'cancel') {
      this.openCancelModal(rideId);
    }
  }

  /** Downloads the rides matching the current filters (the server caps the file at 5000 rows). */
  exportCsv(): void {
    if (this.exporting) return;
    if (this.dateRangeInvalid) {
      this.notify.error(this.translate.instant('adminShared.validation.dateOrder'));
      return;
    }
    this.exporting = true;
    const fv = this.filterForm.value;
    const params: Record<string, string> = {};
    if (fv.status) params['status'] = fv.status;
    if (fv.vehicle_type) params['vehicle_type'] = fv.vehicle_type;
    if (fv.driver_id) params['driver_id'] = fv.driver_id;
    if (fv.user_id) params['user_id'] = fv.user_id;
    const from = startOfDayIso(fv.from);
    const to = endOfDayIso(fv.to);
    if (from) params['from'] = from;
    if (to) params['to'] = to;
    this.envelope
      .download(`${environment.adminApiUrl}/admin/rides/export`, 'rides.csv', params)
      .pipe(finalize(() => { this.exporting = false; this.cdr.detectChanges(); }))
      .subscribe({
        error: (err: unknown) => this.apiErrors.notify(err, 'rides.messages.exportFailed'),
      });
  }

  // Cancellation-fee override modal
  openFeeModal(ride: Ride): void {
    this.feeRideId = ride.id;
    this.feeCurrency = this.view.rideCurrency(ride);
    this.feeAmount = '';
    this.feeReason = '';
    this.feeLoading = false;
  }

  closeFeeModal(): void {
    if (this.feeLoading) return;
    this.feeRideId = null;
  }

  get feeAmountValid(): boolean {
    const n = Number(this.feeAmount);
    return this.feeAmount.trim() !== '' && Number.isFinite(n) && n >= 0;
  }

  submitFee(): void {
    if (!this.feeAmountValid || !this.feeReason.trim() || this.feeLoading) return;
    this.feeLoading = true;
    const payload = { fee: rouAmountOrNull(Number(this.feeAmount), this.feeCurrency), reason: this.feeReason.trim() };
    this.api.post<unknown>(`/admin/rides/${this.feeRideId}/cancellation-fee`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('rides.messages.feeSuccess'));
        this.feeLoading = false;
        this.closeFeeModal();
        this.cdr.detectChanges();
        this.loadRides();
      },
      error: (err: { error?: { detail?: string } }) => {
        this.feeLoading = false;
        this.notify.error(err.error?.detail || this.translate.instant('rides.messages.feeFailed'));
        this.cdr.detectChanges();
      },
    });
  }

  // Force Complete Modal
  openForceCompleteModal(rideId: string): void {
    this.forceCompleteRideId = rideId;
    this.forceCompleteCurrency = this.view.rideCurrency(this.rides.find((r) => r.id === rideId));
    this.forceCompleteReason = '';
    this.forceCompleteOverrideFare = '';
    this.forceCompleteLoading = false;
  }

  closeForceCompleteModal(): void {
    if (this.forceCompleteLoading) return;
    this.forceCompleteRideId = null;
  }

  submitForceComplete(): void {
    if (!this.forceCompleteReason.trim() || this.forceCompleteLoading) return;
    this.forceCompleteLoading = true;
    const payload: any = { reason: this.forceCompleteReason };
    if (this.forceCompleteOverrideFare) {
      payload['overrideFare'] = rouAmountOrNull(parseFloat(this.forceCompleteOverrideFare), this.forceCompleteCurrency);
    }
    this.api.post<any>(`/admin/rides/${this.forceCompleteRideId}/force-complete`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('rides.messages.forceCompleteSuccess'));
        this.forceCompleteLoading = false;
        this.closeForceCompleteModal();
        this.cdr.detectChanges();
        this.loadRides();
      },
      error: (err: any) => {
        this.forceCompleteLoading = false;
        const msg = err.error?.detail || this.translate.instant('rides.messages.forceCompleteFailed');
        this.notify.error(msg);
        this.cdr.detectChanges();
      },
    });
  }

  // Reassign Modal
  openReassignModal(rideId: string): void {
    this.reassignRideId = rideId;
    this.reassignNewDriverId = '';
    this.reassignReason = '';
    this.reassignLoading = false;
  }

  closeReassignModal(): void {
    if (this.reassignLoading) return;
    this.reassignRideId = null;
  }

  submitReassign(): void {
    if (!this.reassignNewDriverId.trim() || !this.reassignReason.trim() || this.reassignLoading) return;
    this.reassignLoading = true;
    const payload = { newDriverId: this.reassignNewDriverId, reason: this.reassignReason };
    this.api.post<any>(`/admin/rides/${this.reassignRideId}/reassign`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('rides.messages.reassignSuccess'));
        this.reassignLoading = false;
        this.closeReassignModal();
        this.cdr.detectChanges();
        this.loadRides();
      },
      error: (err: any) => {
        this.reassignLoading = false;
        const msg = err.error?.detail || this.translate.instant('rides.messages.reassignFailed');
        this.notify.error(msg);
        this.cdr.detectChanges();
      },
    });
  }

  // Cancel Modal
  openCancelModal(rideId: string): void {
    this.cancelRideId = rideId;
    this.cancelReason = '';
    this.cancelApplyPenalty = false;
    this.cancelLoading = false;
  }

  closeCancelModal(): void {
    if (this.cancelLoading) return;
    this.cancelRideId = null;
  }

  submitCancel(): void {
    if (!this.cancelReason.trim() || this.cancelLoading) return;
    this.cancelLoading = true;
    const payload = { reason: this.cancelReason, applyPenalty: this.cancelApplyPenalty };
    this.api.post<any>(`/admin/rides/${this.cancelRideId}/cancel`, payload).subscribe({
      next: () => {
        this.notify.success(this.translate.instant('rides.messages.cancelSuccess'));
        this.cancelLoading = false;
        this.closeCancelModal();
        this.cdr.detectChanges();
        this.loadRides();
      },
      error: (err: any) => {
        this.cancelLoading = false;
        const msg = err.error?.detail || this.translate.instant('rides.messages.cancelFailed');
        this.notify.error(msg);
        this.cdr.detectChanges();
      },
    });
  }

  private finishLoading(flag: 'isLoading'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }
}
