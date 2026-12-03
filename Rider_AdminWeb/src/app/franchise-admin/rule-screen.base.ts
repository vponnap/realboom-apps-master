import { DestroyRef, Directive, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormGroup, NonNullableFormBuilder } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_AMOUNT_DEFAULT_CURRENCY, RouCommonTableColumn, RouOption, RouStatCardItem, RouPrivilegeAccessService, RouTimezoneService, rouReadSetting } from 'rou-shared-lib';
import { NotificationService } from '../shared/services/notification-service';
import { Observable, merge, of } from 'rxjs';
import { catchError, distinctUntilChanged, finalize, map, switchMap } from 'rxjs/operators';
import { FranchiseDirectory } from './components/franchise-directory.service';
import { RuleFilterGroup } from './components/franchise-scope-filter';
import {
  CODE_PATTERN, DEFAULT_CURRENCY, EVENT_TYPE_LABEL_KEYS, DEFAULT_PAGE_SIZE, NAMED_PLAN_LEVEL, NAMED_PLAN_LOOKUP_SIZE, PAGE_SIZE_OPTIONS, PARTY_LABEL_KEYS, PLACE_TYPE_LABEL_KEYS,
  RULE_FORM_MODE_ROUTE_DATA, RULE_FORM_PATHS, RULE_FORM_ROW_STATE, RULE_LIST_PATH_ROUTE_DATA,
  RULE_PHASE_LABEL_KEYS, RULE_PHASE_TONES, RulePhase, SCOPE_LEVEL_LABEL_KEYS,
} from './franchise-admin.constants';
import { PeriodGroup, ScopeGroup, buildPeriodGroup, buildScopeGroup, scopeToForm } from './franchise-admin.forms';
import { formatBasisPoints, labelKey, namedPlanLabel, namedPlanOptions, nextDay, rulePhase, scopeParts, todayInZone } from './franchise-admin.helpers';
import { NamedPlanOption, PageResult, RuleListFilter, RuleRow, RuleSummary, ScopeLevel } from './franchise-admin.models';
import { FranchiseAdminService, FranchiseErrorService } from './franchise-admin.service';

/** What the form on a rule screen is doing. */
export type RuleFormMode = 'create' | 'edit' | 'version';

/** The texts a rule screen toasts (translation keys). */
export interface RuleScreenMessages {
  loadError: string;
  saveError: string;
  created: string;
  updated: string;
  closed: string;
  staleReload: string;
}

/**
 * What the four rule screens (fee schedule, commission plans, referral plans, payout rules) share: the filtered, paged list,
 * the create / edit / new-version form, closing a rule in force (setting its end day) and the way server errors are shown.
 * A rule in force is never edited: it can only be closed, and a new rate is a new row (contract section 1).
 *
 * The same screen is routed twice, like the UAM pages: at its list path it shows the list, and at `<list>/new`, `<list>/:id/edit`
 * and `<list>/:id/new-version` (route data {@link RULE_FORM_MODE_ROUTE_DATA}) it is a page of its own holding only the form. The list hands
 * the chosen row to the page in `history.state`; the page goes back to the list after saving or cancelling.
 */
@Directive()
export abstract class RuleScreenBase<Row extends RuleRow, Req> implements OnInit {
  protected readonly fb = inject(NonNullableFormBuilder);
  protected readonly service = inject(FranchiseAdminService);
  protected readonly errors = inject(FranchiseErrorService);
  protected readonly notifier = inject(NotificationService);
  protected readonly translate = inject(TranslateService);
  protected readonly destroyRef = inject(DestroyRef);
  /** The franchises of the organization, so a rule's franchise reads as its code (RBM-00002), not as an id. */
  protected readonly franchises = inject(FranchiseDirectory);
  protected readonly timezone = inject(RouTimezoneService);
  protected readonly router = inject(Router);
  protected readonly route = inject(ActivatedRoute);
  protected readonly access = inject(RouPrivilegeAccessService);
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });

  /** What the route opened this screen to do as a form page; null when it shows the list. */
  readonly pageMode: RuleFormMode | null = (this.route.snapshot.data[RULE_FORM_MODE_ROUTE_DATA] as RuleFormMode | undefined) ?? null;
  readonly isFormPage = this.pageMode !== null;

  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  readonly scopeKeys = SCOPE_LEVEL_LABEL_KEYS;
  readonly partyKeys = PARTY_LABEL_KEYS;
  readonly phaseKeys = RULE_PHASE_LABEL_KEYS;
  readonly phaseTones = RULE_PHASE_TONES;

  readonly rows = signal<Row[]>([]);
  readonly total = signal(0);
  /** One-based, as the pager counts. */
  readonly page = signal(1);
  readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly saving = signal(false);
  readonly formError = signal('');
  /** Today in the user's (or organisation's) time zone, not the UTC day: a rule that starts today is "in force", not "not started". */
  readonly today = signal(todayInZone(this.timezone.effectiveTimezone()));

  readonly formOpen = signal(false);
  readonly mode = signal<RuleFormMode>('create');
  readonly editing = signal<Row | null>(null);
  readonly closing = signal<Row | null>(null);
  readonly hasRows = computed(() => this.rows().length > 0);

  readonly filter: RuleFilterGroup = this.fb.group({
    scopeLevel: this.fb.control<ScopeLevel | ''>(''),
    franchiseId: this.fb.control(''),
    cityCode: this.fb.control(''),
    vertical: this.fb.control(''),
    activeOn: this.fb.control(''),
  });
  readonly scope: ScopeGroup = buildScopeGroup(this.fb);
  readonly period: PeriodGroup = buildPeriodGroup(this.fb);
  readonly closeDay = this.fb.control('');

  /** The existing named plans of the application chosen on a PLAN scope, offered by the plan picker (empty when none or not read). */
  readonly planOptions = signal<readonly NamedPlanOption[]>([]);
  readonly planOptionsLoading = signal(false);
  /** The plan picker's choices: the plan's name with its code, or only the code when it has no name. */
  readonly planItems = computed<readonly RouOption[]>(() => this.planOptions()
    .map((plan) => ({ value: plan.code, label: plan.name && plan.name !== plan.code ? `${plan.name} (${plan.code})` : plan.code })));

  protected abstract readonly messages: RuleScreenMessages;
  /** The screen's whole form (scope, period and its own parts). */
  abstract readonly form: FormGroup;

  protected abstract fetch(filter: RuleListFilter, page: number, size: number): Observable<PageResult<Row>>;
  protected abstract create(request: Req): Observable<Row>;
  protected abstract update(id: string, request: Req): Observable<Row>;
  /** Builds the request from the form; {@code version} is the row's lock counter on an update. */
  protected abstract buildRequest(version: number | null): Req;
  /** Fills the screen's own parts of the form from a row. */
  protected abstract fillFrom(row: Row): void;
  /** Puts the screen's own parts of the form back to a blank form. */
  protected abstract resetOwnParts(): void;
  /** Reads one row by id, so a form page reloaded (or opened from a link) can still open; the read privilege is {@link readPrivilege}. */
  protected abstract fetchOne(id: string): Observable<Row>;
  /** The privilege behind {@link fetchOne}; without it a page with no handed-over row goes back to the list. */
  protected abstract readPrivilege(): string;

  /**
   * Whether this kind of rule can be a named plan (scope level PLAN). Fee schedules, commission and referral plans say yes; payout
   * rules cannot be named plans. When yes, choosing PLAN and an application reads that application's existing plans for the picker.
   */
  protected supportsNamedPlans(): boolean {
    return false;
  }

  /**
   * The currency of amounts a rule has no currency field for (commission and referral plans): the organisation's currency
   * (ROU_AMOUNT_DEFAULT_CURRENCY, the one the amount fields show), else DEFAULT_CURRENCY.
   */
  protected appCurrency(): string {
    return rouReadSetting(this.appCurrencySetting, DEFAULT_CURRENCY).toUpperCase();
  }

  /** The list path whose counts the summary cards show (e.g. /fee-schedules); null for a screen with no cards. */
  protected summaryPath(): string | null {
    return null;
  }

  /** The counts over every page, as the last read gave them; null until then. */
  private summary: RuleSummary | null = null;
  /** The summary cards (translated, rebuilt when the counts or the language change). */
  statCards: RouStatCardItem[] = [];

  private buildStatCards(): void {
    const s = this.summary;
    this.statCards = !s ? [] : [
      { label: this.translate.instant('adminFranchise.summary.total'), value: s.total, icon: 'bi-collection', tone: 'blue' },
      { label: this.translate.instant('adminFranchise.phase.IN_FORCE'), value: s.inForce, icon: 'bi-check-circle', tone: 'green' },
      { label: this.translate.instant('adminFranchise.phase.UPCOMING'), value: s.upcoming, icon: 'bi-hourglass-split', tone: 'orange' },
      { label: this.translate.instant('adminFranchise.phase.ENDED'), value: s.ended, icon: 'bi-slash-circle', tone: 'purple' },
    ];
  }

  /** Reads the counts with the list's own filter; a failure only leaves the cards out, the list does not depend on them. */
  private loadSummary(): void {
    const path = this.summaryPath();
    if (!path) {
      return;
    }
    this.service.ruleSummary(path, this.currentFilter(), this.today())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (summary) => {
          this.summary = summary;
          this.buildStatCards();
        },
        error: () => {
          this.summary = null;
          this.buildStatCards();
        },
      });
  }

  /** Column headings of the list for the shared table (translated, rebuilt when the language changes); the cells are drawn by the page. */
  columns: RouCommonTableColumn<Row>[] = [];

  /** The list's columns as a column key and the translation key of its heading; the screen names the ones its table has. */
  protected columnDefs(): readonly { key: string; labelKey: string }[] {
    return [];
  }

  private buildColumns(): void {
    this.columns = this.columnDefs().map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey) }));
  }

  ngOnInit(): void {
    this.buildColumns();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.buildColumns();
        this.buildStatCards();
      });
    this.franchises.load();
    this.watchNamedPlans();
    if (this.pageMode) {
      this.openPage(this.pageMode);
      return;
    }
    this.load();
  }

  // --- moving between the list and the form page ---
  goToCreate(): void {
    void this.router.navigate([this.listPath(), RULE_FORM_PATHS.create], { relativeTo: this.featureRoute() });
  }

  goToEdit(row: Row): void {
    this.goToRow(row, RULE_FORM_PATHS.edit);
  }

  goToNewVersion(row: Row): void {
    this.goToRow(row, RULE_FORM_PATHS.version);
  }

  backToList(): void {
    void this.router.navigate([this.listPath()], { relativeTo: this.featureRoute() });
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.loadSummary();
    this.fetch(this.currentFilter(), this.page() - 1, this.pageSize())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.rows.set(result?.items ?? []);
          this.total.set(result?.totalElements ?? 0);
        },
        error: (err) => {
          this.rows.set([]);
          this.total.set(0);
          this.loadError.set(this.errors.messageFor(err, this.messages.loadError));
        },
      });
  }

  applyFilter(): void {
    this.page.set(1);
    this.load();
  }

  resetFilter(): void {
    this.filter.reset({ scopeLevel: '', franchiseId: '', cityCode: '', vertical: '', activeOn: '' });
    this.applyFilter();
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.load();
  }

  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.page.set(1);
    this.load();
  }

  phaseOf(row: Row): RulePhase {
    return rulePhase(row, this.today());
  }

  /** The "applies to" parts of a row as one line: franchise, named plan (its name), city, vertical. */
  scopeText(row: Row): string {
    return scopeParts(
      row.scope,
      (code) => this.enumLabel(PLACE_TYPE_LABEL_KEYS, code),
      (id) => this.franchises.codeOf(id),
      (planCode) => namedPlanLabel(planCode, row.planName),
      (code) => this.enumLabel(EVENT_TYPE_LABEL_KEYS, code),
    ).join(' · ');
  }

  /** An enumeration code in the user's language, or the raw code when the map has no key for it. */
  enumLabel(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    const key = labelKey(map, code);
    return key ? this.translate.instant(key) : code ?? '';
  }

  /** Basis points as a percentage text (1800 -> 18%). */
  bp(value: number | null | undefined): string {
    return formatBasisPoints(value);
  }

  // --- the form ---
  openCreate(): void {
    this.begin('create', null);
    this.scope.reset({ scopeLevel: 'PLATFORM', franchiseId: '', cityCode: '', vertical: '', placeType: '', countryCode: '', planCode: '', planName: '' });
    this.period.reset({ effectiveFrom: '', effectiveTo: '' });
    this.resetOwnParts();
    this.scope.enable();
  }

  /** A row that has not started may change in every field except its scope. */
  openEdit(row: Row): void {
    this.begin('edit', row);
    this.fillAll(row);
    this.scope.disable();
  }

  /** A new row with the values of an old one; it starts the day after the old one ends. */
  openNewVersion(row: Row): void {
    this.begin('version', row);
    this.fillAll(row);
    this.period.patchValue({ effectiveFrom: row.effectiveTo ? nextDay(row.effectiveTo) : '', effectiveTo: '' });
    this.scope.enable();
  }

  openClose(row: Row): void {
    this.formOpen.set(false);
    this.closing.set(row);
    this.closeDay.setValue(row.effectiveTo ?? this.today());
    this.formError.set('');
  }

  cancelClose(): void {
    this.closing.set(null);
  }

  cancelForm(): void {
    if (this.saving()) {
      return;
    }
    this.formOpen.set(false);
    this.editing.set(null);
    if (this.isFormPage) {
      this.backToList();
    }
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) {
      return;
    }
    const editing = this.editing();
    const isUpdate = this.mode() === 'edit' && editing !== null;
    const call = isUpdate ? this.update(editing.id, this.buildRequest(editing.version)) : this.create(this.buildRequest(null));
    this.run(call, isUpdate ? this.messages.updated : this.messages.created, () => {
      this.formOpen.set(false);
      if (this.isFormPage) {
        this.backToList();
      }
    });
  }

  /** Sets the end day of the rule in force: the row's own values are sent again with only {@code effectiveTo} changed. */
  confirmClose(): void {
    const row = this.closing();
    const day = this.closeDay.value;
    if (!row || this.saving()) {
      return;
    }
    if (!day) {
      this.closeDay.markAsTouched();
      this.closeDay.setErrors({ required: true });
      return;
    }
    this.scope.enable();
    this.fillAll(row);
    this.period.patchValue({ effectiveTo: day });
    this.run(this.update(row.id, this.buildRequest(row.version)), this.messages.closed, () => this.closing.set(null));
  }

  // --- internals ---
  protected currentFilter(): RuleListFilter {
    return this.filter.getRawValue();
  }

  /**
   * While the form is open on the PLAN level, reads the existing named plans of the chosen application (the list endpoint filtered
   * `scopeLevel=PLAN&vertical=<app>`) for the plan picker. A newer choice cancels the read before it; a failed read leaves the picker
   * empty, and a new plan can still be named.
   */
  private watchNamedPlans(): void {
    if (!this.supportsNamedPlans()) {
      return;
    }
    const { scopeLevel, vertical } = this.scope.controls;
    merge(scopeLevel.valueChanges, vertical.valueChanges).pipe(
      map(() => this.namedPlanVertical()),
      distinctUntilChanged(),
      switchMap((app) => {
        if (!app) {
          return of<NamedPlanOption[]>([]);
        }
        this.planOptionsLoading.set(true);
        return this.fetch({ scopeLevel: NAMED_PLAN_LEVEL, vertical: app }, 0, NAMED_PLAN_LOOKUP_SIZE).pipe(
          map((result) => namedPlanOptions(result?.items)),
          catchError(() => of<NamedPlanOption[]>([])),
          finalize(() => this.planOptionsLoading.set(false)),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((options) => this.planOptions.set(this.withCurrentPlan(options)));
  }

  /** The application whose named plans the picker offers: the form's vertical on the PLAN level while the form is open, else blank. */
  private namedPlanVertical(): string {
    const raw = this.scope.getRawValue();
    const app = raw.vertical.trim().toUpperCase();
    return this.formOpen() && raw.scopeLevel === NAMED_PLAN_LEVEL && CODE_PATTERN.test(app) ? app : '';
  }

  /** The plan of the row being changed stays offered even when the read did not return it (more plans than one read holds). */
  private withCurrentPlan(options: readonly NamedPlanOption[]): readonly NamedPlanOption[] {
    const code = this.scope.controls.planCode.value.trim();
    if (!code || this.scope.controls.scopeLevel.value !== NAMED_PLAN_LEVEL || options.some((plan) => plan.code === code)) {
      return options;
    }
    return [...options, { code, name: namedPlanLabel(code, this.editing()?.planName) }];
  }

  /** The route the list and form pages hang under (the module's route; the screen's own route when it has none, as in a test). */
  private featureRoute(): ActivatedRoute {
    return this.route.parent ?? this.route;
  }

  /** The list's path inside the feature, e.g. `fee-schedule`, from the route data. */
  private listPath(): string {
    return (this.route.snapshot.data[RULE_LIST_PATH_ROUTE_DATA] as string | undefined) ?? '';
  }

  private goToRow(row: Row, segment: string): void {
    void this.router.navigate([this.listPath(), row.id, segment], { relativeTo: this.featureRoute(), state: { [RULE_FORM_ROW_STATE]: row } });
  }

  /**
   * The form page: a blank form to add, or the row the list handed over. Without that row (a reload, a typed link) the row is read
   * by its id when the user may read it; otherwise, or when it cannot be read, the page returns to the list.
   */
  private openPage(mode: RuleFormMode): void {
    if (mode === 'create') {
      this.openCreate();
      return;
    }
    const row = this.handedRow();
    if (row) {
      this.openRow(mode, row);
      return;
    }
    const id = this.route.snapshot.paramMap.get('id');
    if (!id || !this.access.can(this.readPrivilege())) {
      this.backToList();
      return;
    }
    this.loading.set(true);
    this.fetchOne(id).pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (fetched) => this.openRow(mode, fetched),
      error: (err) => {
        this.notifier.error(this.errors.messageFor(err, this.messages.loadError));
        this.backToList();
      },
    });
  }

  /** Only a row that has not started may be changed; a link to change one in force (or ended) goes back to the list. */
  private openRow(mode: RuleFormMode, row: Row): void {
    if (mode === 'edit') {
      if (this.phaseOf(row) !== 'UPCOMING') {
        this.backToList();
        return;
      }
      this.openEdit(row);
    } else {
      this.openNewVersion(row);
    }
  }

  private handedRow(): Row | null {
    const id = this.route.snapshot.paramMap.get('id');
    const row = (history.state as Record<string, unknown> | null)?.[RULE_FORM_ROW_STATE] as Row | undefined;
    return row && row.id === id ? row : null;
  }

  private begin(mode: RuleFormMode, row: Row | null): void {
    this.closing.set(null);
    this.mode.set(mode);
    this.editing.set(row);
    this.formError.set('');
    this.formOpen.set(true);
  }

  private fillAll(row: Row): void {
    this.scope.patchValue(scopeToForm(row.scope));
    // the plans may have been read before the row's plan code was filled in; keep the row's own plan among them (only for the open form)
    if (this.formOpen()) {
      this.planOptions.set(this.withCurrentPlan(this.planOptions()));
    }
    this.period.patchValue({ effectiveFrom: row.effectiveFrom, effectiveTo: row.effectiveTo ?? '' });
    this.fillFrom(row);
  }

  private run(call: Observable<Row>, successKey: string, done: () => void): void {
    this.saving.set(true);
    this.formError.set('');
    call.pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.notifier.success(this.translate.instant(successKey));
        done();
        this.editing.set(null);
        if (!this.isFormPage) {
          this.load();
        }
      },
      error: (err) => this.onSaveError(err),
    });
  }

  private onSaveError(err: unknown): void {
    if (this.errors.isStale(err)) {
      this.notifier.error(this.translate.instant(this.messages.staleReload));
      this.formOpen.set(false);
      this.closing.set(null);
      if (this.isFormPage) {
        this.backToList();
      } else {
        this.load();
      }
      return;
    }
    let matched = false;
    for (const fieldError of this.errors.fieldErrorsOf(err)) {
      const control = this.findControl(fieldError.field);
      if (control) {
        control.setErrors({ server: fieldError.message });
        control.markAsTouched();
        matched = true;
      }
    }
    const text = this.errors.messageFor(err, this.messages.saveError);
    this.formError.set(text);
    if (!matched || !this.formOpen()) {
      this.notifier.error(text);
    }
  }

  /** The form control a server field name points at: as named, or inside the scope or period part. */
  private findControl(field: string): AbstractControl | null {
    return this.form.get(field) ?? this.form.get(`scope.${field}`) ?? this.form.get(`period.${field}`);
  }
}
