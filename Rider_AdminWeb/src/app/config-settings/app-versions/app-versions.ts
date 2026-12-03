import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { PageView } from '../../shared/models/api-envelopes.models';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { PendingConfirm, focusLater, revealConfirmBar } from '../inline-confirm.models';
import { ConfigCitiesService } from '../cities/cities.service';
import {
  APP_CODES,
  APP_LABEL_KEYS,
  APP_VERSION_ACTIVE_FILTERS,
  APP_VERSION_CITY_PATTERN,
  APP_VERSION_MESSAGE_MAX,
  APP_VERSION_PAGE_SIZE,
  APP_VERSION_PAGE_SIZE_OPTIONS,
  APP_VERSION_PATTERN,
  APP_VERSION_TABLE_COLUMNS,
  EMPTY_APP_VERSION_FILTER,
  PLATFORM_CODES,
  PLATFORM_LABEL_KEYS,
} from './app-versions.constants';
import { AppVersionFilter, AppVersionFormValue, AppVersionView } from './app-versions.models';
import { ConfigAppVersionsService, compareVersions } from './app-versions.service';

/** minVersion must not be above latestVersion (the server rejects it too). */
export const minAboveLatestValidator: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const min = ((group.get('minVersion')?.value as string) ?? '').trim();
  const latest = ((group.get('latestVersion')?.value as string) ?? '').trim();
  if (!APP_VERSION_PATTERN.test(min) || !APP_VERSION_PATTERN.test(latest)) return null;
  return compareVersions(min, latest) > 0 ? { minAboveLatest: true } : null;
};

/** App versions (`/config-settings/app-versions`): filtered list, create / edit drawer, toggle, delete. */
@Component({
  selector: 'app-config-app-versions',
  standalone: false,
  templateUrl: './app-versions.html',
  styleUrl: './app-versions.scss',
})
export class ConfigAppVersions implements OnInit {
  private readonly service = inject(ConfigAppVersionsService);
  private readonly cityService = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);
  /** Whether the user may change app versions (CONFIG_APP_VERSION_UPDATE); hides the edit entry points otherwise. */
  readonly canUpdate = this.access.can('CONFIG_APP_VERSION_UPDATE');

  readonly messageMax = APP_VERSION_MESSAGE_MAX;
  readonly platforms = PLATFORM_CODES;
  readonly activeFilters = APP_VERSION_ACTIVE_FILTERS;
  readonly pageSizeOptions = APP_VERSION_PAGE_SIZE_OPTIONS;
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<AppVersionView>[] = [];

  readonly rows = signal<AppVersionView[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(APP_VERSION_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly lastUpdated = signal<Date | null>(null);
  readonly filter = signal<AppVersionFilter>({ ...EMPTY_APP_VERSION_FILTER });
  readonly cityCodes = signal<string[]>([]);
  readonly appChoices = signal<string[]>([...APP_CODES]);

  /** True while the in-page create / edit section replaces the list. */
  readonly drawerOpen = signal(false);
  /** Action awaiting inline confirmation. */
  readonly pending = signal<PendingConfirm | null>(null);
  @ViewChild('formHeading') private formHeading?: ElementRef<HTMLElement>;
  private originEl: HTMLElement | null = null;
  readonly editing = signal<AppVersionView | null>(null);
  readonly saving = signal(false);
  readonly busyId = signal<number | null>(null);

  readonly form = this.fb.nonNullable.group(
    {
      app: [APP_CODES[0], [Validators.required]],
      platform: [PLATFORM_CODES[0], [Validators.required]],
      minVersion: ['', [Validators.required, Validators.pattern(APP_VERSION_PATTERN)]],
      latestVersion: ['', [Validators.required, Validators.pattern(APP_VERSION_PATTERN)]],
      forceUpdate: [false],
      message: ['', [Validators.maxLength(APP_VERSION_MESSAGE_MAX)]],
      cityCode: ['', [Validators.pattern(APP_VERSION_CITY_PATTERN)]],
      active: [true],
    },
    { validators: [minAboveLatestValidator] },
  );

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.load();
    this.cityService
      .list(true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.cityCodes.set((list ?? []).map((c) => c.code)), error: () => this.cityCodes.set([]) });
  }

  load(page = this.page()): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service
      .list(page, this.pageSize(), this.filter())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (view: PageView<AppVersionView>) => {
          this.rows.set(view.items);
          this.total.set(view.total);
          this.page.set(view.page);
          this.lastUpdated.set(new Date());
        },
        error: (e) => this.loadError.set(this.errors.messageFor(e, 'adminConfigAppVersions.loadError')),
      });
  }

  patchFilter(patch: Partial<AppVersionFilter>): void {
    this.filter.set({ ...this.filter(), ...patch });
  }

  applyFilter(): void {
    this.load(1);
  }

  resetFilter(): void {
    this.filter.set({ ...EMPTY_APP_VERSION_FILTER });
    this.load(1);
  }

  onActiveFilter(value: string): void {
    this.patchFilter({ active: value === 'all' ? null : value === 'true' });
    this.load(1);
  }

  activeFilterValue(): string {
    const a = this.filter().active;
    return a === null ? 'all' : String(a);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
    this.load(1);
  }

  appLabel(code: string): string {
    const key = APP_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  platformLabel(code: string): string {
    const key = PLATFORM_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  openCreate(): void {
    this.editing.set(null);
    this.appChoices.set([...APP_CODES]);
    this.form.reset({ app: APP_CODES[0], platform: PLATFORM_CODES[0], minVersion: '', latestVersion: '', forceUpdate: false, message: '', cityCode: '', active: true });
    this.showForm();
  }

  openEdit(row: AppVersionView): void {
    if (!this.canUpdate) return;
    this.editing.set(row);
    this.appChoices.set(APP_CODES.includes(row.app) ? [...APP_CODES] : [...APP_CODES, row.app]);
    this.form.reset({
      app: row.app,
      platform: row.platform,
      minVersion: row.minVersion,
      latestVersion: row.latestVersion,
      forceUpdate: row.forceUpdate,
      message: row.message ?? '',
      cityCode: row.cityCode ?? '',
      active: row.active,
    });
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

  upperCity(): void {
    const c = this.form.controls.cityCode;
    const upper = c.value.toUpperCase();
    if (upper !== c.value) c.setValue(upper);
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    const value = this.form.getRawValue() as AppVersionFormValue;
    const editing = this.editing();
    this.saving.set(true);
    const call = editing ? this.service.update(editing.id, value) : this.service.create(value);
    call.pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant('adminConfigContent.toast.saved'));
        this.hideForm();
        this.load();
      },
      error: (e) => this.onSaveError(e),
    });
  }

  toggleActive(row: AppVersionView): void {
    if (this.busyId() !== null) return;
    const activate = !row.active;
    this.pending.set({
        titleKey: activate ? 'adminConfigAppVersions.activateTitle' : 'adminConfigAppVersions.deactivateTitle',
        messageKey: activate ? 'adminConfigAppVersions.activateBody' : 'adminConfigAppVersions.deactivateBody',
        variant: activate ? 'primary' : 'warning',
        run: () => {
        this.busyId.set(row.id);
        this.service
          .setActive(row, activate)
          .pipe(finalize(() => this.busyId.set(null)), takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: () => {
              this.notifier.success(this.translate.instant(activate ? 'adminConfigContent.toast.activated' : 'adminConfigContent.toast.deactivated'));
              this.load();
            },
            error: (e) => this.errors.notify(e, 'adminConfigContent.saveError'),
          });
      },
    });
    revealConfirmBar();
  }

  remove(row: AppVersionView): void {
    if (this.busyId() !== null) return;
    this.pending.set({
        titleKey: 'adminConfigContent.delete.title',
        messageKey: 'adminConfigAppVersions.deleteBody',
        variant: 'danger',
        confirmKey: 'adminShared.buttons.delete',
        run: () => {
        this.busyId.set(row.id);
        this.service
          .remove(row.id)
          .pipe(finalize(() => this.busyId.set(null)), takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: () => {
              this.notifier.success(this.translate.instant('adminConfigContent.toast.deleted'));
              this.load(this.rows().length === 1 && this.page() > 1 ? this.page() - 1 : this.page());
            },
            error: (e) => this.errors.notify(e, 'adminConfigContent.deleteError'),
          });
      },
    });
    revealConfirmBar();
  }

  private buildColumns(): RouCommonTableColumn<AppVersionView>[] {
    const renders: Readonly<Record<string, (row: AppVersionView) => string>> = {
      app: (r) => `${this.appLabel(r.app)} · ${this.platformLabel(r.platform)} · ${r.cityCode || this.translate.instant('adminConfigContent.allCities')}`,
      forceUpdate: (r) => this.translate.instant(r.forceUpdate ? 'adminShared.fields.yes' : 'adminShared.fields.no'),
      active: (r) => this.translate.instant(r.active ? 'adminConfigContent.active' : 'adminConfigContent.inactive'),
    };
    return APP_VERSION_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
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
    if (!matched) this.errors.notify(err, 'adminConfigContent.saveError');
  }
}
