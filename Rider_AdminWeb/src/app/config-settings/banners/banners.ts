import { Component, DestroyRef, ElementRef, LOCALE_ID, OnInit, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { PageView } from '../../shared/models/api-envelopes.models';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { PendingConfirm, focusLater, revealConfirmBar } from '../inline-confirm.models';
import { ConfigCitiesService } from '../cities/cities.service';
import {
  BANNER_ACTIVE_FILTERS,
  BANNER_AUDIENCES,
  BANNER_AUDIENCE_LABEL_KEYS,
  BANNER_LANGUAGES,
  BANNER_LANGUAGE_LABEL_KEYS,
  BANNER_ORDER_MIN,
  BANNER_PAGE_SIZE,
  BANNER_TABLE_COLUMNS,
  BANNER_TITLE_MAX,
  BANNER_URL_MAX,
  BANNER_URL_PATTERN,
  CONTENT_CITY_CODE_PATTERN,
  CONTENT_PAGE_SIZE_OPTIONS,
  EMPTY_BANNER_FILTER,
} from './banners.constants';
import { BannerFilter, BannerFormValue, BannerView } from './banners.models';
import { ConfigBannersService, instantToLocalInput, localInputToInstant } from './banners.service';

/** End must be after start when both are set. */
export const bannerWindowValidator: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const start = localInputToInstant(group.get('startsAt')?.value as string);
  const end = localInputToInstant(group.get('endsAt')?.value as string);
  return start && end && new Date(end).getTime() <= new Date(start).getTime() ? { endBeforeStart: true } : null;
};

/** Banners (`/config-settings/banners`): filtered list, create / edit drawer with preview, toggle, delete. */
@Component({
  selector: 'app-config-banners',
  standalone: false,
  templateUrl: './banners.html',
  styleUrl: './banners.scss',
})
export class ConfigBanners implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(ConfigBannersService);
  private readonly cityService = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly locale = inject(LOCALE_ID);
  /** Whether the user may change banners (CONFIG_BANNER_UPDATE); hides the edit entry points otherwise. */
  readonly canUpdate = this.access.can('CONFIG_BANNER_UPDATE');

  readonly titleMax = BANNER_TITLE_MAX;
  readonly urlMax = BANNER_URL_MAX;
  readonly orderMin = BANNER_ORDER_MIN;
  readonly languages = BANNER_LANGUAGES;
  readonly activeFilters = BANNER_ACTIVE_FILTERS;
  readonly pageSizeOptions = CONTENT_PAGE_SIZE_OPTIONS;
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<BannerView>[] = [];

  readonly rows = signal<BannerView[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(BANNER_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly lastUpdated = signal<Date | null>(null);
  readonly filter = signal<BannerFilter>({ ...EMPTY_BANNER_FILTER });
  readonly cityCodes = signal<string[]>([]);
  readonly audienceChoices = signal<string[]>([...BANNER_AUDIENCES]);

  /** True while the in-page create / edit section replaces the list. */
  readonly drawerOpen = signal(false);
  /** Action awaiting inline confirmation. */
  readonly pending = signal<PendingConfirm | null>(null);
  @ViewChild('formHeading') private formHeading?: ElementRef<HTMLElement>;
  private originEl: HTMLElement | null = null;
  readonly editing = signal<BannerView | null>(null);
  readonly saving = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly previewUrl = signal('');
  readonly previewFailed = signal(false);

  readonly form = this.fb.nonNullable.group(
    {
      title: ['', [Validators.required, Validators.maxLength(BANNER_TITLE_MAX)]],
      imageUrl: ['', [Validators.required, Validators.maxLength(BANNER_URL_MAX), Validators.pattern(BANNER_URL_PATTERN)]],
      linkUrl: ['', [Validators.maxLength(BANNER_URL_MAX), Validators.pattern(BANNER_URL_PATTERN)]],
      audience: ['ALL'],
      cityCode: ['', [Validators.pattern(CONTENT_CITY_CODE_PATTERN)]],
      language: [''],
      startsAt: [''],
      endsAt: [''],
      displayOrder: [0 as number | null, [Validators.min(BANNER_ORDER_MIN)]],
      active: [true],
    },
    { validators: [bannerWindowValidator] },
  );

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.load();
    this.cityService
      .list(true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.cityCodes.set((list ?? []).map((c) => c.code)), error: () => this.cityCodes.set([]) });
    this.form.controls.imageUrl.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.refreshPreview());
  }

  load(page = this.page()): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service
      .list(page, this.pageSize(), this.filter())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (view: PageView<BannerView>) => {
          this.rows.set(view.items);
          this.total.set(view.total);
          this.page.set(view.page);
          this.lastUpdated.set(new Date());
        },
        error: (e) => this.loadError.set(this.errors.messageFor(e, 'adminConfigBanners.loadError')),
      });
  }

  patchFilter(patch: Partial<BannerFilter>): void {
    this.filter.set({ ...this.filter(), ...patch });
  }

  applyFilter(): void {
    this.load(1);
  }

  resetFilter(): void {
    this.filter.set({ ...EMPTY_BANNER_FILTER });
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

  audienceLabel(code: string): string {
    const key = BANNER_AUDIENCE_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  languageLabel(code: string | null): string {
    if (!code) return this.translate.instant('adminConfigContent.allLanguages');
    const key = BANNER_LANGUAGE_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  openCreate(): void {
    this.editing.set(null);
    this.audienceChoices.set([...BANNER_AUDIENCES]);
    this.form.reset({ title: '', imageUrl: '', linkUrl: '', audience: 'ALL', cityCode: '', language: '', startsAt: '', endsAt: '', displayOrder: 0, active: true });
    this.refreshPreview();
    this.showForm();
  }

  openEdit(banner: BannerView): void {
    if (!this.canUpdate) return;
    this.editing.set(banner);
    this.audienceChoices.set(BANNER_AUDIENCES.includes(banner.audience) ? [...BANNER_AUDIENCES] : [...BANNER_AUDIENCES, banner.audience]);
    this.form.reset({
      title: banner.title,
      imageUrl: banner.imageUrl,
      linkUrl: banner.linkUrl ?? '',
      audience: banner.audience,
      cityCode: banner.cityCode ?? '',
      language: banner.language ?? '',
      startsAt: instantToLocalInput(banner.startsAt),
      endsAt: instantToLocalInput(banner.endsAt),
      displayOrder: banner.displayOrder,
      active: banner.active,
    });
    this.refreshPreview();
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

  refreshPreview(): void {
    const c = this.form.controls.imageUrl;
    this.previewFailed.set(false);
    this.previewUrl.set(c.valid ? c.value.trim() : '');
  }

  save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) return;
    const value = this.form.getRawValue() as BannerFormValue;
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

  toggleActive(banner: BannerView): void {
    if (this.busyId() !== null) return;
    const activate = !banner.active;
    this.pending.set({
        titleKey: activate ? 'adminConfigBanners.activateTitle' : 'adminConfigBanners.deactivateTitle',
        messageKey: activate ? 'adminConfigBanners.activateBody' : 'adminConfigBanners.deactivateBody',
        params: { title: banner.title },
        variant: activate ? 'primary' : 'warning',
        run: () => {
        this.busyId.set(banner.id);
        this.service
          .setActive(banner, activate)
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

  remove(banner: BannerView): void {
    if (this.busyId() !== null) return;
    this.pending.set({
        titleKey: 'adminConfigContent.delete.title',
        messageKey: 'adminConfigBanners.deleteBody',
        params: { title: banner.title },
        variant: 'danger',
        confirmKey: 'adminShared.buttons.delete',
        run: () => {
        this.busyId.set(banner.id);
        this.service
          .remove(banner.id)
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

  private buildColumns(): RouCommonTableColumn<BannerView>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const day = (iso: string | null): string => (iso ? this.rouTimezone.formatDateTime(iso, 'mediumDate', this.locale) : none());
    const renders: Readonly<Record<string, (row: BannerView) => string>> = {
      title: (b) => (b.linkUrl ? `${b.title} · ${b.linkUrl}` : b.title),
      audience: (b) =>
        `${this.audienceLabel(b.audience)} · ${b.cityCode || this.translate.instant('adminConfigContent.allCities')} · ${this.languageLabel(b.language)}`,
      window: (b) => (b.startsAt || b.endsAt ? `${day(b.startsAt)} → ${day(b.endsAt)}` : this.translate.instant('adminConfigContent.always')),
      displayOrder: (b) => String(b.displayOrder),
      active: (b) => this.translate.instant(b.active ? 'adminConfigContent.active' : 'adminConfigContent.inactive'),
    };
    return BANNER_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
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
