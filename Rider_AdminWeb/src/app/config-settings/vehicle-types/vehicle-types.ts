import { Component, DestroyRef, ElementRef, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { CityView } from '../cities/cities.models';
import { ConfigCitiesService } from '../cities/cities.service';
import { PendingConfirm, focusLater, revealConfirmBar } from '../inline-confirm.models';
import {
  EMPTY_VEHICLE_TYPE_FORM,
  VEHICLE_CATEGORIES,
  VEHICLE_CATEGORY_LABEL_KEYS,
  VEHICLE_TYPE_CAPACITY_MAX,
  VEHICLE_TYPE_CAPACITY_MIN,
  VEHICLE_TYPE_CODE_PATTERN,
  VEHICLE_TYPE_ICON_MAX,
  VEHICLE_TYPE_NAME_MAX,
  VEHICLE_TYPE_TABLE_COLUMNS,
} from './vehicle-types.constants';
import { availableInCity, filterVehicleTypes, hasCitySwitch, sortVehicleTypes, vehicleTypePatch } from './vehicle-types.helpers';
import { CitySwitchView, CreateVehicleTypeRequest, VehicleCategory, VehicleTypeFormValue, VehicleTypeView } from './vehicle-types.models';
import { ConfigVehicleTypesService } from './vehicle-types.service';

/**
 * Vehicle types (`/config-settings/vehicle-types`): what can be booked (bike, scooty, auto, cabs) and the passengers each
 * seats. A type is on or off by default; each city can switch it on or off for itself. Capacity is a display and
 * validation limit and does not filter drivers.
 */
@Component({
  selector: 'app-config-vehicle-types',
  standalone: false,
  templateUrl: './vehicle-types.html',
  styleUrl: './vehicle-types.scss',
})
export class ConfigVehicleTypes implements OnInit {
  private readonly service = inject(ConfigVehicleTypesService);
  private readonly cityService = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);

  /** Whether the user may change a type (CONFIG_VEHICLE_TYPE_UPDATE); hides the edit entry points otherwise. */
  readonly canUpdate = this.access.can('CONFIG_VEHICLE_TYPE_UPDATE');
  readonly canDeactivate = this.access.can('CONFIG_VEHICLE_TYPE_DEACTIVATE_UPDATE');
  readonly canSwitchCities = this.access.can('CONFIG_VEHICLE_TYPE_CITY_UPDATE');
  readonly canViewCitySwitches = this.access.can('CONFIG_VEHICLE_TYPE_CITY_LIST_READ');

  readonly nameMax = VEHICLE_TYPE_NAME_MAX;
  readonly iconMax = VEHICLE_TYPE_ICON_MAX;
  readonly capacityMin = VEHICLE_TYPE_CAPACITY_MIN;
  readonly capacityMax = VEHICLE_TYPE_CAPACITY_MAX;
  readonly categories = VEHICLE_CATEGORIES;
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<VehicleTypeView>[] = [];

  readonly types = signal<VehicleTypeView[]>([]);
  readonly query = signal('');
  readonly visible = computed(() => filterVehicleTypes(sortVehicleTypes(this.types()), this.query()));
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly lastUpdated = signal<Date | null>(null);

  /** True while the in-page create / edit section replaces the list. */
  readonly drawerOpen = signal(false);
  readonly editing = signal<VehicleTypeView | null>(null);
  readonly saving = signal(false);
  readonly busyCode = signal<string | null>(null);
  /** Action awaiting inline confirmation. */
  readonly pending = signal<PendingConfirm | null>(null);
  @ViewChild('formHeading') private formHeading?: ElementRef<HTMLElement>;
  private originEl: HTMLElement | null = null;

  /** Active cities and the edited type's own city switches, for the cities panel. */
  readonly cities = signal<CityView[]>([]);
  readonly switches = signal<CitySwitchView[]>([]);
  readonly citiesLoading = signal(false);
  readonly busyCity = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(VEHICLE_TYPE_CODE_PATTERN)]],
    name: ['', [Validators.required, Validators.maxLength(VEHICLE_TYPE_NAME_MAX)]],
    category: ['FOUR_WHEELER' as VehicleCategory, [Validators.required]],
    passengerCapacity: [4 as number | null, [Validators.required, Validators.min(VEHICLE_TYPE_CAPACITY_MIN), Validators.max(VEHICLE_TYPE_CAPACITY_MAX)]],
    airConditioned: [false],
    icon: ['', [Validators.maxLength(VEHICLE_TYPE_ICON_MAX)]],
    sortOrder: [0 as number | null],
    active: [true],
  });

  ngOnInit(): void {
    // The headings are read once the language file is loaded and again when the language changes; read at once they would show raw keys.
    this.translate.stream(VEHICLE_TYPE_TABLE_COLUMNS.map((c) => c.labelKey)).pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => { this.columns = this.buildColumns(); });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service
      .list()
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (list) => {
          this.types.set(list ?? []);
          this.lastUpdated.set(new Date());
        },
        error: (e) => this.loadError.set(this.errors.messageFor(e, 'adminConfigVehicleTypes.loadError')),
      });
  }

  setQuery(value: string): void {
    this.query.set(value);
  }

  categoryLabel(code: string): string {
    const key = VEHICLE_CATEGORY_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  /** Whether the user may flip this type's default: activating needs UPDATE, deactivating its own privilege. */
  canToggle(type: VehicleTypeView): boolean {
    return type.active ? this.canDeactivate : this.canUpdate;
  }

  openCreate(): void {
    if (this.saving()) return;
    this.editing.set(null);
    this.switches.set([]);
    this.form.reset({ ...EMPTY_VEHICLE_TYPE_FORM });
    this.form.controls.code.enable();
    this.form.controls.category.enable();
    this.showForm();
  }

  openEdit(type: VehicleTypeView): void {
    if (!this.canUpdate) return;
    this.editing.set(type);
    this.form.reset({
      code: type.code,
      name: type.name,
      category: type.category as VehicleCategory,
      passengerCapacity: type.passengerCapacity,
      airConditioned: type.airConditioned,
      icon: type.icon ?? '',
      sortOrder: type.sortOrder,
      active: type.active,
    });
    // The code and category are fixed once a type exists; apps and rate cards refer to them.
    this.form.controls.code.disable();
    this.form.controls.category.disable();
    this.showForm();
    this.loadCities(type);
  }

  closeDrawer(): void {
    if (this.saving()) return;
    this.hideForm();
  }

  upperCode(): void {
    const c = this.form.controls.code;
    const upper = c.value.toUpperCase();
    if (upper !== c.value) c.setValue(upper);
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    const value = this.form.getRawValue() as VehicleTypeFormValue;
    const editing = this.editing();
    if (editing) {
      const patch = vehicleTypePatch(editing, value);
      if (Object.keys(patch).length === 0) {
        this.hideForm();
        return;
      }
      this.run(this.service.update(editing.code, patch));
      return;
    }
    const request: CreateVehicleTypeRequest = {
      code: value.code,
      name: value.name,
      category: value.category,
      passengerCapacity: value.passengerCapacity as number,
      airConditioned: value.airConditioned,
      icon: value.icon.trim() ? value.icon.trim() : null,
      sortOrder: value.sortOrder ?? 0,
      active: value.active,
    };
    this.run(this.service.create(request));
  }

  toggleActive(type: VehicleTypeView): void {
    if (this.busyCode() !== null || !this.canToggle(type)) return;
    const activate = !type.active;
    this.pending.set({
      titleKey: activate ? 'adminConfigVehicleTypes.activateTitle' : 'adminConfigVehicleTypes.deactivateTitle',
      messageKey: activate ? 'adminConfigVehicleTypes.activateBody' : 'adminConfigVehicleTypes.deactivateBody',
      params: { name: type.name },
      variant: activate ? 'primary' : 'warning',
      run: () => {
        this.busyCode.set(type.code);
        (activate ? this.service.activate(type.code) : this.service.deactivate(type.code))
          .pipe(finalize(() => this.busyCode.set(null)), takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: () => {
              this.notifier.success(this.translate.instant(activate ? 'adminConfigVehicleTypes.toast.activated' : 'adminConfigVehicleTypes.toast.deactivated'));
              this.load();
            },
            error: (e) => this.errors.notify(e, 'adminConfigVehicleTypes.saveError'),
          });
      },
    });
    revealConfirmBar();
  }

  cancelPending(): void {
    this.pending.set(null);
  }

  confirmPending(): void {
    const p = this.pending();
    this.pending.set(null);
    p?.run();
  }

  /** Whether the edited type is available in a city: the city's own switch, else the type's default. */
  cityAvailable(cityCode: string): boolean {
    const type = this.editing();
    return type ? availableInCity(type, this.switches(), cityCode) : false;
  }

  /** True when the city has its own switch, so it no longer follows the default. */
  cityOverrides(cityCode: string): boolean {
    return hasCitySwitch(this.switches(), cityCode);
  }

  toggleCity(city: CityView): void {
    const type = this.editing();
    if (!type || this.busyCity() !== null || !this.canSwitchCities) return;
    const enabled = !this.cityAvailable(city.code);
    this.busyCity.set(city.code);
    this.service
      .setCitySwitch(type.code, city.code, enabled)
      .pipe(finalize(() => this.busyCity.set(null)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (saved) => {
          this.switches.set([...this.switches().filter((s) => s.cityCode !== saved.cityCode), saved]);
          this.notifier.success(this.translate.instant(enabled ? 'adminConfigVehicleTypes.toast.cityOn' : 'adminConfigVehicleTypes.toast.cityOff', { city: city.name }));
        },
        error: (e) => this.errors.notify(e, 'adminConfigVehicleTypes.saveError'),
      });
  }

  private loadCities(type: VehicleTypeView): void {
    this.cities.set([]);
    this.switches.set([]);
    if (!this.canViewCitySwitches) return;
    this.citiesLoading.set(true);
    this.cityService
      .list(true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.cities.set(list ?? []), error: () => this.cities.set([]) });
    this.service
      .citySwitches(type.code)
      .pipe(finalize(() => this.citiesLoading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.switches.set(list ?? []), error: () => this.switches.set([]) });
  }

  private run(call: ReturnType<ConfigVehicleTypesService['create']>): void {
    this.saving.set(true);
    call.pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant('adminConfigVehicleTypes.toast.saved'));
        this.hideForm();
        this.load();
      },
      error: (e) => this.onSaveError(e),
    });
  }

  private showForm(): void {
    this.originEl = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.pending.set(null);
    this.drawerOpen.set(true);
    focusLater(() => this.formHeading?.nativeElement);
  }

  private hideForm(): void {
    this.drawerOpen.set(false);
    focusLater(() => this.originEl);
  }

  private buildColumns(): RouCommonTableColumn<VehicleTypeView>[] {
    const yes = (v: boolean): string => this.translate.instant(v ? 'adminConfigVehicleTypes.yes' : 'adminConfigVehicleTypes.no');
    const renders: Readonly<Record<string, (row: VehicleTypeView) => string>> = {
      name: (t) => `${t.name} · ${t.code}`,
      category: (t) => this.categoryLabel(t.category),
      capacity: (t) => String(t.passengerCapacity),
      airConditioned: (t) => yes(t.airConditioned),
      sortOrder: (t) => String(t.sortOrder),
      active: (t) => this.translate.instant(t.active ? 'adminConfigVehicleTypes.defaultOn' : 'adminConfigVehicleTypes.defaultOff'),
    };
    return VEHICLE_TYPE_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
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
    if (!matched) this.errors.notify(err, 'adminConfigVehicleTypes.saveError');
  }
}
