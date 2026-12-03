import { Component, ElementRef, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { statusTone } from '../../shared/ui/ui.constants';
import {
  BOOLEAN_OPTIONS,
  CITY_CODE_PATTERN,
  HISTORY_ACTION_LABEL_KEYS,
  HISTORY_PAGE_SIZE,
  HISTORY_PAGE_SIZE_OPTIONS,
  HISTORY_ROUTE_SEGMENT,
  MONEY_UNITS,
  REASON_MAX,
  RISK_LABEL_KEYS,
  RISK_TONES,
  SETTING_HISTORY_COLUMNS,
  SETTING_OVERRIDE_COLUMNS,
  VALUE_MAX,
  VALUE_TYPE_LABEL_KEYS,
} from './config-settings.constants';
import {
  ChangeOutcome,
  CityOption,
  ConstraintHint,
  FormattedValue,
  HistoryEntry,
  ScopeType,
  SettingDefinition,
  SettingDetailView,
  SettingValue,
} from './config-settings.models';
import { ConfigSettingsService } from './config-settings.service';
import { constraintOf, formatValue, humanizeKey } from './setting-value.formatter';
import { toFormText, valueValidators } from './setting-validators';

type DetailTab = 'recent' | 'history';

/** Inline confirmation awaiting a reason: remove a city override or roll back a history entry. */
type PendingAction = { kind: 'remove'; city: string } | { kind: 'rollback'; entry: HistoryEntry };

/** One setting: global value, city overrides, edit form, recent changes and history with rollback. */
@Component({
  selector: 'app-setting-detail',
  standalone: false,
  templateUrl: './setting-detail.html',
  styleUrl: './setting-detail.scss',
})
export class SettingDetailPage implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(ConfigSettingsService);
  private readonly route = inject(ActivatedRoute);
  private readonly errors = inject(ApiErrorService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();

  readonly reasonMax = REASON_MAX;
  readonly valueMax = VALUE_MAX;
  readonly booleanOptions = BOOLEAN_OPTIONS;
  readonly historyPageSizes: number[] = [...HISTORY_PAGE_SIZE_OPTIONS];
  readonly actionKeys = HISTORY_ACTION_LABEL_KEYS;
  readonly typeKeys = VALUE_TYPE_LABEL_KEYS;
  /** Columns of the city-override and history tables; built once with translated headings and plain-text renderers. */
  overrideColumns: RouCommonTableColumn<SettingValue>[] = [];
  historyColumns: RouCommonTableColumn<HistoryEntry>[] = [];

  key = '';
  loading = true;
  notFound = false;
  errorMessage = '';
  detail: SettingDetailView | null = null;
  tab: DetailTab = 'recent';
  cities: CityOption[] = [];

  /** Change request created by the last HIGH-risk submit (202), shown as a persistent banner. */
  pendingRequestId: string | null = null;

  editing = false;
  saving = false;
  formError = '';
  /** True once a conflict (409) told the user the value moved under them. */
  conflict = false;
  form = this.newForm();

  /** Inline confirmation bar state (replaces the former confirm dialogs). */
  pendingAction: PendingAction | null = null;
  readonly actionReason = new FormControl<string>('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(REASON_MAX)],
  });
  private actionOrigin: HTMLElement | null = null;

  history: HistoryEntry[] = [];
  historyPage = 1;
  historyPageSize = HISTORY_PAGE_SIZE;
  historyTotal = 0;
  historyLoading = false;
  historyError = '';
  historyScope: ScopeType | '' = '';
  historyCity = '';

  ngOnInit(): void {
    this.overrideColumns = this.buildOverrideColumns();
    this.historyColumns = this.buildHistoryColumns();
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.key = params.get('key') ?? '';
      this.tab = this.route.snapshot.routeConfig?.path?.endsWith(HISTORY_ROUTE_SEGMENT) ? 'history' : 'recent';
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get def(): SettingDefinition | null {
    return this.detail?.definition ?? null;
  }

  get humanTitle(): string {
    return this.def ? humanizeKey(this.def.key) : '';
  }

  get isHigh(): boolean {
    return this.def?.risk === 'HIGH';
  }

  get isMoney(): boolean {
    return !!this.def?.unit && MONEY_UNITS.includes(this.def.unit);
  }

  get constraint(): ConstraintHint | null {
    return this.def ? constraintOf(this.def) : null;
  }

  get availableCities(): CityOption[] {
    return this.service.availableCities(this.cities, this.detail?.cityOverrides ?? []);
  }

  get globalPending(): SettingValue['pending'] {
    return this.detail?.globalValue?.pending ?? null;
  }

  /** Rows of the changes table: the detail's recent changes or the paged history, by tab. */
  get changeRows(): HistoryEntry[] {
    return this.tab === 'history' ? this.history : (this.detail?.recentChanges ?? []);
  }

  private newForm(): FormGroup<{
    scope: FormControl<ScopeType>;
    cityCode: FormControl<string>;
    value: FormControl<string>;
    reason: FormControl<string>;
    effectiveFrom: FormControl<string>;
  }> {
    return new FormGroup({
      scope: new FormControl<ScopeType>('GLOBAL', { nonNullable: true }),
      cityCode: new FormControl('', { nonNullable: true }),
      value: new FormControl('', { nonNullable: true }),
      reason: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(REASON_MAX)] }),
      effectiveFrom: new FormControl('', { nonNullable: true }),
    });
  }

  load(): void {
    if (!this.key) return;
    this.loading = true;
    this.notFound = false;
    this.errorMessage = '';
    this.service
      .detail(this.key)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (detail) => {
          this.detail = detail;
          this.loading = false;
          if (detail.definition.cityOverridable && !this.cities.length) this.loadCities();
          if (this.tab === 'history') this.loadHistory();
        },
        error: (err: unknown) => {
          this.loading = false;
          this.detail = null;
          if (this.errors.toError(err).status === 404) this.notFound = true;
          else this.errorMessage = this.errors.messageFor(err, 'adminConfigSettings.detail.loadError');
        },
      });
  }

  private loadCities(): void {
    this.service
      .activeCities()
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (c) => (this.cities = c), error: () => (this.cities = []) });
  }

  // ---- edit ----------------------------------------------------------------------------------

  startEdit(scope: ScopeType, cityCode = ''): void {
    const def = this.def;
    if (!def) return;
    const current =
      scope === 'CITY' ? this.detail?.cityOverrides.find((o) => o.cityCode === cityCode)?.value : this.detail?.globalValue?.value;
    const prefill = current ?? this.detail?.effectiveGlobal ?? def.defaultValue;
    this.form.reset({ scope, cityCode, value: toFormText(def, prefill), reason: '', effectiveFrom: '' });
    this.form.controls.value.setValidators(valueValidators(def));
    this.form.controls.value.updateValueAndValidity();
    this.applyScopeValidators();
    this.formError = '';
    this.conflict = false;
    this.editing = true;
    this.actionOrigin = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.focusLater('[data-edit-heading]');
  }

  /** Scope or city changed in the form: city is only required (and pattern-checked) for CITY. */
  applyScopeValidators(): void {
    const city = this.form.controls.cityCode;
    if (this.form.controls.scope.value === 'CITY') {
      city.setValidators([Validators.required, Validators.pattern(CITY_CODE_PATTERN)]);
    } else {
      city.clearValidators();
      city.setValue('');
    }
    city.updateValueAndValidity();
  }

  cancelEdit(): void {
    this.editing = false;
    this.formError = '';
    this.actionOrigin?.focus();
    this.actionOrigin = null;
  }

  /** Message keys for the value control's current error, with params. */
  valueError(): { key: string; params: Record<string, string | number> } | null {
    const c = this.form.controls.value;
    if (!c.errors || !(c.touched || c.dirty)) return null;
    const def = this.def;
    const unit = def?.unit ?? '';
    if (c.errors['required']) return { key: 'adminConfigSettings.edit.errors.required', params: {} };
    if (c.errors['range'] || c.errors['length']) {
      const e = (c.errors['range'] ?? c.errors['length']) as { min: number | null; max: number | null };
      return {
        key: c.errors['range'] ? 'adminConfigSettings.constraint.range' : 'adminConfigSettings.constraint.length',
        params: { min: e.min ?? '−∞', max: e.max ?? '∞', unit },
      };
    }
    if (c.errors['integer']) return { key: 'adminConfigSettings.edit.errors.integer', params: {} };
    if (c.errors['number']) return { key: 'adminConfigSettings.edit.errors.number', params: {} };
    if (c.errors['enum']) return { key: 'adminConfigSettings.edit.errors.enum', params: {} };
    if (c.errors['json']) return { key: 'adminConfigSettings.edit.errors.json', params: {} };
    if (c.errors['maxlength']) return { key: 'adminConfigSettings.edit.errors.tooLong', params: { max: VALUE_MAX } };
    return null;
  }

  get effectiveFromInvalid(): boolean {
    const v = this.form.controls.effectiveFrom.value;
    return !!v && !this.service.isFuture(v);
  }

  get canSubmit(): boolean {
    return this.form.valid && !this.effectiveFromInvalid && !this.saving;
  }

  submit(): void {
    const def = this.def;
    this.form.markAllAsTouched();
    if (!def || !this.canSubmit) return;
    this.saving = true;
    this.formError = '';
    const request = this.service.buildSetRequest(def, this.form.getRawValue());
    this.service
      .set(def.key, request)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (outcome) => {
          this.saving = false;
          this.editing = false;
          this.afterChange(outcome);
        },
        error: (err: unknown) => this.writeFailed(err),
      });
  }

  removeOverride(city: string): void {
    this.openAction({ kind: 'remove', city });
  }

  rollback(entry: HistoryEntry): void {
    this.openAction({ kind: 'rollback', entry });
  }

  private openAction(action: PendingAction): void {
    this.actionOrigin = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    this.actionReason.reset('');
    this.pendingAction = action;
    this.focusLater('[data-action-bar]');
  }

  get actionIsDanger(): boolean {
    return this.pendingAction?.kind === 'remove';
  }

  get actionTitle(): string {
    const a = this.pendingAction;
    if (!a) return '';
    return this.translate.instant(a.kind === 'remove' ? 'adminConfigSettings.overrides.removeTitle' : 'adminConfigSettings.history.rollbackTitle');
  }

  get actionBody(): string {
    const a = this.pendingAction;
    if (!a) return '';
    if (a.kind === 'remove') return this.translate.instant('adminConfigSettings.overrides.removeBody', { city: a.city });
    return this.translate.instant('adminConfigSettings.history.rollbackBody', {
      version: a.entry.version,
      value: a.entry.newValue ?? this.translate.instant('adminConfigSettings.history.noValue'),
    });
  }

  get actionConfirmKey(): string {
    return this.pendingAction?.kind === 'remove' ? 'adminConfigSettings.overrides.remove' : 'adminConfigSettings.history.rollback';
  }

  get actionReasonMax(): number {
    return REASON_MAX;
  }

  cancelAction(): void {
    this.pendingAction = null;
    this.actionOrigin?.focus();
    this.actionOrigin = null;
  }

  confirmAction(): void {
    const action = this.pendingAction;
    const reason = this.actionReason.value.trim();
    if (!action || !reason || this.actionReason.invalid) {
      this.actionReason.markAsTouched();
      return;
    }
    this.pendingAction = null;
    this.actionOrigin = null;
    const call =
      action.kind === 'remove'
        ? this.service.removeOverride(this.key, action.city, reason)
        : this.service.rollback(this.key, {
            historyId: action.entry.id,
            scope: action.entry.scopeType,
            cityCode: action.entry.scopeType === 'CITY' ? action.entry.cityCode ?? undefined : undefined,
            reason,
          });
    call.pipe(takeUntil(this.destroy$)).subscribe({ next: (o) => this.afterChange(o), error: (err: unknown) => this.writeFailed(err) });
  }

  /** Moves keyboard focus to an element of this page once Angular has rendered it. */
  private focusLater(selector: string): void {
    setTimeout(() => {
      const el = this.host.nativeElement.querySelector<HTMLElement>(selector);
      el?.scrollIntoView?.({ block: 'nearest' });
      el?.focus();
    });
  }

  /** 200 applied/scheduled, 202 sent for approval (banner with the change-request link). */
  private afterChange(outcome: ChangeOutcome): void {
    const msg = this.service.describeOutcome(outcome);
    this.pendingRequestId = outcome.status === 'PENDING_APPROVAL' ? outcome.changeRequestId : null;
    const text = this.translate.instant(msg.key, msg.params);
    if (outcome.status === 'PENDING_APPROVAL') this.notifier.info(text);
    else this.notifier.success(text);
    this.load();
  }

  /** 409 = the value moved under the user (reload and say so); others as sent / generic. */
  private writeFailed(err: unknown): void {
    this.saving = false;
    const e = this.errors.toError(err);
    if (e.status === 409) {
      this.conflict = true;
      this.formError = this.translate.instant('adminConfigSettings.edit.conflict');
      this.load();
      return;
    }
    this.formError = this.errors.messageFor(err);
    if (!this.editing) this.notifier.error(this.formError);
  }

  // ---- history -------------------------------------------------------------------------------

  selectTab(tab: DetailTab): void {
    this.tab = tab;
    if (tab === 'history') this.loadHistory();
  }

  loadHistory(): void {
    this.historyLoading = true;
    this.historyError = '';
    this.service
      .history(this.key, this.historyPage, this.historyPageSize, this.historyScope, this.historyCity)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.history = view.items;
          this.historyTotal = view.total;
          this.historyLoading = false;
        },
        error: (err: unknown) => {
          this.history = [];
          this.historyTotal = 0;
          this.historyLoading = false;
          this.historyError = this.errors.messageFor(err, 'adminConfigSettings.history.loadError');
        },
      });
  }

  historyFilterChanged(): void {
    this.historyPage = 1;
    this.loadHistory();
  }

  onHistoryPage(page: number): void {
    this.historyPage = page;
    this.loadHistory();
  }

  onHistoryPageSize(size: number): void {
    this.historyPageSize = size;
    this.historyPage = 1;
    this.loadHistory();
  }

  // ---- display helpers -----------------------------------------------------------------------

  show(raw: string | null | undefined): FormattedValue {
    return this.def ? formatValue(this.def, raw) : { textKey: null, text: raw ?? '', unit: null };
  }

  riskTone(risk: string) {
    return statusTone(RISK_TONES, risk);
  }

  riskLabel(risk: string): string {
    const key = RISK_LABEL_KEYS[risk];
    return key ? this.translate.instant(key) : risk;
  }

  actionLabel(action: string): string {
    const key = HISTORY_ACTION_LABEL_KEYS[action];
    return key ? this.translate.instant(key) : action;
  }

  /** Display text of a raw setting value: translated label, or literal text with its unit. */
  private valueText(raw: string | null | undefined): string {
    const v = this.show(raw);
    if (v.textKey) return this.translate.instant(v.textKey);
    if (!v.text) return this.translate.instant('adminShared.fields.none');
    return v.unit ? `${v.text} ${v.unit}` : v.text;
  }

  private dateText(iso: string | null): string {
    return iso ? this.rouTimezone.formatDateTime(iso, 'medium', this.locale) : this.translate.instant('adminShared.fields.none');
  }

  private buildOverrideColumns(): RouCommonTableColumn<SettingValue>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: SettingValue) => string>> = {
      cityCode: (o) => o.cityCode ?? '',
      value: (o) => (o.pending ? `${this.valueText(o.value)} · ${this.translate.instant('adminConfigSettings.pending.title')}` : this.valueText(o.value)),
      version: (o) => String(o.version),
      setBy: (o) => o.setBy || none(),
      reason: (o) => o.reason || none(),
      effectiveFrom: (o) => this.dateText(o.effectiveFrom),
    };
    return SETTING_OVERRIDE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
  }

  private buildHistoryColumns(): RouCommonTableColumn<HistoryEntry>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: HistoryEntry) => string>> = {
      version: (h) => String(h.version),
      action: (h) => this.actionLabel(h.action),
      scopeType: (h) => (h.cityCode ? `${h.scopeType} / ${h.cityCode}` : h.scopeType),
      change: (h) => `${h.oldValue ?? none()} → ${h.newValue ?? none()}`,
      reason: (h) => h.reason || none(),
      maker: (h) => h.maker || none(),
      checker: (h) => h.checker || none(),
      createdAt: (h) => this.dateText(h.createdAt),
    };
    return SETTING_HISTORY_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renders[c.key] }));
  }
}
