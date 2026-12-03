import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subscription } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { VEHICLE_TYPES, ZONE_TYPE_LABEL_KEYS } from '../../fare-engine/fare-engine.constants';
import { MapPoint } from '../../shared/map/admin-map.models';
import {
  AREA_CIRCLE_STYLE,
  AREA_DROP_MARKER_STYLE,
  AREA_LIVE_POLYGON_STYLE,
  AREA_MAP_DEFAULT_CENTER,
  AREA_OTHER_POLYGON_STYLE,
  AREA_PICKUP_MARKER_STYLE,
} from '../../shared/map/area-map.constants';
import { AreaMapShape } from '../../shared/map/area-map.models';
import { isLatitude, isLongitude, roundPoint } from '../../shared/map/geo-area.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { CITY_SERVICE_STATUS_LABEL_KEYS, CITY_SERVICE_STATUS_TONES, CITY_TIER_LABEL_KEYS } from '../cities/cities.constants';
import { boundaryOf, centreOf } from '../cities/cities.helpers';
import { CityView } from '../cities/cities.models';
import { ConfigCitiesService } from '../cities/cities.service';
import { CITY_SETTING_LABEL_KEYS, SETTING_SOURCE_LABEL_KEYS, SETTING_SOURCE_TONES } from '../city-settings.constants';
import { humanizeKey } from '../settings/setting-value.formatter';
import {
  ESTIMATE_DEFAULT_DISTANCE_KM,
  ESTIMATE_DEFAULT_DURATION_MIN,
  ESTIMATE_DEFAULT_VEHICLE,
  ESTIMATE_MAX_DISTANCE_KM,
  ESTIMATE_MAX_DURATION_MIN,
  PRICING_ESTIMATE_PRIVILEGE,
  SERVICEABILITY_MAP_HEIGHT_PX,
} from './serviceability.constants';
import { buildEstimateRequest, orderedSettingKeys, settingDisplayText } from './serviceability.helpers';
import { PricingEstimateView, ServiceabilityPickMode, ServiceabilitySettingRow, ServiceabilityView } from './serviceability.models';
import { ServiceabilityService } from './serviceability.service';

/**
 * Serviceability check (`/config-settings/serviceability`, support and QA): pick a point on the map and see which city
 * serves it, its booking status and tier, every effective dispatch/area/fee setting with its source, and (with
 * PRICING_ESTIMATE) the fare Pricing would quote there: the rate card's city, the pickup and drop zones and their fees.
 */
@Component({
  selector: 'app-config-serviceability',
  standalone: false,
  templateUrl: './serviceability.html',
  styleUrl: './serviceability.scss',
})
export class ConfigServiceability implements OnInit {
  private readonly service = inject(ServiceabilityService);
  private readonly cities = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  readonly vehicleTypes = VEHICLE_TYPES;
  readonly mapHeight = SERVICEABILITY_MAP_HEIGHT_PX;
  readonly mapCenter: MapPoint = AREA_MAP_DEFAULT_CENTER;
  readonly estimatePrivilege = PRICING_ESTIMATE_PRIVILEGE;

  /** Cities with an area, drawn for context (none when the list cannot be read). */
  readonly areas = signal<CityView[]>([]);
  readonly mode = signal<ServiceabilityPickMode>('pickup');
  readonly pickup = signal<MapPoint | null>(null);
  readonly drop = signal<MapPoint | null>(null);
  readonly checking = signal(false);
  readonly checkError = signal('');
  readonly result = signal<ServiceabilityView | null>(null);
  readonly estimating = signal(false);
  readonly estimateError = signal('');
  readonly estimate = signal<PricingEstimateView | null>(null);
  /** View fitted once to the cities' areas. */
  readonly mapFit = signal<MapPoint[]>([]);

  readonly pointForm = this.fb.nonNullable.group({
    lat: [null as number | null, [Validators.required, Validators.min(-90), Validators.max(90)]],
    lng: [null as number | null, [Validators.required, Validators.min(-180), Validators.max(180)]],
  });

  readonly estimateForm = this.fb.nonNullable.group({
    vehicleType: [ESTIMATE_DEFAULT_VEHICLE, [Validators.required]],
    distanceKm: [ESTIMATE_DEFAULT_DISTANCE_KM, [Validators.required, Validators.min(0), Validators.max(ESTIMATE_MAX_DISTANCE_KM)]],
    durationMinutes: [ESTIMATE_DEFAULT_DURATION_MIN, [Validators.required, Validators.min(0), Validators.max(ESTIMATE_MAX_DURATION_MIN)]],
  });

  private checkSub: Subscription | null = null;
  private estimateSub: Subscription | null = null;

  /** Areas, picked points and the radius circle of the resolved city. */
  readonly shapes = computed<AreaMapShape[]>(() => {
    const resolved = this.result()?.cityCode ?? null;
    const shapes: AreaMapShape[] = [];
    for (const city of this.areas()) {
      const style = city.code === resolved ? AREA_LIVE_POLYGON_STYLE : AREA_OTHER_POLYGON_STYLE;
      const points = boundaryOf(city);
      const centre = centreOf(city);
      if (points.length >= 3) shapes.push({ kind: 'polygon', points, style, label: `${city.name} · ${city.code}` });
      else if (centre && (city.serviceRadiusKm ?? 0) > 0) shapes.push({ kind: 'circle', center: centre, radiusKm: city.serviceRadiusKm ?? 0, style: AREA_CIRCLE_STYLE });
    }
    const p = this.pickup();
    const d = this.drop();
    if (p) shapes.push({ kind: 'marker', point: p, style: AREA_PICKUP_MARKER_STYLE, label: this.translate.instant('adminServiceability.pickup') });
    if (d) shapes.push({ kind: 'marker', point: d, style: AREA_DROP_MARKER_STYLE, label: this.translate.instant('adminServiceability.drop') });
    return shapes;
  });

  /** Effective settings at the point, in a stable order, as table rows. */
  readonly settingRows = computed<ServiceabilitySettingRow[]>(() => {
    const settings = this.result()?.settings ?? {};
    const t = (key: string): string => this.translate.instant(key);
    return orderedSettingKeys(Object.keys(settings)).map((key) => {
      const s = settings[key];
      const labelKey = CITY_SETTING_LABEL_KEYS[key];
      const sourceKey = SETTING_SOURCE_LABEL_KEYS[s.source];
      return {
        key,
        label: labelKey ? t(labelKey) : humanizeKey(key),
        value: settingDisplayText(key, s, t),
        source: s.source,
        sourceLabel: sourceKey ? t(sourceKey) : s.source,
      };
    });
  });

  ngOnInit(): void {
    this.cities
      .list(true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => {
          const withArea = (list ?? []).filter((c) => boundaryOf(c).length >= 3 || centreOf(c));
          this.areas.set(withArea);
          this.mapFit.set(withArea.flatMap((c) => (boundaryOf(c).length >= 3 ? boundaryOf(c) : [centreOf(c) as MapPoint])));
        },
        // The map still works without the city outlines (e.g. no CONFIG_CITY_LIST_READ).
        error: () => this.areas.set([]),
      });
    this.destroyRef.onDestroy(() => {
      this.checkSub?.unsubscribe();
      this.estimateSub?.unsubscribe();
    });
  }

  /** Whether the user may run the fare estimate (PRICING_ESTIMATE). */
  get canEstimate(): boolean {
    return this.access.can(PRICING_ESTIMATE_PRIVILEGE);
  }

  setMode(mode: ServiceabilityPickMode): void {
    this.mode.set(mode);
  }

  /** A click on the map sets the pickup (and checks it) or the drop (and re-estimates), by the mode. */
  onMapClick(point: MapPoint): void {
    const rounded = roundPoint(point);
    if (this.mode() === 'drop') {
      this.drop.set(rounded);
      if (this.pickup()) this.runEstimate();
      return;
    }
    this.pointForm.setValue({ lat: rounded[0], lng: rounded[1] });
    this.checkPoint(rounded);
  }

  /** "Check" button: the coordinates typed in the form. */
  checkTyped(): void {
    this.pointForm.markAllAsTouched();
    const { lat, lng } = this.pointForm.getRawValue();
    if (this.pointForm.invalid || !isLatitude(lat) || !isLongitude(lng)) return;
    this.checkPoint([lat, lng]);
  }

  clearDrop(): void {
    this.drop.set(null);
    if (this.pickup()) this.runEstimate();
  }

  private checkPoint(point: MapPoint): void {
    this.pickup.set(point);
    this.checking.set(true);
    this.checkError.set('');
    this.result.set(null);
    this.estimate.set(null);
    this.checkSub?.unsubscribe();
    this.checkSub = this.service
      .check(point[0], point[1])
      .pipe(finalize(() => this.checking.set(false)))
      .subscribe({
        next: (view) => {
          this.result.set(view);
          if (this.canEstimate) this.runEstimate();
        },
        error: (e: unknown) => this.checkError.set(this.errors.messageFor(e, 'adminServiceability.checkError')),
      });
  }

  /** Asks Pricing what it would charge from the pickup (to the drop when chosen) with the trip inputs. */
  runEstimate(): void {
    const pickup = this.pickup();
    this.estimateForm.markAllAsTouched();
    if (!pickup || !this.canEstimate || this.estimateForm.invalid) return;
    this.estimating.set(true);
    this.estimateError.set('');
    this.estimateSub?.unsubscribe();
    const request = buildEstimateRequest(pickup, this.drop(), this.estimateForm.getRawValue(), this.result()?.cityCode ?? null);
    this.estimateSub = this.service
      .estimate(request)
      .pipe(finalize(() => this.estimating.set(false)))
      .subscribe({
        next: (view) => this.estimate.set(view),
        error: (e: unknown) => {
          this.estimate.set(null);
          this.estimateError.set(this.errors.messageFor(e, 'adminServiceability.estimateError'));
        },
      });
  }

  // ---- display -------------------------------------------------------------------------------

  tierLabel(code: string | null | undefined): string {
    const key = code ? CITY_TIER_LABEL_KEYS[code] : undefined;
    return key ? this.translate.instant(key) : code || this.translate.instant('adminShared.fields.none');
  }

  statusLabel(code: string | null | undefined): string {
    const key = code ? CITY_SERVICE_STATUS_LABEL_KEYS[code] : undefined;
    return key ? this.translate.instant(key) : code || this.translate.instant('adminShared.fields.none');
  }

  statusTone(code: string | null | undefined): StatusTone {
    return statusTone(CITY_SERVICE_STATUS_TONES, code);
  }

  sourceTone(source: string): StatusTone {
    return statusTone(SETTING_SOURCE_TONES, source);
  }

  zoneTypeLabel(code: string | null | undefined): string {
    const key = code ? ZONE_TYPE_LABEL_KEYS[code] : undefined;
    return key ? this.translate.instant(key) : code || '';
  }

  /** "Yes" / "No" / "—" for an optional flag of the estimate. */
  flagLabel(value: boolean | null | undefined): string {
    if (value === null || value === undefined) return this.translate.instant('adminShared.fields.none');
    return this.translate.instant(value ? 'adminShared.fields.yes' : 'adminShared.fields.no');
  }

  /** The rate card's city, or "Organisation default" when the estimate used the card without a city. */
  rateCardLabel(view: PricingEstimateView): string {
    return view.fareConfigCityCode || this.translate.instant('adminServiceability.estimate.orgDefault');
  }
}
