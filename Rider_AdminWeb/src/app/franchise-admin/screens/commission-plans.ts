import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { filter, finalize, switchMap } from 'rxjs/operators';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import {
  CASHBACK_CONDITIONS, CASHBACK_LABEL_KEYS, COMMISSION_EVENT_TYPE_LEVELS, COMMISSION_SCOPE_LEVELS, FRANCHISE_ADMIN_PRIVILEGES, GST_TREATMENTS, GST_TREATMENT_LABEL_KEYS, LINE_PARTIES, MAX_BASIS_POINTS,
  MAX_PLAN_LINES, ROUNDING_LABEL_KEYS, ROUNDING_MODES, VALUE_TYPES, VALUE_TYPE_LABEL_KEYS,
} from '../franchise-admin.constants';
import {
  LineGroup, agentBoundsValidator, basisPointsValidators, buildLineGroup, lineToForm, linesValidator, toLineRequest, toPeriodRequest, toScopeRequest,
} from '../franchise-admin.forms';
import { compact, defaultPlanCounts, formatBasisPoints, percentageSum } from '../franchise-admin.helpers';
import {
  CashbackCondition, CommissionPlanRequest, CommissionPlanRow, EventTypeEntry, GstTreatment, LineParty, PageResult, RoundingMode, RuleListFilter,
} from '../franchise-admin.models';
import { RuleScreenBase, RuleScreenMessages } from '../rule-screen.base';

/**
 * Commission plans (`franchise.commission_plans`): how a payment is shared between the parties, by scope. A plan is never edited
 * in force; a new plan is the next version of its scope. The lines must add up to 10000 basis points: the screen shows the sum as
 * a helper while editing, the server checks it.
 */
@Component({
  selector: 'app-commission-plans',
  standalone: false,
  templateUrl: './commission-plans.html',
  styleUrl: './franchise-screen.scss',
})
export class CommissionPlansScreen extends RuleScreenBase<CommissionPlanRow, CommissionPlanRequest> {
  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  /** Commission plans can also be set per place type, and be named plans that franchise packages pick. */
  readonly scopeLevels = COMMISSION_SCOPE_LEVELS;
  /** A commission plan may be for one event type at every level that names a vertical (required on EVENT_TYPE_VERTICAL). */
  readonly eventTypeLevels = COMMISSION_EVENT_TYPE_LEVELS;
  private readonly dialog = inject(AppDialogService);
  /** True while "apply default plans" is running. */
  readonly applyingDefaults = signal(false);
  readonly gstTreatments = GST_TREATMENTS;
  readonly gstKeys = GST_TREATMENT_LABEL_KEYS;
  readonly roundingModes = ROUNDING_MODES;
  readonly roundingKeys = ROUNDING_LABEL_KEYS;
  readonly cashbackConditions = CASHBACK_CONDITIONS;
  readonly cashbackKeys = CASHBACK_LABEL_KEYS;
  readonly parties = LINE_PARTIES;
  readonly valueTypes = VALUE_TYPES;
  readonly valueTypeKeys = VALUE_TYPE_LABEL_KEYS;
  readonly maxLines = MAX_PLAN_LINES;
  readonly targetBp = MAX_BASIS_POINTS;

  readonly lines = this.fb.array<LineGroup>([buildLineGroup(this.fb, 'OWNER')], linesValidator);
  readonly form = this.fb.group({
    scope: this.scope,
    period: this.period,
    gstTreatment: this.fb.control<GstTreatment>('NOT_APPLICABLE'),
    gstRateBp: this.fb.control<number | null>(null, basisPointsValidators(1)),
    roundingMode: this.fb.control<RoundingMode>('HALF_UP'),
    remainderParty: this.fb.control<LineParty>('OWNER'),
    cashbackCondition: this.fb.control<CashbackCondition>('ALWAYS'),
    unearnedCashbackParty: this.fb.control<LineParty>('PLATFORM'),
    agentMinBp: this.fb.control<number | null>(null, basisPointsValidators(0)),
    agentMaxBp: this.fb.control<number | null>(null, basisPointsValidators(0)),
    lines: this.lines,
  }, { validators: agentBoundsValidator });

  /** The plan whose full detail is open (read with COMMISSION_PLAN_READ). */
  readonly detail = signal<CommissionPlanRow | null>(null);
  readonly detailLoading = signal(false);

  protected readonly messages: RuleScreenMessages = {
    loadError: 'adminFranchise.commissionPlans.loadError',
    saveError: 'adminFranchise.commissionPlans.saveError',
    created: 'adminFranchise.commissionPlans.created',
    updated: 'adminFranchise.commissionPlans.updated',
    closed: 'adminFranchise.commissionPlans.closed',
    staleReload: 'adminFranchise.common.staleReload',
  };

  /** The organization's event type catalog, offered when a plan is set for an event type (read with EVENT_TYPE_LIST). */
  readonly eventTypes = signal<EventTypeEntry[]>([]);

  constructor() {
    super();
    this.loadEventTypes();
    this.lines.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.lineSum.set(percentageSum(this.lines.getRawValue())));
    // A save error banner is about the values that were sent; once the form changes it is stale, so it goes away.
    this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      if (!this.saving() && this.formError()) {
        this.formError.set('');
      }
    });
  }

  /**
   * Reads the event type catalog once. Without EVENT_TYPE_LIST, or when it cannot be read, the list stays empty and the field takes a
   * typed code instead (the server checks it against the catalog either way), so the rest of the form keeps working.
   */
  private loadEventTypes(): void {
    if (!this.access.can(this.privileges.eventTypeList)) {
      return;
    }
    this.service.listEventTypes().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (entries) => this.eventTypes.set(entries ?? []),
      error: () => this.eventTypes.set([]),
    });
  }

  /**
   * "Apply default plans" (COMMISSION_PLAN_DEFAULTS_CREATE), after a confirmation: the organization's missing franchise ride plans
   * (driver 100%) and driver subscription plans (owner 50%, platform 50%; platform 100% for company-run drivers). Plans that exist are
   * kept, so a repeat only adds what is missing. The list is reloaded to show what was created.
   */
  applyDefaults(): void {
    if (this.applyingDefaults()) {
      return;
    }
    this.dialog.confirm({
      title: this.translate.instant('adminFranchise.commissionPlans.applyDefaultsTitle'),
      message: this.translate.instant('adminFranchise.commissionPlans.applyDefaultsConfirm'),
      icon: 'bi-magic',
      variant: 'primary',
      confirmText: this.translate.instant('adminFranchise.commissionPlans.applyDefaults'),
    }).pipe(
      filter((confirmed) => !!confirmed),
      switchMap(() => {
        this.applyingDefaults.set(true);
        return this.service.applyDefaultCommissionPlans().pipe(finalize(() => this.applyingDefaults.set(false)));
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (results) => {
        this.notifier.success(this.translate.instant('adminFranchise.commissionPlans.applyDefaultsDone', defaultPlanCounts(results)));
        this.load();
      },
      error: (err) => this.notifier.error(this.errors.messageFor(err, 'adminFranchise.commissionPlans.applyDefaultsError')),
    });
  }

  get gstApplies(): boolean {
    return this.form.controls.gstTreatment.value !== 'NOT_APPLICABLE';
  }

  /** The active PERCENTAGE lines' basis points added up; the plan is valid when this is 10000. Kept in step with the lines. */
  readonly lineSum = signal(percentageSum(this.lines.getRawValue()));

  lineGroups(): LineGroup[] {
    return this.lines.controls;
  }

  /**
   * Basis points as a plain percentage ("500" -> "5%", "5" -> "0.05%"), shown next to every basis-point field so nobody types 5
   * meaning 5%. Empty for a blank or non-whole value.
   */
  percent(bp: number | string | null | undefined): string {
    if (bp === null || bp === undefined || bp === '') {
      return '';
    }
    return formatBasisPoints(typeof bp === 'string' ? Number(bp) : bp);
  }

  addLine(): void {
    if (this.lines.length >= MAX_PLAN_LINES) {
      return;
    }
    const used = new Set(this.lines.controls.map((c) => c.controls.party.value));
    this.lines.push(buildLineGroup(this.fb, this.parties.find((p) => !used.has(p)) ?? 'PLATFORM'));
  }

  removeLine(index: number): void {
    if (this.lines.length > 1) {
      this.lines.removeAt(index);
    }
  }

  isFixedLine(line: LineGroup): boolean {
    return line.controls.valueType.value === 'FIXED';
  }

  /** Opens the detail of a plan, read from the server so the lines are what is stored. */
  viewDetail(row: CommissionPlanRow): void {
    this.detail.set(row);
    this.detailLoading.set(true);
    this.service.getCommissionPlan(row.id)
      .pipe(finalize(() => this.detailLoading.set(false)))
      .subscribe({
        next: (plan) => this.detail.set(plan),
        error: (err) => {
          this.notifier.error(this.errors.messageFor(err, 'adminFranchise.commissionPlans.loadError'));
          this.detail.set(null);
        },
      });
  }

  closeDetail(): void {
    this.detail.set(null);
  }

  protected override summaryPath(): string | null {
    return '/commission-plans';
  }

  protected override columnDefs(): readonly { key: string; labelKey: string }[] {
    return [
      { key: 'scope', labelKey: 'adminFranchise.fields.appliesTo' },
      { key: 'planVersion', labelKey: 'adminFranchise.fields.planVersion' },
      { key: 'gst', labelKey: 'adminFranchise.fields.gst' },
      { key: 'lines', labelKey: 'adminFranchise.fields.lines' },
      { key: 'period', labelKey: 'adminFranchise.fields.period' },
      { key: 'status', labelKey: 'adminShared.fields.status' },
    ];
  }

  protected fetch(filter: RuleListFilter, page: number, size: number): Observable<PageResult<CommissionPlanRow>> {
    return this.service.listCommissionPlans(filter, page, size);
  }

  protected fetchOne(id: string): Observable<CommissionPlanRow> {
    return this.service.getCommissionPlan(id);
  }

  protected readPrivilege(): string {
    return this.privileges.planRead;
  }

  protected override supportsNamedPlans(): boolean {
    return true;
  }

  protected create(request: CommissionPlanRequest): Observable<CommissionPlanRow> {
    return this.service.createCommissionPlan(request);
  }

  protected update(id: string, request: CommissionPlanRequest): Observable<CommissionPlanRow> {
    return this.service.updateCommissionPlan(id, request);
  }

  protected buildRequest(version: number | null): CommissionPlanRequest {
    const raw = this.form.getRawValue();
    return {
      ...toScopeRequest(raw.scope),
      ...toPeriodRequest(raw.period, version),
      gstTreatment: raw.gstTreatment,
      ...compact({
        gstRateBp: raw.gstTreatment === 'NOT_APPLICABLE' ? null : raw.gstRateBp,
        roundingMode: raw.roundingMode,
        remainderParty: raw.remainderParty,
        cashbackCondition: raw.cashbackCondition,
        unearnedCashbackParty: raw.unearnedCashbackParty,
        agentMinBp: raw.agentMinBp,
        agentMaxBp: raw.agentMaxBp,
      }),
      lines: raw.lines.map((line) => toLineRequest(line, this.appCurrency())),
    };
  }

  protected fillFrom(row: CommissionPlanRow): void {
    this.form.patchValue({
      gstTreatment: row.gstTreatment,
      gstRateBp: row.gstRateBp,
      roundingMode: row.roundingMode,
      remainderParty: row.remainderParty,
      cashbackCondition: row.cashbackCondition,
      unearnedCashbackParty: row.unearnedCashbackParty,
      agentMinBp: row.agentMinBp,
      agentMaxBp: row.agentMaxBp,
    });
    this.lines.clear();
    for (const line of row.lines ?? []) {
      const group = buildLineGroup(this.fb, line.party);
      group.setValue(lineToForm(line));
      this.lines.push(group);
    }
    if (this.lines.length === 0) {
      this.lines.push(buildLineGroup(this.fb, 'OWNER'));
    }
  }

  protected resetOwnParts(): void {
    this.form.patchValue({
      gstTreatment: 'NOT_APPLICABLE', gstRateBp: null, roundingMode: 'HALF_UP', remainderParty: 'OWNER', cashbackCondition: 'ALWAYS',
      unearnedCashbackParty: 'PLATFORM', agentMinBp: null, agentMaxBp: null,
    });
    this.lines.clear();
    this.lines.push(buildLineGroup(this.fb, 'OWNER'));
  }
}
