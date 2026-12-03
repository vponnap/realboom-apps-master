import { Injectable, inject } from '@angular/core';
import {
  ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_FALLBACK_CURRENCY, RouAmountLike, RouMoneyPipe, RouTimezoneService, rouAmountCode, rouAmountValue, rouReadSetting,
} from 'rou-shared-lib';
import { TranslateService } from '@ngx-translate/core';
import { KeyValueItem, StatusTone, statusTone } from '../shared/ui/ui.constants';
import {
  RIDE_NO_VALUE,
  RIDE_SHORT_ID_LENGTH,
  RIDE_STATUS_ICONS,
  RIDE_STATUS_LABEL_KEYS,
  RIDE_STATUS_TONES,
  normaliseRideStatus,
} from './rides.constants';
import { Ride, RideTimelineStep } from './rides.models';
import { formatAdminDateTime } from '../shared/utils/admin-date.helpers';

/**
 * How a ride is shown, shared by the rides list and the ride page so both format status, money, dates and the
 * detail rows identically. Pure presentation: no HTTP, no state.
 */
@Injectable({ providedIn: 'root' })
export class RidesViewService {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly translate = inject(TranslateService);
  private readonly money = new RouMoneyPipe();
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });

  tone(status: string | null | undefined): StatusTone {
    return statusTone(RIDE_STATUS_TONES, normaliseRideStatus(status));
  }

  statusIcon(status: string | null | undefined): string {
    return RIDE_STATUS_ICONS[normaliseRideStatus(status)] ?? '';
  }

  /** Translated status label; an unknown status shows its code in readable form. */
  statusLabel(status: string | null | undefined): string {
    const code = normaliseRideStatus(status);
    const key = RIDE_STATUS_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : (code.replace(/_/g, ' ').toUpperCase() || RIDE_NO_VALUE);
  }

  shortId(id: string | null | undefined): string {
    return id ? id.substring(0, RIDE_SHORT_ID_LENGTH) : RIDE_NO_VALUE;
  }

  formatDate(dateStr: string | null | undefined): string {
    return dateStr ? formatAdminDateTime(this.rouTimezone, dateStr) : RIDE_NO_VALUE;
  }

  /** An amount ({ code, value }, or a legacy bare number in the app currency) with its currency; a dash when there is none. */
  formatFare(fare: RouAmountLike): string {
    return rouAmountValue(fare) === null ? RIDE_NO_VALUE : this.money.transform(fare);
  }

  /** The currency of a ride's amounts (its fare's own code), else the app currency: what an admin-entered fee or fare is in. */
  rideCurrency(ride: Ride | null | undefined): string {
    const app = rouReadSetting(this.appCurrencySetting, ROU_AMOUNT_FALLBACK_CURRENCY);
    return rouAmountCode(ride?.totalFare ?? ride?.baseFare ?? ride?.cancellationFee ?? null, app);
  }

  formatDistance(km: number | null | undefined): string {
    return km != null ? `${km.toFixed(2)} km` : RIDE_NO_VALUE;
  }

  formatCoordinate(value: number | null | undefined): string {
    return value == null ? RIDE_NO_VALUE : value.toFixed(6);
  }

  /** The ride id and vehicle, shown at the top of the ride page. */
  summaryItems(r: Ride): KeyValueItem[] {
    return [
      { labelKey: 'rides.detail.rideId', value: r.id, mono: true, copyable: true },
      { labelKey: 'rides.table.vehicle', value: r.vehicleType },
    ];
  }

  passengerItems(r: Ride): KeyValueItem[] {
    return [
      { labelKey: 'adminRides.detail.name', value: r.user?.name },
      { labelKey: 'adminRides.detail.phone', value: r.user?.phone, mono: true },
      { labelKey: 'adminRides.detail.email', value: r.user?.email },
      { labelKey: 'adminRides.detail.id', value: r.user?.id ?? r.userId, mono: true, copyable: true },
    ];
  }

  driverItems(r: Ride): KeyValueItem[] {
    return [
      { labelKey: 'adminRides.detail.name', value: r.driver?.name },
      { labelKey: 'adminRides.detail.phone', value: r.driver?.phone, mono: true },
      { labelKey: 'adminRides.detail.vehicleNumber', value: r.driver?.vehicleNumber, mono: true },
      { labelKey: 'adminRides.detail.vehicleModel', value: r.driver?.vehicleModel },
      { labelKey: 'adminRides.detail.id', value: r.driver?.id ?? r.driverId, mono: true, copyable: true },
    ];
  }

  fareItems(r: Ride): KeyValueItem[] {
    const items: KeyValueItem[] = [
      { labelKey: 'rides.detail.fareStats.totalFare', value: this.formatFare(r.totalFare) },
      { labelKey: 'rides.detail.fareStats.baseFare', value: this.formatFare(r.baseFare) },
      { labelKey: 'rides.detail.fareStats.tip', value: this.formatFare(r.tipAmount) },
      { labelKey: 'rides.detail.fareStats.distance', value: this.formatDistance(r.distanceKm) },
    ];
    if (r.surgeMultiplier && r.surgeMultiplier > 1) {
      items.push({ labelKey: 'rides.detail.fareStats.surge', value: `x${r.surgeMultiplier}` });
    }
    if (r.fareOverridden) {
      items.push({ labelKey: 'rides.detail.fareStats.overrideFare', value: this.formatFare(r.overriddenFare) });
    }
    if (r.overrideReason) {
      items.push({ labelKey: 'rides.detail.fareStats.overrideReason', value: r.overrideReason });
    }
    return items;
  }

  timelineSteps(r: Ride): RideTimelineStep[] {
    const steps: RideTimelineStep[] = [
      { labelKey: 'rides.detail.timeline.booked', value: r.createdAt, tone: 'created' },
      { labelKey: 'rides.detail.timeline.requested', value: r.requestedAt ?? '', tone: 'created' },
      { labelKey: 'rides.detail.timeline.started', value: r.startedAt ?? '', tone: 'started' },
      { labelKey: 'rides.detail.timeline.completed', value: r.completedAt ?? '', tone: 'completed' },
    ];
    return steps.filter(step => !!step.value);
  }
}
