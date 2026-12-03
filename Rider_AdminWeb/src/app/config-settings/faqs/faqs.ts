import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { PageView } from '../../shared/models/api-envelopes.models';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { PendingConfirm, focusLater, revealConfirmBar } from '../inline-confirm.models';
import { ConfigCitiesService } from '../cities/cities.service';
import {
  EMPTY_FAQ_FILTER,
  FAQ_ACTIVE_FILTERS,
  FAQ_ANSWER_MAX,
  FAQ_AUDIENCES,
  FAQ_AUDIENCE_LABEL_KEYS,
  FAQ_CITY_CODE_PATTERN,
  FAQ_DEFAULT_LANGUAGE,
  FAQ_LANGUAGES,
  FAQ_LANGUAGE_LABEL_KEYS,
  FAQ_ORDER_MIN,
  FAQ_PAGE_SIZE,
  FAQ_PAGE_SIZE_OPTIONS,
  FAQ_QUESTION_MAX,
  FAQ_TABLE_COLUMNS,
} from './faqs.constants';
import { FaqFilter, FaqFormValue, FaqView } from './faqs.models';
import { ConfigFaqsService, shortAnswer } from './faqs.service';

/** FAQs (`/config-settings/faqs`): filtered list, create / edit drawer, toggle, delete. */
@Component({
  selector: 'app-config-faqs',
  standalone: false,
  templateUrl: './faqs.html',
  styleUrl: './faqs.scss',
})
export class ConfigFaqs implements OnInit {
  private readonly service = inject(ConfigFaqsService);
  private readonly cityService = inject(ConfigCitiesService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);
  /** Whether the user may change faqs (CONFIG_FAQ_UPDATE); hides the edit entry points otherwise. */
  readonly canUpdate = this.access.can('CONFIG_FAQ_UPDATE');

  readonly questionMax = FAQ_QUESTION_MAX;
  readonly answerMax = FAQ_ANSWER_MAX;
  readonly orderMin = FAQ_ORDER_MIN;
  readonly languages = FAQ_LANGUAGES;
  readonly activeFilters = FAQ_ACTIVE_FILTERS;
  readonly pageSizeOptions = FAQ_PAGE_SIZE_OPTIONS;
  /** Columns of the list table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<FaqView>[] = [];

  readonly rows = signal<FaqView[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(FAQ_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly lastUpdated = signal<Date | null>(null);
  readonly filter = signal<FaqFilter>({ ...EMPTY_FAQ_FILTER });
  readonly cityCodes = signal<string[]>([]);
  readonly audienceChoices = signal<string[]>([...FAQ_AUDIENCES]);

  /** True while the in-page create / edit section replaces the list. */
  readonly drawerOpen = signal(false);
  /** Action awaiting inline confirmation. */
  readonly pending = signal<PendingConfirm | null>(null);
  @ViewChild('formHeading') private formHeading?: ElementRef<HTMLElement>;
  private originEl: HTMLElement | null = null;
  readonly editing = signal<FaqView | null>(null);
  readonly saving = signal(false);
  readonly busyId = signal<number | null>(null);

  readonly form = this.fb.nonNullable.group({
    question: ['', [Validators.required, Validators.maxLength(FAQ_QUESTION_MAX)]],
    answer: ['', [Validators.required, Validators.maxLength(FAQ_ANSWER_MAX)]],
    audience: ['ALL'],
    language: [FAQ_DEFAULT_LANGUAGE, [Validators.required]],
    cityCode: ['', [Validators.pattern(FAQ_CITY_CODE_PATTERN)]],
    displayOrder: [0 as number | null, [Validators.min(FAQ_ORDER_MIN)]],
    active: [true],
  });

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
        next: (view: PageView<FaqView>) => {
          this.rows.set(view.items);
          this.total.set(view.total);
          this.page.set(view.page);
          this.lastUpdated.set(new Date());
        },
        error: (e) => this.loadError.set(this.errors.messageFor(e, 'adminConfigFaqs.loadError')),
      });
  }

  patchFilter(patch: Partial<FaqFilter>): void {
    this.filter.set({ ...this.filter(), ...patch });
  }

  applyFilter(): void {
    this.load(1);
  }

  resetFilter(): void {
    this.filter.set({ ...EMPTY_FAQ_FILTER });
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
    const key = FAQ_AUDIENCE_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  languageLabel(code: string): string {
    const key = FAQ_LANGUAGE_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  openCreate(): void {
    this.editing.set(null);
    this.audienceChoices.set([...FAQ_AUDIENCES]);
    this.form.reset({ question: '', answer: '', audience: 'ALL', language: FAQ_DEFAULT_LANGUAGE, cityCode: '', displayOrder: 0, active: true });
    this.showForm();
  }

  openEdit(faq: FaqView): void {
    if (!this.canUpdate) return;
    this.editing.set(faq);
    this.audienceChoices.set(FAQ_AUDIENCES.includes(faq.audience) ? [...FAQ_AUDIENCES] : [...FAQ_AUDIENCES, faq.audience]);
    this.form.reset({
      question: faq.question,
      answer: faq.answer,
      audience: faq.audience,
      language: faq.language,
      cityCode: faq.cityCode ?? '',
      displayOrder: faq.displayOrder,
      active: faq.active,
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
    const value = this.form.getRawValue() as FaqFormValue;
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

  toggleActive(faq: FaqView): void {
    if (this.busyId() !== null) return;
    const activate = !faq.active;
    this.pending.set({
        titleKey: activate ? 'adminConfigFaqs.activateTitle' : 'adminConfigFaqs.deactivateTitle',
        messageKey: activate ? 'adminConfigFaqs.activateBody' : 'adminConfigFaqs.deactivateBody',
        variant: activate ? 'primary' : 'warning',
        run: () => {
        this.busyId.set(faq.id);
        this.service
          .setActive(faq, activate)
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

  remove(faq: FaqView): void {
    if (this.busyId() !== null) return;
    this.pending.set({
        titleKey: 'adminConfigContent.delete.title',
        messageKey: 'adminConfigFaqs.deleteBody',
        variant: 'danger',
        confirmKey: 'adminShared.buttons.delete',
        run: () => {
        this.busyId.set(faq.id);
        this.service
          .remove(faq.id)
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

  private buildColumns(): RouCommonTableColumn<FaqView>[] {
    const renders: Readonly<Record<string, (row: FaqView) => string>> = {
      answer: (f) => shortAnswer(f.answer),
      audience: (f) =>
        `${this.audienceLabel(f.audience)} · ${f.cityCode || this.translate.instant('adminConfigContent.allCities')} · ${this.languageLabel(f.language)}`,
      displayOrder: (f) => String(f.displayOrder),
      active: (f) => this.translate.instant(f.active ? 'adminConfigContent.active' : 'adminConfigContent.inactive'),
    };
    return FAQ_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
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
