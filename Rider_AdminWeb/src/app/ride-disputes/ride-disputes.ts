import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import {
  RouAppDialogField, RouCommonTableColumn, RouPrivilegeAccessService, RouTimezoneService, rouAmountOrNull, rouAmountValue, rouCurrencyDecimals, rouEditableAmount,
  rouRoundAmount,
} from 'rou-shared-lib';
import { Subject, interval } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../shared/services/api-error.service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS, KeyValueItem, StatusTone, statusTone } from '../shared/ui/ui.constants';
import { formatAdminDateTime } from '../shared/utils/admin-date.helpers';
import {
  RIDE_DISPUTES_POLL_MS,
  RIDE_DISPUTE_FARE_FIELD,
  RIDE_DISPUTE_NOTE_FIELD,
  RIDE_DISPUTE_NOTE_MAX,
  RIDE_DISPUTE_NO_VALUE,
  RIDE_DISPUTE_OPEN,
  RIDE_DISPUTE_REASON_LABEL_KEYS,
  RIDE_DISPUTE_RESOLUTIONS,
  RIDE_DISPUTE_STATUSES,
  RIDE_DISPUTE_STATUS_LABEL_KEYS,
  RIDE_DISPUTE_STATUS_TONES,
  RIDE_DISPUTE_TABLE_COLUMNS,
  RIDE_DISPUTE_UPDATE_PRIVILEGE,
  RIDE_PAYMENT_METHOD_LABEL_KEYS,
  ResolutionConfig,
} from './ride-disputes.constants';
import { chargedFare, disputeCurrency, dropGapMetres, dropMapUrl, formatDistance, formatFare, timelineSteps } from './ride-disputes.helpers';
import { DisputeTimelineStep, DisputedRide, ResolveDisputeRequest } from './ride-disputes.models';
import { RideDisputesService } from './ride-disputes.service';

/**
 * Ops queue of early-drop rides under dispute (screen key operations.ride-disputes). Lists the queue by dispute
 * status, shows one ride in a drawer, and lets a user holding RIDE_DISPUTE_UPDATE accept the fare, adjust it or
 * waive it, always with a note.
 */
@Component({
  selector: 'app-ride-disputes',
  standalone: false,
  templateUrl: './ride-disputes.html',
  styleUrl: './ride-disputes.scss',
})
export class RideDisputes implements OnInit, OnDestroy {
  private readonly service = inject(RideDisputesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly dialogs = inject(AppDialogService);
  private readonly translate = inject(TranslateService);
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly statuses = RIDE_DISPUTE_STATUSES;
  readonly resolutions = RIDE_DISPUTE_RESOLUTIONS;
  readonly updatePrivilege = RIDE_DISPUTE_UPDATE_PRIVILEGE;
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly columns: RouCommonTableColumn<DisputedRide>[] = this.buildColumns();
  /** Whether the resolve actions may be shown at all (the template also wraps them in *rouHasPrivilege). */
  readonly canResolve = this.access.can(RIDE_DISPUTE_UPDATE_PRIVILEGE);

  rows: DisputedRide[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  status = RIDE_DISPUTE_OPEN;
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;

  /** Ride shown in the drawer. */
  selected: DisputedRide | null = null;
  /** A resolve dialog is open or its request is running: the background refresh waits. */
  busy = false;
  saving = false;

  ngOnInit(): void {
    this.load();
    interval(RIDE_DISPUTES_POLL_MS)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => {
        if (!this.busy && !this.saving) this.load(true);
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  load(silent = false): void {
    if (!silent) this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list(this.status || RIDE_DISPUTE_OPEN, this.page, this.pageSize)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
          this.lastUpdated = new Date();
          if (this.selected) {
            this.selected = view.items.find((r) => r.id === this.selected?.id) ?? this.selected;
          }
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminRideDisputes.loadError');
        },
      });
  }

  onFilter(): void {
    this.page = 1;
    this.selected = null;
    this.load();
  }

  onPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.load();
  }

  open(ride: DisputedRide): void {
    this.selected = ride;
  }

  closeDrawer(): void {
    this.selected = null;
  }

  isOpen(ride: DisputedRide | null): boolean {
    return ride?.disputeStatus === RIDE_DISPUTE_OPEN;
  }

  /** Asks for the note (and the fare for ADJUST) in a dialog, then sends the decision. */
  resolve(ride: DisputedRide, config: ResolutionConfig): void {
    if (!this.canResolve || !this.isOpen(ride) || this.busy || this.saving) return;
    this.busy = true;
    const t = (key: string, params?: Record<string, string>): string => this.translate.instant(key, params);
    const fields: RouAppDialogField[] = [];
    const currency = disputeCurrency(ride);
    const decimals = rouCurrencyDecimals(currency);
    if (config.resolution === 'ADJUST') {
      fields.push({
        key: RIDE_DISPUTE_FARE_FIELD,
        label: t('adminRideDisputes.dialog.finalFare'),
        type: 'number',
        required: true,
        min: 0,
        value: rouEditableAmount(rouAmountValue(chargedFare(ride)), decimals),
      });
    }
    fields.push({
      key: RIDE_DISPUTE_NOTE_FIELD,
      label: t('adminRideDisputes.dialog.note'),
      type: 'textarea',
      required: true,
      helperText: t('adminRideDisputes.dialog.noteHint', { max: String(RIDE_DISPUTE_NOTE_MAX) }),
    });
    this.dialogs
      .form({
        title: t(config.titleKey),
        message: t(config.messageKey, { ride: ride.id, fare: formatFare(chargedFare(ride)) }),
        icon: config.icon,
        variant: config.variant,
        confirmText: t(config.actionKey),
        cancelText: t('adminShared.buttons.cancel'),
        fields,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe((values) => {
        this.busy = false;
        if (!values) return;
        const note = String(values[RIDE_DISPUTE_NOTE_FIELD] ?? '').trim();
        if (!note) {
          this.notifier.error(t('adminRideDisputes.errors.noteRequired'));
          return;
        }
        if (note.length > RIDE_DISPUTE_NOTE_MAX) {
          this.notifier.error(t('adminRideDisputes.errors.noteTooLong', { max: String(RIDE_DISPUTE_NOTE_MAX) }));
          return;
        }
        const body: ResolveDisputeRequest = { resolution: config.resolution, note };
        if (config.resolution === 'ADJUST') {
          const fare = Number(values[RIDE_DISPUTE_FARE_FIELD]);
          if (!Number.isFinite(fare) || fare < 0) {
            this.notifier.error(t('adminRideDisputes.errors.invalidFare'));
            return;
          }
          body.finalFare = rouAmountOrNull(rouRoundAmount(fare, decimals), currency) ?? undefined;
        }
        this.send(ride, body, config);
      });
  }

  statusLabel(code: string | null): string {
    return code ? this.text(RIDE_DISPUTE_STATUS_LABEL_KEYS[code], code) : RIDE_DISPUTE_NO_VALUE;
  }

  statusTone(code: string | null): StatusTone {
    return statusTone(RIDE_DISPUTE_STATUS_TONES, code);
  }

  reasonLabel(code: string | null): string {
    return code ? this.text(RIDE_DISPUTE_REASON_LABEL_KEYS[code], code) : RIDE_DISPUTE_NO_VALUE;
  }

  paymentLabel(code: string | null): string {
    return code ? this.text(RIDE_PAYMENT_METHOD_LABEL_KEYS[code], code) : RIDE_DISPUTE_NO_VALUE;
  }

  mapUrl(ride: DisputedRide): string | null {
    return dropMapUrl(ride);
  }

  formatDate(iso: string | null): string {
    return iso ? formatAdminDateTime(this.rouTimezone, iso) || RIDE_DISPUTE_NO_VALUE : RIDE_DISPUTE_NO_VALUE;
  }

  timeline(ride: DisputedRide): DisputeTimelineStep[] {
    return timelineSteps(ride);
  }

  /** Label/value rows of the drawer; ids, addresses and notes are API data and shown as received. */
  detailItems(ride: DisputedRide): KeyValueItem[] {
    return [
      { labelKey: 'adminRideDisputes.detail.rideId', value: ride.id, mono: true, copyable: true },
      { labelKey: 'adminRideDisputes.detail.disputeStatus', value: this.statusLabel(ride.disputeStatus), tone: this.statusTone(ride.disputeStatus) },
      { labelKey: 'adminRideDisputes.detail.reason', value: this.reasonLabel(ride.disputeReason) },
      { labelKey: 'adminRideDisputes.detail.city', value: ride.cityCode },
      { labelKey: 'adminRideDisputes.detail.vehicle', value: ride.vehicleType },
      { labelKey: 'adminRideDisputes.detail.customer', value: ride.customerId, mono: true, copyable: true },
      { labelKey: 'adminRideDisputes.detail.driver', value: ride.driverId, mono: true, copyable: true },
      { labelKey: 'adminRideDisputes.detail.pickup', value: ride.pickupAddress },
      { labelKey: 'adminRideDisputes.detail.bookedDrop', value: ride.dropAddress },
      { labelKey: 'adminRideDisputes.detail.dropGap', value: formatDistance(dropGapMetres(ride)) },
      { labelKey: 'adminRideDisputes.detail.estimatedFare', value: formatFare(ride.estimatedFare) },
      { labelKey: 'adminRideDisputes.detail.finalFare', value: formatFare(ride.finalFare) },
      { labelKey: 'adminRideDisputes.detail.waitingCharge', value: formatFare(ride.waitingCharge) },
      { labelKey: 'adminRideDisputes.detail.paymentMethod', value: this.paymentLabel(ride.paymentMethod) },
      { labelKey: 'adminRideDisputes.detail.paymentStatus', value: ride.paymentStatus },
      { labelKey: 'adminRideDisputes.detail.resolvedBy', value: ride.disputeResolvedBy, mono: true },
      { labelKey: 'adminRideDisputes.detail.note', value: ride.disputeNote },
    ];
  }

  private send(ride: DisputedRide, body: ResolveDisputeRequest, config: ResolutionConfig): void {
    this.saving = true;
    this.service
      .resolve(ride.id, body)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (updated) => {
          this.saving = false;
          if (this.selected?.id === ride.id) this.selected = updated ?? null;
          this.notifier.success(this.translate.instant(config.toastKey, { ride: ride.id }));
          this.load(true);
        },
        error: (e: unknown) => {
          this.saving = false;
          this.errors.notify(e, 'adminRideDisputes.errors.resolve');
          this.load(true);
        },
      });
  }

  /** Column headings and cell text. */
  private buildColumns(): RouCommonTableColumn<DisputedRide>[] {
    const none = RIDE_DISPUTE_NO_VALUE;
    const renderers: Partial<Record<keyof DisputedRide, (r: DisputedRide) => string>> = {
      id: (r) => r.id,
      cityCode: (r) => r.cityCode || none,
      customerId: (r) => r.customerId || none,
      driverId: (r) => r.driverId || none,
      actualDropLat: (r) => formatDistance(dropGapMetres(r)),
      disputeReason: (r) => this.reasonLabel(r.disputeReason),
      estimatedFare: (r) => `${formatFare(r.estimatedFare)} / ${formatFare(r.finalFare)}`,
      waitingCharge: (r) => formatFare(r.waitingCharge),
      paymentMethod: (r) => this.paymentLabel(r.paymentMethod),
      disputeOpenedAt: (r) => this.formatDate(r.disputeOpenedAt),
      disputeStatus: (r) => this.statusLabel(r.disputeStatus),
    };
    return RIDE_DISPUTE_TABLE_COLUMNS.map((col) => ({ key: col.key, label: this.translate.instant(col.labelKey), render: renderers[col.key] }));
  }

  private text(key: string | undefined, fallback: string): string {
    if (!key) return fallback;
    const text = this.translate.instant(key);
    return text === key ? fallback : text;
  }
}
