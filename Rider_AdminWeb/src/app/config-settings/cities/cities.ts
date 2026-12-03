import { Component, DestroyRef, ElementRef, LOCALE_ID, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { MapPoint } from '../../shared/map/admin-map.models';
import {
  AREA_CENTER_MARKER_STYLE,
  AREA_CIRCLE_STYLE,
  AREA_DRAFT_POINT_STYLE,
  AREA_DRAFT_POLYGON_STYLE,
  AREA_MAP_DEFAULT_CENTER,
  AREA_OTHER_POLYGON_STYLE,
} from '../../shared/map/area-map.constants';
import { AreaMapShape } from '../../shared/map/area-map.models';
import { circleBoxPoints, polygonCentroid, roundCoordinate } from '../../shared/map/geo-area.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { PendingConfirm, focusLater, revealConfirmBar } from '../inline-confirm.models';
import {
  CITY_ACTIVE_LABEL_KEYS,
  CITY_AREA_LABEL_KEYS,
  CITY_BOUNDARY_MAX_POINTS,
  CITY_CODE_MAX,
  CITY_CODE_MIN,
  CITY_CODE_PATTERN,
  CITY_LAT_MAX,
  CITY_LAT_MIN,
  CITY_LNG_MAX,
  CITY_LNG_MIN,
  CITY_LOCATION_ID_MAX,
  CITY_MAP_HEIGHT_PX,
  CITY_NAME_MAX,
  CITY_RADIUS_MAX_KM,
  CITY_RADIUS_MIN_KM,
  CITY_SERVICE_STATUSES,
  CITY_SERVICE_STATUS_LABEL_KEYS,
  CITY_SERVICE_STATUS_TONES,
  CITY_STAT_TILES,
  CITY_TABLE_COLUMNS,
  CITY_TIERS,
  CITY_TIER_LABEL_KEYS,
  CITY_TIMEZONE_MAX,
  CityStatField,
  DEFAULT_CITY_SERVICE_STATUS,
  DEFAULT_CITY_TIMEZONE,
} from './cities.constants';
import { areaKind, boundaryErrorKey, boundaryOf, centreOf, centreTogetherValidator, serviceAreaPayload } from './cities.helpers';
import { CityFormTab, CityFormValue, CityMapMode, CityView } from './cities.models';
import { ConfigCitiesService, isValidTimezone, timezoneOptions } from './cities.service';

function timezoneValidator(control: AbstractControl<string>): ValidationErrors | null {
  const value = (control.value ?? '').trim();
  return !value || isValidTimezone(value) ? null : { timezone: true };
}

function notBlank(control: AbstractControl<string>): ValidationErrors | null {
  return (control.value ?? '').trim() ? null : { required: true };
}

/**
 * Cities master (`/config-settings/cities`): list, create, edit, activate / deactivate; each city's service area
 * (tier, booking status, a boundary drawn on the map or a centre + radius) and, for a saved city, its Dispatch & radius
 * settings tab.
 */
@Component({
  selector: 'app-config-cities',
  standalone: false,
  templateUrl: './cities.html',
  styleUrl: './cities.scss',
})
export class ConfigCities implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly locale = inject(LOCALE_ID);
  /** Whether the user may edit cities (CONFIG_CITY_UPDATE); hides the edit entry points otherwise. */
  readonly canUpdate = this.access.can('CONFIG_CITY_UPDATE');

  readonly codeMax = CITY_CODE_MAX;
  readonly nameMax = CITY_NAME_MAX;
  readonly timezoneMax = CITY_TIMEZONE_MAX;
  readonly timezones = timezoneOptions();
  readonly tiers = CITY_TIERS;
  readonly tierLabelKeys = CITY_TIER_LABEL_KEYS;
  readonly serviceStatuses = CITY_SERVICE_STATUSES;
  readonly serviceStatusLabelKeys = CITY_SERVICE_STATUS_LABEL_KEYS;
  readonly locationIdMax = CITY_LOCATION_ID_MAX;
  readonly radiusMin = CITY_RADIUS_MIN_KM;
  readonly radiusMax = CITY_RADIUS_MAX_KM;
  readonly maxBoundaryPoints = CITY_BOUNDARY_MAX_POINTS;
  readonly mapHeight = CITY_MAP_HEIGHT_PX;
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<CityView>[] = [];

  readonly cities = signal<CityView[]>([]);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly lastUpdated = signal<Date | null>(null);
  readonly query = signal('');
  readonly activeOnly = signal(false);
  readonly visible = computed(() => ConfigCitiesService.filter(this.cities(), this.query()));
  /** Number of active cities in the loaded list (stat card only). */
  readonly activeCount = computed(() => this.cities().filter((c) => c.active).length);
  /** Headline tiles: total, active and inactive cities in the loaded list. */
  readonly statCards = computed<RouStatCardItem[]>(() => {
    const counts: Record<CityStatField, number> = {
      total: this.cities().length,
      active: this.activeCount(),
      inactive: this.cities().length - this.activeCount(),
    };
    return CITY_STAT_TILES.map((t) => ({ label: this.translate.instant(t.labelKey), value: counts[t.field], icon: t.icon, tone: t.tone }));
  });

  /** True while the in-page create / edit section replaces the list. */
  readonly drawerOpen = signal(false);
  /** Action awaiting inline confirmation. */
  readonly pending = signal<PendingConfirm | null>(null);
  @ViewChild('formHeading') private formHeading?: ElementRef<HTMLElement>;
  private originEl: HTMLElement | null = null;
  readonly editing = signal<CityView | null>(null);
  readonly saving = signal(false);
  readonly busyCode = signal<string | null>(null);
  /** Tab of the editor: details (with the map) or the city's dispatch & radius settings (saved cities only). */
  readonly formTab = signal<CityFormTab>('details');
  /** What a click on the map does: add a boundary point or set the centre. */
  readonly mapMode = signal<CityMapMode>('boundary');
  /** Boundary being drawn, in click order. */
  readonly boundary = signal<MapPoint[]>([]);
  /** Shapes on the editor map: other cities for context, this city's boundary, centre and radius. */
  readonly mapShapes = signal<AreaMapShape[]>([]);
  /** The editor map's view is fitted to these when the editor opens. */
  readonly mapFit = signal<MapPoint[]>([]);
  /** First centre of the editor map. */
  mapCenter: MapPoint = AREA_MAP_DEFAULT_CENTER;
  /** Message key of the boundary's problem, or null. */
  readonly boundaryError = computed(() => boundaryErrorKey(this.boundary()));

  readonly form = this.fb.nonNullable.group(
    {
      code: ['', [Validators.required, Validators.minLength(CITY_CODE_MIN), Validators.maxLength(CITY_CODE_MAX), Validators.pattern(CITY_CODE_PATTERN)]],
      name: ['', [Validators.required, Validators.maxLength(CITY_NAME_MAX), notBlank]],
      timezone: [DEFAULT_CITY_TIMEZONE, [Validators.required, Validators.maxLength(CITY_TIMEZONE_MAX), timezoneValidator]],
      tier: [''],
      serviceStatus: [DEFAULT_CITY_SERVICE_STATUS as string],
      centerLat: [null as number | null, [Validators.min(CITY_LAT_MIN), Validators.max(CITY_LAT_MAX)]],
      centerLng: [null as number | null, [Validators.min(CITY_LNG_MIN), Validators.max(CITY_LNG_MAX)]],
      serviceRadiusKm: [null as number | null, [Validators.min(CITY_RADIUS_MIN_KM), Validators.max(CITY_RADIUS_MAX_KM)]],
      locationId: ['', [Validators.maxLength(CITY_LOCATION_ID_MAX)]],
    },
    { validators: [centreTogetherValidator] },
  );

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.refreshMapShapes());
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service
      .list(this.activeOnly())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => {
          this.cities.set(list ?? []);
          this.lastUpdated.set(new Date());
        },
        error: (e) => this.loadError.set(this.errors.messageFor(e, 'adminConfigCities.loadError')),
      });
  }

  setActiveOnly(value: boolean): void {
    this.activeOnly.set(value);
    this.load();
  }

  onQuery(event: Event): void {
    this.query.set((event.target as HTMLInputElement).value);
  }

  onActiveOnly(event: Event): void {
    this.setActiveOnly((event.target as HTMLInputElement).checked);
  }

  statusLabel(city: CityView): string {
    return this.translate.instant(CITY_ACTIVE_LABEL_KEYS[city.active ? 'true' : 'false']);
  }

  /** Translated tier, the raw code when it has no label, or "—" when there is none. */
  tierLabel(code: string | null | undefined): string {
    const key = code ? CITY_TIER_LABEL_KEYS[code] : undefined;
    return key ? this.translate.instant(key) : code || this.translate.instant('adminShared.fields.none');
  }

  /** Translated booking status (a city saved before statuses existed is LIVE), the raw code when unknown. */
  serviceStatusLabel(code: string | null | undefined): string {
    const value = code || DEFAULT_CITY_SERVICE_STATUS;
    const key = CITY_SERVICE_STATUS_LABEL_KEYS[value];
    return key ? this.translate.instant(key) : value;
  }

  serviceStatusTone(code: string | null | undefined): StatusTone {
    return statusTone(CITY_SERVICE_STATUS_TONES, code || DEFAULT_CITY_SERVICE_STATUS);
  }

  /** "Boundary (12 points)", "Circle, 15 km" or "Not set". */
  areaLabel(city: CityView): string {
    const kind = areaKind(city);
    const params = kind === 'boundary' ? { count: boundaryOf(city).length } : { km: city.serviceRadiusKm ?? 0 };
    return this.translate.instant(CITY_AREA_LABEL_KEYS[kind], params);
  }

  openCreate(): void {
    this.editing.set(null);
    this.form.reset({
      code: '',
      name: '',
      timezone: DEFAULT_CITY_TIMEZONE,
      tier: '',
      serviceStatus: DEFAULT_CITY_SERVICE_STATUS,
      centerLat: null,
      centerLng: null,
      serviceRadiusKm: null,
      locationId: '',
    });
    this.form.controls.code.enable();
    this.boundary.set([]);
    this.showForm();
  }

  openEdit(city: CityView): void {
    if (!this.canUpdate) return;
    this.editing.set(city);
    const centre = centreOf(city);
    this.form.reset({
      code: city.code,
      name: city.name,
      timezone: city.timezone,
      tier: city.tier ?? '',
      serviceStatus: city.serviceStatus || DEFAULT_CITY_SERVICE_STATUS,
      centerLat: centre ? centre[0] : null,
      centerLng: centre ? centre[1] : null,
      serviceRadiusKm: city.serviceRadiusKm ?? null,
      locationId: city.locationId ?? '',
    });
    this.form.controls.code.disable();
    this.boundary.set(boundaryOf(city));
    this.showForm();
  }

  closeDrawer(): void {
    if (this.saving()) return;
    this.hideForm();
  }

  cancelPending(): void {
    this.pending.set(null);
  }

  confirmPending(): void {
    const p = this.pending();
    this.pending.set(null);
    p?.run();
  }

  /** The dispatch tab exists only for a saved city (its settings are keyed on the city code). */
  selectFormTab(tab: CityFormTab): void {
    if (tab === 'dispatch' && !this.editing()) return;
    this.formTab.set(tab);
  }

  setMapMode(mode: CityMapMode): void {
    this.mapMode.set(mode);
  }

  /** A click on the editor map: adds a boundary point, or moves the centre, by the chosen mode. */
  onMapClick(point: MapPoint): void {
    if (this.saving()) return;
    const rounded: MapPoint = [roundCoordinate(point[0]), roundCoordinate(point[1])];
    if (this.mapMode() === 'centre') {
      this.form.patchValue({ centerLat: rounded[0], centerLng: rounded[1] });
      return;
    }
    if (this.boundary().length >= CITY_BOUNDARY_MAX_POINTS) return;
    this.boundary.update((points) => [...points, rounded]);
    this.refreshMapShapes();
  }

  removeLastPoint(): void {
    this.boundary.update((points) => points.slice(0, -1));
    this.refreshMapShapes();
  }

  clearBoundary(): void {
    this.boundary.set([]);
    this.refreshMapShapes();
  }

  /** Puts the city centre in the middle of the drawn boundary. */
  centreOnBoundary(): void {
    const centre = polygonCentroid(this.boundary());
    if (centre) this.form.patchValue({ centerLat: centre[0], centerLng: centre[1] });
  }

  clearCentre(): void {
    this.form.patchValue({ centerLat: null, centerLng: null });
  }

  /** Redraws the editor map from the form and the drawn points. */
  refreshMapShapes(): void {
    const editingCode = this.editing()?.code ?? null;
    const shapes: AreaMapShape[] = this.cities()
      .filter((c) => c.code !== editingCode)
      .map((c) => ({ kind: 'polygon' as const, points: boundaryOf(c), style: AREA_OTHER_POLYGON_STYLE, label: `${c.name} · ${c.code}` }))
      .filter((p) => p.points.length >= 3);
    const points = this.boundary();
    if (points.length >= 3) shapes.push({ kind: 'polygon', points, style: AREA_DRAFT_POLYGON_STYLE });
    points.forEach((p, i) => shapes.push({ kind: 'marker', point: p, style: AREA_DRAFT_POINT_STYLE, label: String(i + 1) }));
    const { centerLat, centerLng, serviceRadiusKm } = this.form.getRawValue();
    if (centerLat !== null && centerLng !== null && Number.isFinite(centerLat) && Number.isFinite(centerLng)) {
      const centre: MapPoint = [centerLat, centerLng];
      if (serviceRadiusKm && serviceRadiusKm > 0) {
        shapes.push({ kind: 'circle', center: centre, radiusKm: serviceRadiusKm, style: AREA_CIRCLE_STYLE });
      }
      shapes.push({ kind: 'marker', point: centre, style: AREA_CENTER_MARKER_STYLE, label: this.translate.instant('adminConfigCities.map.centre') });
    }
    this.mapShapes.set(shapes);
  }

  /** Where the editor map starts: the city's boundary, else its centre and radius, else the default view. */
  private fitForEditor(): MapPoint[] {
    const points = this.boundary();
    if (points.length) return points;
    const { centerLat, centerLng, serviceRadiusKm } = this.form.getRawValue();
    if (centerLat !== null && centerLng !== null) return circleBoxPoints([centerLat, centerLng], serviceRadiusKm || CITY_RADIUS_MIN_KM);
    return [];
  }

  private showForm(): void {
    this.originEl = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.pending.set(null);
    this.formTab.set('details');
    this.mapMode.set('boundary');
    const fit = this.fitForEditor();
    this.mapCenter = polygonCentroid(fit) ?? AREA_MAP_DEFAULT_CENTER;
    this.mapFit.set(fit);
    this.refreshMapShapes();
    this.drawerOpen.set(true);
    focusLater(() => this.formHeading?.nativeElement);
  }

  private hideForm(): void {
    this.drawerOpen.set(false);
    focusLater(() => this.originEl);
  }

  upperCode(): void {
    const control = this.form.controls.code;
    const upper = control.value.toUpperCase();
    if (upper !== control.value) control.setValue(upper);
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.boundaryError() || this.saving()) return;
    const raw = this.form.getRawValue() as CityFormValue;
    const area = serviceAreaPayload(raw, this.boundary());
    const editing = this.editing();
    this.saving.set(true);
    const call = editing
      ? this.service.update(editing.code, { name: raw.name.trim(), timezone: raw.timezone.trim(), ...area })
      : this.service.create({ code: raw.code, name: raw.name, timezone: raw.timezone, ...area });
    call.pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant(editing ? 'adminConfigCities.toast.updated' : 'adminConfigCities.toast.created'));
        this.hideForm();
        this.load();
      },
      error: (e) => this.onSaveError(e),
    });
  }

  toggleActive(city: CityView): void {
    if (this.busyCode()) return;
    const activate = !city.active;
    this.pending.set({
      titleKey: activate ? 'adminConfigCities.activateTitle' : 'adminConfigCities.deactivateTitle',
      messageKey: activate ? 'adminConfigCities.activateBody' : 'adminConfigCities.deactivateBody',
      params: { name: city.name },
      variant: activate ? 'primary' : 'warning',
      confirmKey: activate ? 'adminConfigCities.activate' : 'adminConfigCities.deactivate',
      run: () => {
        this.busyCode.set(city.code);
        (activate ? this.service.activate(city.code) : this.service.deactivate(city.code))
          .pipe(finalize(() => this.busyCode.set(null)), takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: () => {
              this.notifier.success(this.translate.instant(activate ? 'adminConfigCities.toast.activated' : 'adminConfigCities.toast.deactivated'));
              this.load();
            },
            error: (e) => this.errors.notify(e, 'adminConfigCities.saveError'),
          });
      },
    });
    revealConfirmBar();
  }

  private buildColumns(): RouCommonTableColumn<CityView>[] {
    const renders: Readonly<Record<string, (row: CityView) => string>> = {
      name: (c) => `${c.name} · ${c.code}`,
      active: (c) => this.statusLabel(c),
      tier: (c) => this.tierLabel(c.tier),
      serviceStatus: (c) => this.serviceStatusLabel(c.serviceStatus),
      serviceArea: (c) => this.areaLabel(c),
      updatedAt: (c) => `${this.rouTimezone.formatDateTime(c.updatedAt, 'medium', this.locale)} · ${c.updatedBy || this.translate.instant('adminShared.fields.none')}`,
    };
    return CITY_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
  }

  private onSaveError(err: unknown): void {
    let matched = false;
    for (const fe of this.errors.fieldErrorsFor(err)) {
      const control = this.form.get(fe.field);
      if (control) {
        control.setErrors({ server: fe.message });
        control.markAsTouched();
        matched = true;
      }
    }
    if (!matched) this.errors.notify(err, 'adminConfigCities.saveError');
  }
}
