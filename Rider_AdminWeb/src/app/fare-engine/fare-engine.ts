import { ChangeDetectorRef, Component, HostListener, Inject, LOCALE_ID, OnInit, OnDestroy, inject } from '@angular/core';
import { formatNumber } from '@angular/common';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Observable, of } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import {
  ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_FALLBACK_CURRENCY, RouAmountLike, RouCommonTableColumn, RouStatCardItem, RouTimezoneService, rouAmount,
  rouAmountCode, rouAmountValue, rouMoneyText, rouReadSetting,
} from 'rou-shared-lib';
import { CARTO_LIGHT_TILE_SOURCE } from '../shared/map/admin-map.constants';
import { AdminMap, AdminMapLayer, MapPoint } from '../shared/map/admin-map.models';
import { AdminMapService } from '../shared/map/admin-map.service';
import { ApiService } from '../shared/services/api-service';
import { GeoZoneService } from '../shared/services/geo-zone.service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import {
  FARE_ENGINE_STAT_TILES,
  FARE_ENGINE_TABS,
  DRAFT_POINT_LABEL_CLASS,
  DRAFT_POINT_MARKER_STYLE,
  DRAFT_POLYGON_STYLE,
  FARE_LIVE_SURGE_COLUMNS,
  FARE_SURGE_HISTORY_COLUMNS,
  FARE_SURGE_HISTORY_PAGE_SIZE,
  FareEngineStatId,
  GEO_MAP_DEFAULT_CENTER,
  GEO_MAP_DEFAULT_ZOOM,
  GEO_MAP_FIT_MAX_ZOOM,
  GEO_MAP_FIT_PADDING,
  GEO_MAP_INITIAL_FIT_MAX_ZOOM,
  GEO_MAP_INITIAL_FIT_PADDING,
  GEO_MAP_RESIZE_DELAY_MS,
  GEO_ZONE_ACTIVE_COLOR,
  GEO_ZONE_ACTIVE_FILL_OPACITY,
  GEO_ZONE_CENTER_ACTIVE_COLOR,
  GEO_ZONE_CENTER_MARKER_STYLE,
  GEO_ZONE_INACTIVE_COLOR,
  GEO_ZONE_INACTIVE_FILL_OPACITY,
  GEO_ZONE_SELECTED_WEIGHT,
  GEO_ZONE_WEIGHT,
  GEO_ZONE_TYPES,
  ORG_DEFAULT_RATE_CARD_CITY,
  VEHICLE_TYPES,
  VEHICLE_TYPE_LABEL_KEYS,
  ZONE_TYPE_LABEL_KEYS,
} from './fare-engine.constants';
import { CityView } from '../config-settings/cities/cities.models';
import { ConfigCitiesService } from '../config-settings/cities/cities.service';
import {
  GeoZoneAreaDraft,
  GeoZoneAreaFields,
  defaultZoneDraft,
  hasActiveSurge,
  zoneAreaFieldsFromApi,
  zoneDraftError,
  zoneDraftOf,
  zoneDraftToRequest,
} from './geo-zone-form.helpers';
import { ConfigVehicleTypesService } from '../config-settings/vehicle-types/vehicle-types.service';
import { RateCardSurgeSettings, RateCardVehicleRate, RateCardView } from './rate-card.models';
import { RateCardService, activeRateCard } from './rate-card.service';
import { FareVehicleOption, toFareVehicleOptions, withOfferedTypeRows } from './fare-vehicle-types.helpers';
import {
  AdminFareVehicleRate, ApiVehicleRate, currencyOfRates, vehicleRateFromApi, vehicleRateToAdminApi, vehicleRateToPricing,
} from './fare-rates.helpers';


const EMPTY_VEHICLE_RATE: VehicleRate = {
  base_fare: 0,
  per_km_rate: 0,
  per_minute_rate: 0,
  minimum_fare: 0,
};

export type FareEngineTab =
  | 'Base Rates'
  | 'Surge Settings'
  | 'Night Charges'
  | 'Geo-Zones'
  | 'Calculator'
  | 'Surge History';

export interface FareEngineTabConfig {
  id: FareEngineTab;
  labelKey: string;
  icon: string;
}

export interface VehicleRate {
  base_fare: number | null;
  per_km_rate: number | null;
  per_minute_rate: number | null;
  minimum_fare: number | null;
}

export interface SurgeSettings {
  max_surge: number;
  k_factor: number;
  activation_threshold: number;
  inflection_point: number;
}

export interface NightCharges {
  enabled: boolean;
  start_time: string;
  end_time: string;
  multiplier: number;
}

export interface FareConfig {
  effective_from: string;
  vehicle_rates: Record<string, VehicleRate>;
  surge_settings: SurgeSettings;
  night_charges: NightCharges;
}

/** A Pricing geo zone as the screen holds it; the service-area fields are absent on zones read from older builds. */
export interface GeoZone extends Partial<GeoZoneAreaFields> {
  id: string;
  name: string;
  polygon_coordinates: number[][];
  base_fare_override: number | null;
  per_km_override: number | null;
  is_active: boolean;
}

export interface SurgeHistoryEntry {
  id: string;
  zone: string;
  surge_multiplier: number;
  ratio: number;
  created_at: string;
}

/** One zone currently surging (derived from the live surge map). */
export interface LiveSurgeEntry {
  zone: string;
  surge: number;
}

export interface CalcResult {
  base_fare: number;
  distance_cost: number;
  time_cost: number;
  surge_multiplier: number;
  night_multiplier: number;
  total_fare: number;
  geo_zone_override: { zone: string; base: number; per_km: number } | null;
  /** Currency of the amounts above (the calculation's own, else the card's). */
  currency: string;
}

/** The organisation card as Rider_AdminAPI takes it (every rate `{ code, value }`). */
interface AdminFareConfigRequest {
  effectiveFrom?: string;
  vehicleRates: Record<string, AdminFareVehicleRate>;
  surgeSettings: RateCardSurgeSettings;
}

@Component({
  selector: 'app-fare-engine',
  standalone: false,
  templateUrl: './fare-engine.html',
  styleUrls: ['./fare-engine.scss'],
})
export class FareEngine implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });
  /** Currency of the rates being edited: the loaded card's, else the organisation's. Amounts are sent in it. */
  rateCurrency = this.appCurrency();
  /**
   * The vehicle types the rates, zones and calculator work on: the ones onboarded in Config settings that are available in
   * the selected city. The built-in list stands in until they load, or when they cannot be read.
   */
  vehicleTypes: readonly FareVehicleOption[] = VEHICLE_TYPES;
  readonly tabs: FareEngineTabConfig[] = FARE_ENGINE_TABS;

  activeTab: FareEngineTab = 'Base Rates';

  // Loading states
  isLoadingConfig = false;
  isSaving = false;
  isLoadingHistory = false;
  isLoadingZones = false;
  isCalculating = false;
  isCreatingZone = false;

  // Draft config
  draftConfig: FareConfig = {
    effective_from: '',
    vehicle_rates: {},
    surge_settings: {
      max_surge: 3.0,
      k_factor: 1.5,
      activation_threshold: 1.2,
      inflection_point: 0.7,
    },
    night_charges: {
      enabled: false,
      start_time: '22:00',
      end_time: '06:00',
      multiplier: 1.25,
    },
  };

  // Calculator form
  calcForm: FormGroup;
  calcResult: CalcResult | null = null;

  // Geo zones
  geoZones: GeoZone[] = [];
  newZoneName = '';
  newZoneCoords = '';
  newZoneBase = '';
  newZonePerKm = '';
  /** City, type, fees, vehicle types, pickup rule, priority and queue of the zone being created or edited. */
  newZoneDraft: GeoZoneAreaDraft = defaultZoneDraft();
  readonly zoneTypes = GEO_ZONE_TYPES;
  readonly zoneTypeLabelKeys = ZONE_TYPE_LABEL_KEYS;
  selectedGeoZoneId = '';

  // Rate card per city ('' = the organisation default card, served by AdminAPI as before)
  /** Active cities for the rate-card and zone city selectors (empty when they cannot be read). */
  cities: CityView[] = [];
  rateCardCity = ORG_DEFAULT_RATE_CARD_CITY;
  /** Cards of the selected city, newest first. */
  cityCards: RateCardView[] = [];
  isLoadingCards = false;
  /** The selected city has no active card yet: the rates shown are the default card's, and publishing creates one. */
  cityCardMissing = false;
  activatingCardId: string | null = null;
  private readonly citiesService = inject(ConfigCitiesService);
  private readonly rateCards = inject(RateCardService);
  private readonly vehicleTypeCatalogue = inject(ConfigVehicleTypesService);

  // Surge history
  surgeHistory: SurgeHistoryEntry[] = [];
  surgeHistoryColumns: RouCommonTableColumn<SurgeHistoryEntry>[] = [];
  historyZoneFilter = '';
  historyPage = 1;
  readonly historyPageSize = FARE_SURGE_HISTORY_PAGE_SIZE;
  historyTotal = 0;

  // Surge override form
  overrideForm: FormGroup;
  isApplyingOverride = false;

  // Surge map live data: zone -> multiplier
  liveSurge: Record<string, number> = {};
  /** Top surging zones (> 1.0x), recomputed whenever the live surge map is loaded. */
  liveSurgeEntries: LiveSurgeEntry[] = [];
  liveSurgeColumns: RouCommonTableColumn<LiveSurgeEntry>[] = [];

  private historyFilterTimeout: ReturnType<typeof setTimeout> | null = null;
  private readonly maps = inject(AdminMapService);
  private geoMap: AdminMap | null = null;
  private geoZoneLayer: AdminMapLayer | null = null;
  private draftGeoLayer: AdminMapLayer | null = null;
  /** Bumped whenever the map is torn down, so a map still being created for an earlier visit is released on arrival. */
  private geoMapGeneration = 0;
  private geoMapCreating = false;
  private hasFitGeoZoneBounds = false;
  /** Snapshot of the editable fare config (rates/surge/night -- not the auto-defaulted
   *  effective_from) as last loaded from the server; drives the "Unsaved changes" pill. */
  private configSnapshot = '';
  /** Draft polygon as loaded via "Edit polygon on map" -- so re-opening an existing zone's
   *  polygon untouched does not count as unsaved work. */
  private zoneDraftSnapshot = '';
  /** Zone whose city/type/fees the zone form holds (set by "Edit polygon on map"), else null. */
  private draftZoneId: string | null = null;

  constructor(
    private api: ApiService,
    private zoneService: GeoZoneService,
    private appDialog: AppDialogService,
    private notifications: NotificationService,
    private fb: FormBuilder,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Inject(LOCALE_ID) private locale: string
  ) {
    this.calcForm = this.fb.group({
      vehicle_type: ['CAB_ECONOMY', Validators.required],
      distance_km: [10, [Validators.required, Validators.min(0)]],
      ride_minutes: [25, [Validators.required, Validators.min(0)]],
      pickup_lat: [17.4401],
      pickup_lng: [78.4983],
      drop_lat: [17.415],
      drop_lng: [78.4527],
    });

    this.overrideForm = this.fb.group({
      zone_id: ['', Validators.required],
      multiplier: [1.5, [Validators.required, Validators.min(1)]],
      duration_mins: [60, [Validators.required, Validators.min(10)]],
    });
  }

  ngOnInit(): void {
    this.surgeHistoryColumns = this.buildSurgeHistoryColumns();
    this.liveSurgeColumns = this.buildLiveSurgeColumns();
    this.configSnapshot = this.configFingerprint();
    this.loadCities();
    this.loadVehicleTypes();
    this.loadFareConfig();
    this.loadGeoZones();
    this.loadSurgeHistory();
    this.loadLiveSurge();
  }

  ngOnDestroy(): void {
    if (this.historyFilterTimeout) {
      clearTimeout(this.historyFilterTimeout);
    }
    this.destroyGeoMap();
  }

  // ---- Unsaved changes ----

  /** Fare config edited since it was last loaded/published. */
  get hasConfigChanges(): boolean {
    return this.configFingerprint() !== this.configSnapshot;
  }

  /**
   * Publishing is offered only when there is something real to publish: an edit (or a city's first card, started from the default
   * one) and at least one vehicle type with a rate, so an untouched or all-zero card cannot be published by mistake.
   */
  get canPublish(): boolean {
    return !this.isSaving && (this.hasConfigChanges || this.cityCardMissing) && this.configuredVehicleCount > 0;
  }

  /** Draft polygon has points that are not yet saved to a zone. */
  get hasZoneDraftChanges(): boolean {
    return !!this.newZoneCoords && this.newZoneCoords !== this.zoneDraftSnapshot;
  }

  get hasChanges(): boolean {
    return this.hasConfigChanges || this.hasZoneDraftChanges;
  }

  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent): void {
    if (!this.hasChanges) return;
    event.preventDefault();
    event.returnValue = '';
  }

  hasPendingChanges(): boolean {
    return this.hasChanges;
  }

  confirmDiscardChanges(): Observable<boolean> {
    if (!this.hasChanges) return of(true);
    return this.appDialog.confirm({
      title: this.translate.instant('fareEngine.discardDialog.title'),
      message: this.translate.instant('fareEngine.discardDialog.message'),
      icon: 'bi-exclamation-triangle',
      variant: 'warning',
      confirmText: this.translate.instant('fareEngine.discardDialog.confirm'),
      cancelText: this.translate.instant('fareEngine.discardDialog.cancel'),
    });
  }

  /** "Clear Draft Polygon" button -- clears immediately when clean, prompts when points are unsaved. */
  discardDraftPolygon(): void {
    if (!this.hasZoneDraftChanges) {
      this.clearNewZoneCoords();
      return;
    }
    this.appDialog.confirm({
      title: this.translate.instant('fareEngine.discardPolygonDialog.title'),
      message: this.translate.instant('fareEngine.discardPolygonDialog.message'),
      icon: 'bi-exclamation-triangle',
      variant: 'warning',
      confirmText: this.translate.instant('fareEngine.discardPolygonDialog.confirm'),
      cancelText: this.translate.instant('fareEngine.discardPolygonDialog.cancel'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.clearNewZoneCoords();
      this.cdr.detectChanges();
    });
  }

  private configFingerprint(): string {
    const { vehicle_rates, surge_settings, night_charges } = this.draftConfig;
    return JSON.stringify({ vehicle_rates, surge_settings, night_charges });
  }

  // ---- Data loading ----

  setActiveTab(tabId: FareEngineTab): void {
    if (this.activeTab === 'Geo-Zones' && tabId !== 'Geo-Zones') {
      this.destroyGeoMap();
    }
    this.activeTab = tabId;
    if (tabId === 'Geo-Zones' && this.geoZones.length === 0) {
      this.loadGeoZones();
    }
    if (tabId === 'Geo-Zones') {
      setTimeout(() => this.initGeoZoneMap(), 120);
    }
    if (tabId === 'Surge History' && this.surgeHistory.length === 0) {
      this.loadSurgeHistory();
      this.loadLiveSurge();
    }
  }

  loadFareConfig(): void {
    if (this.rateCardCity) {
      this.loadCityRateCard();
      return;
    }
    this.isLoadingConfig = true;
    this.api.get<FareConfig>('/admin/fare/config')
      .pipe(finalize(() => this.finishLoading('isLoadingConfig')))
      .subscribe({
      next: (data) => {
        const d = new Date();
        d.setHours(d.getHours() + 1);
        const tzOffset = d.getTimezoneOffset() * 60000;
        const localISO = new Date(d.getTime() - tzOffset).toISOString().slice(0, 16);

        this.rateCurrency = currencyOfRates((data as any).vehicleRates, this.appCurrency());
        this.draftConfig = {
          effective_from: localISO,
          vehicle_rates: this.withVehicleTypeDefaults(
            this.normalizeVehicleRates((data as any).vehicle_rates || this.fromApiVehicleRates((data as any).vehicleRates) || {})
          ),
          surge_settings: (data as any).surge_settings || this.fromApiSurgeSettings((data as any).surgeSettings) || this.draftConfig.surge_settings,
          night_charges: (data as any).night_charges || this.draftConfig.night_charges,
        };
        this.configSnapshot = this.configFingerprint();
      },
      error: () => {
        this.notifications.error(this.translate.instant('fareEngine.messages.configLoadFailed'));
      },
    });
  }

  loadGeoZones(): void {
    this.isLoadingZones = true;
    this.zoneService.list()
      .pipe(finalize(() => this.finishLoading('isLoadingZones')))
      .subscribe({
      next: (data) => {
        this.geoZones = (data || []).map((zone: any) => this.fromApiZone(zone));
        if (this.activeTab === 'Geo-Zones') {
          setTimeout(() => this.initGeoZoneMap(), 120);
        }
      },
      error: () => {},
    });
  }

  loadSurgeHistory(): void {
    this.isLoadingHistory = true;
    const params: Record<string, any> = { page: this.historyPage, pageSize: this.historyPageSize };
    if (this.historyZoneFilter) {
      params['zoneId'] = this.historyZoneFilter;
    }
    this.api.get<{ items: SurgeHistoryEntry[]; total: number } | SurgeHistoryEntry[]>('/admin/surge/history', params)
      .pipe(finalize(() => this.finishLoading('isLoadingHistory')))
      .subscribe({
      next: (data) => {
        if (Array.isArray(data)) {
          this.surgeHistory = data.map((entry: any) => this.fromApiSurgeHistory(entry));
          this.historyTotal = data.length;
        } else {
          this.surgeHistory = ((data as any).items || []).map((entry: any) => this.fromApiSurgeHistory(entry));
          this.historyTotal = (data as any).total || 0;
        }
      },
      error: () => {},
    });
  }

  loadLiveSurge(): void {
    this.api.get<Array<{ zoneId?: string; zone?: string; multiplier?: number; surge?: number }>>('/admin/surge/zones').subscribe({
      next: (data) => {
        const map: Record<string, number> = {};
        (data || []).forEach((c) => {
          const zone = c.zone ?? c.zoneId;
          const surge = c.surge ?? c.multiplier;
          if (zone && surge) map[zone] = surge;
        });
        this.liveSurge = { ...map };
        this.liveSurgeEntries = this.computeLiveSurgeEntries();
        this.cdr.detectChanges();
      },
      error: () => {},
    });
  }

  // ---- Actions ----

  publishConfig(): void {
    if (this.isSaving) return;
    if (this.rateCardCity) {
      this.publishCityRateCard();
      return;
    }
    this.isSaving = true;
    const payload = this.toAdminApiFareConfig(this.draftConfig);
    this.api.post<FareConfig>('/admin/fare/config', payload).subscribe({
      next: () => {
        this.notifications.success(this.translate.instant('fareEngine.messages.publishSuccess'));
        this.isSaving = false;
        this.cdr.detectChanges();
        this.loadFareConfig();
      },
      error: (err) => {
        this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.messages.publishFailed')));
        this.isSaving = false;
        this.cdr.detectChanges();
      },
    });
  }

  calculateFare(): void {
    if (this.calcForm.invalid || this.isCalculating) return;
    this.isCalculating = true;
    this.api.post<CalcResult>('/admin/fare/calculate', this.calcForm.value).subscribe({
      next: (result) => {
        this.calcResult = this.fromApiCalcResult(result as any);
        this.isCalculating = false;
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.calculator.messages.failed')));
        this.isCalculating = false;
        this.cdr.detectChanges();
      },
    });
  }

  createGeoZone(): void {
    if (!this.canCreateGeoZone) {
      this.notifications.warning(this.zoneValidationMessage);
      return;
    }
    const parsed = this.draftCoordinates;
    this.isCreatingZone = true;
    const body = {
      name: this.newZoneName.trim(),
      polygonCoordinates: parsed,
      baseFareOverride: rouAmount(this.newZoneBase ? parseFloat(this.newZoneBase) : 0, this.rateCurrency),
      perKmOverride: this.newZonePerKm ? parseFloat(this.newZonePerKm) : null,
      active: true,
      ...zoneDraftToRequest(this.newZoneDraft, this.rateCurrency),
    };
    this.zoneService.create(body).subscribe({
      next: () => {
        this.notifications.success(this.translate.instant('fareEngine.geoZones.messages.created'));
        this.newZoneName = '';
        this.newZoneCoords = '';
        this.newZoneBase = '';
        this.newZonePerKm = '';
        this.newZoneDraft = defaultZoneDraft();
        this.draftZoneId = null;
        this.isCreatingZone = false;
        this.cdr.detectChanges();
        this.hasFitGeoZoneBounds = false;
        this.loadGeoZones();
      },
      error: () => {
        this.notifications.error(this.translate.instant('fareEngine.geoZones.messages.createFailed'));
        this.isCreatingZone = false;
        this.cdr.detectChanges();
      },
    });
  }

  saveDraftToSelectedZone(): void {
    const zone = this.geoZones.find((item) => item.id === this.selectedGeoZoneId);
    if (!zone || this.zoneValidationMessage || this.isCreatingZone) {
      if (!zone) this.notifications.warning(this.translate.instant('fareEngine.geoZones.messages.selectZonePrompt'));
      if (zone && this.zoneValidationMessage) this.notifications.warning(this.zoneValidationMessage);
      return;
    }
    this.isCreatingZone = true;
    // The zone form's city/type/fees apply only when they were loaded from this zone ("Edit polygon on map");
    // otherwise the zone keeps its own, so redrawing a polygon never resets them.
    const draft = this.draftZoneId === zone.id ? this.newZoneDraft : zoneDraftOf(this.areaFieldsOf(zone));
    const body = {
      name: this.newZoneName.trim(),
      polygonCoordinates: this.draftCoordinates,
      baseFareOverride: rouAmount(this.newZoneBase ? parseFloat(this.newZoneBase) : 0, this.zoneCurrency(zone)),
      perKmOverride: this.newZonePerKm ? parseFloat(this.newZonePerKm) : null,
      active: zone.is_active,
      ...zoneDraftToRequest(draft, this.zoneCurrency(zone)),
    };
    this.zoneService.update(zone.id, body).subscribe({
      next: () => {
        this.notifications.success(this.translate.instant('fareEngine.geoZones.messages.polygonUpdated'));
        this.isCreatingZone = false;
        this.hasFitGeoZoneBounds = false;
        this.clearNewZoneCoords();
        this.loadGeoZones();
      },
      error: (err) => {
        this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.geoZones.messages.polygonUpdateFailed')));
        this.isCreatingZone = false;
        this.cdr.detectChanges();
      },
    });
  }

  updateGeoZone(zone: GeoZone): void {
    this.appDialog.form({
      title: this.translate.instant('fareEngine.geoZones.editDialog.title'),
      message: this.translate.instant('fareEngine.geoZones.editDialog.message'),
      icon: 'bi-map',
      confirmText: this.translate.instant('fareEngine.geoZones.editDialog.confirm'),
      fields: [
        { key: 'name', label: this.translate.instant('fareEngine.geoZones.editDialog.nameLabel'), value: zone.name, required: true },
        { key: 'base', label: this.translate.instant('fareEngine.geoZones.editDialog.baseLabel'), type: 'number', value: String(zone.base_fare_override ?? 0) },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const body = {
        name: result['name'],
        polygonCoordinates: zone.polygon_coordinates,
        baseFareOverride: rouAmount(result['base'] ? parseFloat(result['base']) : 0, this.zoneCurrency(zone)),
        // Renaming must not wipe the zone's per-km override, city, type, fees or rules.
        perKmOverride: zone.per_km_override ?? null,
        active: zone.is_active,
        ...zoneDraftToRequest(zoneDraftOf(this.areaFieldsOf(zone)), this.zoneCurrency(zone)),
      };
      this.zoneService.update(zone.id, body).subscribe({
        next: () => {
          this.notifications.success(this.translate.instant('fareEngine.geoZones.messages.updated'));
          this.hasFitGeoZoneBounds = false;
          this.loadGeoZones();
        },
        error: (err) => this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.geoZones.messages.updateFailed'))),
      });
    });
  }

  deleteGeoZone(zone: GeoZone): void {
    this.appDialog.confirm({
      title: this.translate.instant('fareEngine.geoZones.deleteDialog.title'),
      message: this.translate.instant('fareEngine.geoZones.deleteDialog.message', { name: zone.name }),
      icon: 'bi-trash',
      variant: 'danger',
      confirmText: this.translate.instant('fareEngine.geoZones.deleteDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.zoneService.delete(zone.id).subscribe({
        next: () => {
          this.notifications.success(this.translate.instant('fareEngine.geoZones.messages.deleted'));
          this.hasFitGeoZoneBounds = false;
          this.loadGeoZones();
        },
        error: (err) => this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.geoZones.messages.deleteFailed'))),
      });
    });
  }

  applyOverride(): void {
    if (this.overrideForm.invalid || this.isApplyingOverride) return;
    this.isApplyingOverride = true;
    const { zone_id, multiplier, duration_mins } = this.overrideForm.value;
    const expires_at = new Date(Date.now() + duration_mins * 60000).toISOString();
    this.api.post(`/admin/surge/zones/${zone_id}/override`, { multiplier: parseFloat(multiplier), expiresAt: expires_at }).subscribe({
      next: () => {
        this.notifications.success(this.translate.instant('fareEngine.surgeHistory.messages.overrideApplied'));
        this.overrideForm.patchValue({ zone_id: '' });
        this.isApplyingOverride = false;
        this.cdr.detectChanges();
        this.loadLiveSurge();
      },
      error: (err) => {
        this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.surgeHistory.messages.overrideFailed')));
        this.isApplyingOverride = false;
        this.cdr.detectChanges();
      },
    });
  }

  removeOverride(zoneId: string): void {
    this.api.delete(`/admin/surge/zones/${zoneId}/override`).subscribe({
      next: () => {
        this.notifications.success(this.translate.instant('fareEngine.surgeHistory.messages.overrideRemoved'));
        this.loadLiveSurge();
        this.loadGeoZones();
      },
      error: () => {
        this.notifications.error(this.translate.instant('fareEngine.surgeHistory.messages.overrideRemoveFailed'));
      },
    });
  }

  // ---- Draft config mutators ----

  getRateField(vehicle: string, field: keyof VehicleRate): number | string {
    const r = this.draftConfig.vehicle_rates[vehicle] || EMPTY_VEHICLE_RATE;
    if (!r) return '';
    const val = r[field];
    return val !== null && val !== undefined ? val : '';
  }

  setRateField(vehicle: string, field: keyof VehicleRate, value: string): void {
    const existing = this.draftConfig.vehicle_rates[vehicle] || {
      base_fare: null,
      per_km_rate: null,
      per_minute_rate: null,
      minimum_fare: null,
    };
    this.draftConfig = {
      ...this.draftConfig,
      vehicle_rates: {
        ...this.draftConfig.vehicle_rates,
        [vehicle]: {
          ...existing,
          [field]: parseFloat(value) || 0,
        },
      },
    };
  }

  setSurgeSetting(field: keyof SurgeSettings, value: string): void {
    this.draftConfig = {
      ...this.draftConfig,
      surge_settings: {
        ...this.draftConfig.surge_settings,
        [field]: parseFloat(value) || 0,
      },
    };
  }

  setNightCharge(field: keyof NightCharges, value: string | boolean): void {
    this.draftConfig = {
      ...this.draftConfig,
      night_charges: {
        ...this.draftConfig.night_charges,
        [field]: value,
      },
    };
  }

  setEffectiveFrom(value: string): void {
    this.draftConfig = { ...this.draftConfig, effective_from: value };
  }

  // ---- Surge history pagination + filter ----

  onHistoryFilterChange(): void {
    if (this.historyFilterTimeout) clearTimeout(this.historyFilterTimeout);
    this.historyFilterTimeout = setTimeout(() => {
      this.historyPage = 1;
      this.loadSurgeHistory();
    }, 400);
  }

  /** Footer page change (1-based). */
  onHistoryPage(page: number): void {
    if (page < 1 || page > this.historyTotalPages || page === this.historyPage) return;
    this.historyPage = page;
    this.loadSurgeHistory();
  }

  get historyTotalPages(): number {
    return Math.ceil(this.historyTotal / this.historyPageSize) || 1;
  }

  // ---- Headline tiles ----

  get statCards(): RouStatCardItem[] {
    const values: Record<FareEngineStatId, string | number> = {
      configuredClasses: `${this.configuredVehicleCount} / ${this.vehicleTypes.length}`,
      avgBaseFare: rouMoneyText(this.averageBaseFare, this.rateCurrency, this.locale),
      activeGeoZones: this.activeGeoZonesCount,
      liveSurgeZones: this.liveSurgeEntries.length,
    };
    return FARE_ENGINE_STAT_TILES.map((tile) => ({
      label: this.translate.instant(tile.labelKey),
      value: values[tile.id],
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  // ---- Live surge helpers ----

  private computeLiveSurgeEntries(): LiveSurgeEntry[] {
    return Object.entries(this.liveSurge)
      .map(([zone, surge]) => ({ zone, surge }))
      .filter((e) => e.surge > 1.0)
      .sort((a, b) => b.surge - a.surge)
      .slice(0, 10);
  }

  setOverrideZone(zone: string): void {
    this.overrideForm.patchValue({ zone_id: zone });
  }

  selectGeoZone(zone: GeoZone): void {
    this.selectedGeoZoneId = zone.id;
    this.setOverrideZone(zone.id || zone.name);
    this.focusGeoZone(zone);
  }

  clearNewZoneCoords(): void {
    this.setDraftCoordinates([]);
  }

  refreshDraftMap(): void {
    this.drawGeoZones();
  }

  removeDraftPoint(index: number): void {
    const points = this.draftCoordinates;
    points.splice(index, 1);
    this.setDraftCoordinates(points);
  }

  moveDraftPoint(index: number, direction: -1 | 1): void {
    const points = this.draftCoordinates;
    const targetIndex = index + direction;
    if (targetIndex < 0 || targetIndex >= points.length) return;
    [points[index], points[targetIndex]] = [points[targetIndex], points[index]];
    this.setDraftCoordinates(points);
  }

  fitGeoZones(): void {
    if (!this.geoMap) return;
    const points = [
      ...this.geoZones.flatMap((zone) => this.sanitizePolygon(zone.polygon_coordinates)),
      ...this.draftCoordinates,
    ];
    if (!points.length) return;
    this.geoMap.fitBounds(points, { padding: GEO_MAP_FIT_PADDING, maxZoom: GEO_MAP_FIT_MAX_ZOOM });
  }

  useCurrentMapView(): void {
    const bounds = this.geoMap?.getBounds();
    if (!bounds) return;
    this.setDraftCoordinates([
      [Number(bounds.north.toFixed(6)), Number(bounds.west.toFixed(6))],
      [Number(bounds.north.toFixed(6)), Number(bounds.east.toFixed(6))],
      [Number(bounds.south.toFixed(6)), Number(bounds.east.toFixed(6))],
      [Number(bounds.south.toFixed(6)), Number(bounds.west.toFixed(6))],
    ]);
  }

  editZonePolygon(zone: GeoZone): void {
    this.selectedGeoZoneId = zone.id;
    this.newZoneName = zone.name;
    this.newZoneBase = zone.base_fare_override !== null ? String(zone.base_fare_override) : '';
    this.newZonePerKm = zone.per_km_override !== null ? String(zone.per_km_override) : '';
    this.newZoneDraft = zoneDraftOf(this.areaFieldsOf(zone));
    this.draftZoneId = zone.id;
    this.setDraftCoordinates(this.sanitizePolygon(zone.polygon_coordinates));
    this.zoneDraftSnapshot = this.newZoneCoords;
    this.focusGeoZone(zone);
  }

  get activeGeoZonesCount(): number {
    return this.geoZones.filter((zone) => zone.is_active).length;
  }

  get configuredVehicleCount(): number {
    return Object.values(this.draftConfig.vehicle_rates || {})
      .filter((rate) => (rate.base_fare || 0) > 0 || (rate.per_km_rate || 0) > 0 || (rate.minimum_fare || 0) > 0)
      .length;
  }

  get averageBaseFare(): number {
    const rates = Object.values(this.draftConfig.vehicle_rates || {}).filter((rate) => (rate.base_fare || 0) > 0);
    if (!rates.length) return 0;
    return rates.reduce((sum, rate) => sum + (rate.base_fare || 0), 0) / rates.length;
  }

  get draftPointCount(): number {
    return this.parsePolygonCoordinates(this.newZoneCoords).length;
  }

  get draftCoordinates(): [number, number][] {
    return this.parsePolygonCoordinates(this.newZoneCoords);
  }

  get zoneValidationMessage(): string {
    if (!this.newZoneName.trim()) return this.translate.instant('fareEngine.geoZones.validation.nameRequired');
    if (this.draftPointCount < 3) return this.translate.instant('fareEngine.geoZones.validation.minPointsRequired');
    const areaError = zoneDraftError(this.newZoneDraft);
    return areaError ? this.translate.instant(areaError) : '';
  }

  // ---- Zone service-area fields, zone surge and city rate cards ----

  /** The zone's city, type, fees and rules with the backend defaults filled in. */
  areaFieldsOf(zone: GeoZone): GeoZoneAreaFields {
    return zoneAreaFieldsFromApi(zone as unknown as Record<string, unknown>);
  }

  zoneTypeLabel(code: string | null | undefined): string {
    const key = code ? ZONE_TYPE_LABEL_KEYS[code] : undefined;
    return key ? this.translate.instant(key) : code || '';
  }

  /** Ticks or unticks a vehicle type the zone applies to (none ticked = every type). */
  toggleZoneVehicle(vehicleType: string, checked: boolean): void {
    const rest = this.newZoneDraft.vehicleTypes.filter((v) => v !== vehicleType);
    this.newZoneDraft = { ...this.newZoneDraft, vehicleTypes: checked ? [...rest, vehicleType] : rest };
  }

  /** Whether the zone has a manual surge that has not expired. */
  zoneSurgeActive(zone: GeoZone): boolean {
    return hasActiveSurge(this.areaFieldsOf(zone));
  }

  /** Name of the zone with this id (the surge lists hold Pricing zone ids), else the id itself. */
  zoneName(zoneId: string): string {
    return this.geoZones.find((z) => z.id === zoneId)?.name ?? zoneId;
  }

  /** Display name of a city code ("Organisation default" for ''). */
  cityLabel(code: string | null | undefined): string {
    if (!code) return this.translate.instant('adminFareEngine.rateCard.orgDefault');
    const city = this.cities.find((c) => c.code === code);
    return city ? `${city.name} · ${city.code}` : code;
  }

  private loadCities(): void {
    this.citiesService.list(true).subscribe({
      next: (list) => {
        this.cities = list ?? [];
        this.cdr.detectChanges();
      },
      // Without the city list only the organisation default card and zones without a city can be edited.
      error: () => (this.cities = []),
    });
  }

  /**
   * Loads every vehicle type configured in Config settings, switched on or not: a rate card is prepared before a type is switched
   * on, so the types that are off are listed too, each marked (for the selected city, or by default on the organisation card).
   */
  private loadVehicleTypes(): void {
    const city = this.rateCardCity;
    this.vehicleTypeCatalogue.list(city || undefined, false).subscribe({
      next: (types) => {
        if (city !== this.rateCardCity || !types?.length) return;
        // Adding a row for each type is not an edit: when the page was clean it stays clean, so "Unsaved changes" only shows for real edits.
        const wasClean = !this.hasConfigChanges;
        this.vehicleTypes = toFareVehicleOptions(types, VEHICLE_TYPE_LABEL_KEYS);
        this.draftConfig = { ...this.draftConfig, vehicle_rates: this.withVehicleTypeDefaults(this.draftConfig.vehicle_rates) };
        if (wasClean) {
          this.configSnapshot = this.configFingerprint();
        }
        const calcType = this.calcForm.value.vehicle_type;
        if (!this.vehicleTypes.some((type) => type.value === calcType)) {
          this.calcForm.patchValue({ vehicle_type: this.vehicleTypes[0].value });
        }
        this.cdr.detectChanges();
      },
      // Without the catalogue (no access, or Config is down) the built-in types stay on offer.
      error: () => undefined,
    });
  }

  /** The label of a vehicle type: its translated name for a built-in type, the name configured for it otherwise. */
  vehicleLabel(option: FareVehicleOption): string {
    return option.labelKey ? this.translate.instant(option.labelKey) : option.label ?? option.value;
  }

  /** Switches the rate card being edited; unsaved edits of the current one are confirmed first. */
  onRateCardCityChange(code: string): void {
    if (code === this.rateCardCity) return;
    const apply = (): void => {
      this.rateCardCity = code;
      this.cityCards = [];
      this.cityCardMissing = false;
      this.loadVehicleTypes();
      this.loadFareConfig();
    };
    if (!this.hasConfigChanges) {
      apply();
      return;
    }
    this.confirmDiscardChanges().subscribe((confirmed) => {
      if (confirmed) apply();
      this.cdr.detectChanges();
    });
  }

  /** Loads the selected city's cards and puts its active card's rates in the editor. */
  private loadCityRateCard(): void {
    const city = this.rateCardCity;
    this.isLoadingCards = true;
    this.rateCards
      .list(city)
      .pipe(finalize(() => {
        this.isLoadingCards = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (cards) => {
          if (city !== this.rateCardCity) return;
          this.cityCards = cards;
          const active = activeRateCard(cards, city);
          this.cityCardMissing = !active;
          if (active) {
            this.rateCurrency = currencyOfRates(active.vehicleRates, this.appCurrency());
            this.draftConfig = {
              ...this.draftConfig,
              vehicle_rates: this.withVehicleTypeDefaults(this.fromApiVehicleRates(active.vehicleRates) || {}),
              surge_settings: this.fromApiSurgeSettings(active.surgeSettings) || this.draftConfig.surge_settings,
            };
          }
          this.configSnapshot = this.configFingerprint();
        },
        error: (err) => this.notifications.error(this.getErrorMessage(err, this.translate.instant('adminFareEngine.rateCard.loadFailed'))),
      });
  }

  /** Publishes the editor's rates as the selected city's new active card. */
  private publishCityRateCard(): void {
    this.isSaving = true;
    this.rateCards
      .create({
        cityCode: this.rateCardCity, vehicleRates: this.toPricingVehicleRates(this.draftConfig), surgeSettings: this.toApiSurgeSettings(this.draftConfig),
        active: true,
      })
      .subscribe({
        next: () => {
          this.notifications.success(this.translate.instant('adminFareEngine.rateCard.published', { city: this.cityLabel(this.rateCardCity) }));
          this.isSaving = false;
          this.loadFareConfig();
        },
        error: (err) => {
          this.notifications.error(this.getErrorMessage(err, this.translate.instant('fareEngine.messages.publishFailed')));
          this.isSaving = false;
          this.cdr.detectChanges();
        },
      });
  }

  /** Makes an older card of the selected city the active one again. */
  activateRateCard(card: RateCardView): void {
    if (this.activatingCardId) return;
    this.activatingCardId = card.id;
    this.rateCards
      .activate(card.id)
      .pipe(finalize(() => {
        this.activatingCardId = null;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: () => {
          this.notifications.success(this.translate.instant('adminFareEngine.rateCard.activated'));
          this.loadFareConfig();
        },
        error: (err) => this.notifications.error(this.getErrorMessage(err, this.translate.instant('adminFareEngine.rateCard.activateFailed'))),
      });
  }

  /** When the zone surge ends, in the organisation's time zone. */
  surgeUntil(zone: GeoZone): string {
    return zone.surge_expires_at ? this.rouTimezone.formatDateTime(zone.surge_expires_at, 'short', this.locale) : '';
  }

  /** When a card took effect, in the organisation's time zone; "—" when unknown. */
  cardDate(card: RateCardView): string {
    return card.effectiveFrom
      ? this.rouTimezone.formatDateTime(card.effectiveFrom, 'medium', this.locale)
      : this.translate.instant('adminShared.fields.none');
  }

  /** Removes the zone's manual surge (AdminAPI stores it in Pricing). */
  clearZoneSurge(zone: GeoZone): void {
    this.removeOverride(zone.id);
  }

  get canCreateGeoZone(): boolean {
    return !this.isCreatingZone && !this.zoneValidationMessage;
  }

  private buildSurgeHistoryColumns(): RouCommonTableColumn<SurgeHistoryEntry>[] {
    const renderers: Partial<Record<string, (row: SurgeHistoryEntry) => string>> = {
      surge_multiplier: (row) => this.formatMultiplier(row.surge_multiplier),
      ratio: (row) => formatNumber(row.ratio ?? 0, this.locale, '1.2-2'),
      created_at: (row) => this.formatRecordedAt(row.created_at),
    };
    return FARE_SURGE_HISTORY_COLUMNS.map((col) => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private buildLiveSurgeColumns(): RouCommonTableColumn<LiveSurgeEntry>[] {
    const renderers: Partial<Record<string, (row: LiveSurgeEntry) => string>> = {
      zone: (row) => this.zoneName(row.zone),
      surge: (row) => this.formatMultiplier(row.surge),
    };
    return FARE_LIVE_SURGE_COLUMNS.map((col) => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private formatMultiplier(value: number): string {
    return `x${formatNumber(value ?? 1, this.locale, '1.1-2')}`;
  }

  private formatRecordedAt(iso: string): string {
    if (!iso) return '';
    return this.rouTimezone.formatDateTime(iso, 'dd MMM yyyy, HH:mm', this.locale);
  }

  private finishLoading(flag: 'isLoadingConfig' | 'isLoadingZones' | 'isLoadingHistory'): void {
    this[flag] = false;
    this.cdr.detectChanges();
  }

  private initGeoZoneMap(): void {
    const container = document.getElementById('fare-geo-map');
    if (!container) return;

    if (this.geoMap) {
      this.geoMap.resize();
      this.drawGeoZones();
      return;
    }
    if (this.geoMapCreating) return;

    this.geoMapCreating = true;
    const generation = this.geoMapGeneration;
    void this.maps
      .create(container, { center: GEO_MAP_DEFAULT_CENTER, zoom: GEO_MAP_DEFAULT_ZOOM, tiles: CARTO_LIGHT_TILE_SOURCE })
      .then((map) => {
        this.geoMapCreating = false;
        if (generation !== this.geoMapGeneration) {
          map.destroy();
          return;
        }
        this.geoMap = map;
        map.onClick(([lat, lng]) => this.appendDraftMapPoint(lat, lng));
        this.drawGeoZones();
        setTimeout(() => this.geoMap?.resize(), GEO_MAP_RESIZE_DELAY_MS);
      });
  }

  private drawGeoZones(): void {
    if (!this.geoMap) return;
    this.geoZoneLayer ??= this.geoMap.createLayer();
    const layer = this.geoZoneLayer;
    layer.clear();

    const boundsPoints: MapPoint[] = [];
    this.geoZones.forEach((zone) => {
      const coords = this.sanitizePolygon(zone.polygon_coordinates);
      if (coords.length < 3) return;

      const color = zone.is_active ? GEO_ZONE_ACTIVE_COLOR : GEO_ZONE_INACTIVE_COLOR;
      layer.addPolygon(
        coords,
        {
          color,
          weight: zone.id === this.selectedGeoZoneId ? GEO_ZONE_SELECTED_WEIGHT : GEO_ZONE_WEIGHT,
          fillColor: color,
          fillOpacity: zone.is_active ? GEO_ZONE_ACTIVE_FILL_OPACITY : GEO_ZONE_INACTIVE_FILL_OPACITY,
        },
        {
          popup: this.zonePopup(zone),
          onClick: () => {
            this.selectedGeoZoneId = zone.id;
            this.cdr.detectChanges();
            this.drawGeoZones();
          },
        },
      );
      const center = this.getPolygonCenter(coords);
      if (center) {
        layer.addMarker(
          center,
          { ...GEO_ZONE_CENTER_MARKER_STYLE, fillColor: zone.is_active ? GEO_ZONE_CENTER_ACTIVE_COLOR : GEO_ZONE_INACTIVE_COLOR },
          { tooltip: zone.name },
        );
      }
      boundsPoints.push(...coords);
    });

    this.drawDraftPolygon();

    if (boundsPoints.length > 0 && !this.hasFitGeoZoneBounds) {
      this.hasFitGeoZoneBounds = true;
      this.geoMap.fitBounds(boundsPoints, { padding: GEO_MAP_INITIAL_FIT_PADDING, maxZoom: GEO_MAP_INITIAL_FIT_MAX_ZOOM });
    }
  }

  /** Popup of a zone as DOM nodes, so a zone name can never be read as HTML. */
  private zonePopup(zone: GeoZone): HTMLElement {
    const popup = document.createElement('div');
    const name = document.createElement('b');
    name.textContent = zone.name;
    const status = this.translate.instant(
      zone.is_active ? 'fareEngine.geoZones.map.legend.activeZone' : 'fareEngine.geoZones.map.legend.inactiveZone',
    );
    const override = this.translate.instant('fareEngine.geoZones.map.popupBaseOverride', {
      value: rouMoneyText(zone.base_fare_override ?? 0, this.zoneCurrency(zone), this.locale),
    });
    popup.append(name, document.createElement('br'), status, document.createElement('br'), override);
    return popup;
  }

  private drawDraftPolygon(): void {
    if (!this.geoMap) return;
    this.draftGeoLayer ??= this.geoMap.createLayer();
    const layer = this.draftGeoLayer;
    layer.clear();

    const points = this.parsePolygonCoordinates(this.newZoneCoords);
    if (!points.length) return;

    points.forEach((point, index) => {
      layer.addMarker(point, DRAFT_POINT_MARKER_STYLE, {
        tooltip: String(index + 1),
        permanentTooltip: true,
        tooltipClassName: DRAFT_POINT_LABEL_CLASS,
      });
    });
    if (points.length >= 3) {
      layer.addPolygon(points, DRAFT_POLYGON_STYLE);
    }
  }

  private appendDraftMapPoint(lat: number, lng: number): void {
    if (this.activeTab !== 'Geo-Zones') return;
    const points = this.draftCoordinates;
    points.push([Number(lat.toFixed(6)), Number(lng.toFixed(6))]);
    this.setDraftCoordinates(points);
  }

  private setDraftCoordinates(points: [number, number][]): void {
    this.newZoneCoords = points.length ? JSON.stringify(points) : '';
    this.drawGeoZones();
    this.cdr.detectChanges();
  }

  private focusGeoZone(zone: GeoZone): void {
    const coords = this.sanitizePolygon(zone.polygon_coordinates);
    if (!this.geoMap || coords.length < 3) return;
    this.geoMap.fitBounds(coords, { padding: GEO_MAP_FIT_PADDING, maxZoom: GEO_MAP_FIT_MAX_ZOOM });
    this.drawGeoZones();
  }

  private destroyGeoMap(): void {
    this.geoMapGeneration++;
    this.geoMapCreating = false;
    if (this.geoMap) {
      this.geoMap.destroy();
      this.geoMap = null;
      this.geoZoneLayer = null;
      this.draftGeoLayer = null;
      this.hasFitGeoZoneBounds = false;
    }
  }

  private parsePolygonCoordinates(value: string): [number, number][] {
    if (!value?.trim()) return [];
    try {
      return this.sanitizePolygon(JSON.parse(value));
    } catch {
      return [];
    }
  }

  private sanitizePolygon(points: any): [number, number][] {
    if (!Array.isArray(points)) return [];
    return points
      .filter((point) => Array.isArray(point) && point.length >= 2 && Number.isFinite(Number(point[0])) && Number.isFinite(Number(point[1])))
      .map((point) => [Number(point[0]), Number(point[1])] as [number, number]);
  }

  private getPolygonCenter(points: [number, number][]): [number, number] | null {
    if (!points.length) return null;
    const totals = points.reduce((acc, point) => ({ lat: acc.lat + point[0], lng: acc.lng + point[1] }), { lat: 0, lng: 0 });
    return [totals.lat / points.length, totals.lng / points.length];
  }

  /** The organisation card for Rider_AdminAPI: every rate as `{ code, value }` in the card's currency. */
  private toAdminApiFareConfig(config: FareConfig): AdminFareConfigRequest {
    const vehicleRates: Record<string, AdminFareVehicleRate> = {};
    Object.entries(this.withVehicleTypeDefaults(config.vehicle_rates || {})).forEach(([vehicle, rate]) => {
      vehicleRates[this.toVehicleTypeEnum(vehicle)] = vehicleRateToAdminApi(rate, this.rateCurrency);
    });
    return {
      effectiveFrom: config.effective_from ? new Date(config.effective_from).toISOString() : undefined,
      vehicleRates,
      surgeSettings: this.toApiSurgeSettings(config),
    };
  }

  /** A city card's rates for Rider_PricingService: base and minimum fare as `{ code, value }`, the per-unit rates as numbers. */
  private toPricingVehicleRates(config: FareConfig): Record<string, RateCardVehicleRate> {
    const vehicleRates: Record<string, RateCardVehicleRate> = {};
    Object.entries(this.withVehicleTypeDefaults(config.vehicle_rates || {})).forEach(([vehicle, rate]) => {
      vehicleRates[this.toVehicleTypeEnum(vehicle)] = vehicleRateToPricing(rate, this.rateCurrency);
    });
    return vehicleRates;
  }

  private toApiSurgeSettings(config: FareConfig): RateCardSurgeSettings {
    return {
      maxSurgeMultiplier: config.surge_settings.max_surge,
      triggerDriverCountBelow: Math.round(config.surge_settings.activation_threshold || 0),
      triggerRideRequestsAbove: Math.round(config.surge_settings.inflection_point || 0),
    };
  }

  private fromApiVehicleRates(
    vehicleRates: Record<string, ApiVehicleRate | null | undefined> | null | undefined,
  ): Record<string, VehicleRate> | null {
    if (!vehicleRates) return null;
    return Object.entries(vehicleRates).reduce((acc, [vehicle, rate]) => {
      acc[this.toVehicleTypeEnum(vehicle)] = vehicleRateFromApi(rate);
      return acc;
    }, {} as Record<string, VehicleRate>);
  }

  /** The organisation's currency (ROU_AMOUNT_DEFAULT_CURRENCY), else INR. */
  private appCurrency(): string {
    return rouReadSetting(this.appCurrencySetting, ROU_AMOUNT_FALLBACK_CURRENCY).toUpperCase();
  }

  /** The currency a zone's amounts are saved in: its own, else the card's. */
  private zoneCurrency(zone: GeoZone): string {
    return zone.currency || this.rateCurrency;
  }

  private fromApiSurgeSettings(settings: any): SurgeSettings | null {
    if (!settings) return null;
    return {
      max_surge: settings.maxSurgeMultiplier ?? 3,
      k_factor: 1.5,
      activation_threshold: settings.triggerDriverCountBelow ?? 0,
      inflection_point: settings.triggerRideRequestsAbove ?? 0,
    };
  }

  private fromApiZone(zone: any): GeoZone {
    return {
      id: zone.id,
      name: zone.name,
      polygon_coordinates: zone.polygon_coordinates ?? zone.polygonCoordinates ?? [],
      base_fare_override: rouAmountValue((zone.baseFareOverride ?? zone.base_fare_override) as RouAmountLike),
      per_km_override: zone.per_km_override ?? zone.perKmOverride ?? null,
      is_active: zone.is_active ?? zone.active ?? true,
      ...zoneAreaFieldsFromApi(zone),
    };
  }

  private fromApiCalcResult(result: any): CalcResult {
    const vehicleType = this.calcForm.value.vehicle_type;
    const rate = this.draftConfig.vehicle_rates[vehicleType] || EMPTY_VEHICLE_RATE;
    const distanceCost = (Number(this.calcForm.value.distance_km) || 0) * (rate.per_km_rate || 0);
    const timeCost = (Number(this.calcForm.value.ride_minutes) || 0) * (rate.per_minute_rate || 0);
    const total = result.total_fare ?? result.totalFare;
    const base = result.base_fare ?? result.baseFare;
    return {
      base_fare: rouAmountValue(base) ?? 0,
      distance_cost: rouAmountValue(result.distance_cost) ?? distanceCost,
      time_cost: rouAmountValue(result.time_cost) ?? timeCost,
      surge_multiplier: result.surge_multiplier ?? result.surgeMultiplier ?? 1,
      night_multiplier: result.night_multiplier ?? 1,
      total_fare: rouAmountValue(total) ?? 0,
      geo_zone_override: result.geo_zone_override ?? null,
      currency: rouAmountCode(total, rouAmountCode(base, this.rateCurrency)),
    };
  }

  private fromApiSurgeHistory(entry: any): SurgeHistoryEntry {
    const driversOnline = Number(entry.driversOnline ?? entry.drivers_online ?? 0);
    const activeRequests = Number(entry.activeRideRequests ?? entry.active_ride_requests ?? 0);
    return {
      id: entry.id,
      zone: entry.zone ?? entry.zoneId ?? entry.zone_id ?? '',
      surge_multiplier: entry.surge_multiplier ?? entry.surgeMultiplier ?? 1,
      ratio: entry.ratio ?? (driversOnline > 0 ? activeRequests / driversOnline : activeRequests),
      created_at: entry.created_at ?? entry.recordedAt ?? entry.createdAt ?? '',
    };
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }

  private normalizeVehicleRates(vehicleRates: Record<string, VehicleRate>): Record<string, VehicleRate> {
    return Object.entries(vehicleRates || {}).reduce((acc, [vehicle, rate]) => {
      acc[this.toVehicleTypeEnum(vehicle)] = rate;
      return acc;
    }, {} as Record<string, VehicleRate>);
  }

  private withVehicleTypeDefaults(vehicleRates: Record<string, VehicleRate>): Record<string, VehicleRate> {
    return withOfferedTypeRows(this.normalizeVehicleRates(vehicleRates), this.vehicleTypes, EMPTY_VEHICLE_RATE);
  }

  private toVehicleTypeEnum(vehicle: string): string {
    return vehicle.trim().replace(/[-\s]+/g, '_').toUpperCase();
  }
}
