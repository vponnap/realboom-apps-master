import { Component } from '@angular/core';
import { Validators } from '@angular/forms';
import { Observable } from 'rxjs';
import { DEFAULT_CURRENCY, FRANCHISE_ADMIN_PRIVILEGES, GST_TREATMENT_LABEL_KEYS, PERCENTAGE_BASE_LABEL_KEYS, PLAN_SCOPE_LEVELS } from '../franchise-admin.constants';
import {
  buildFeeTermsGroup, currencyOfAmounts, currencyValidators, feeTermsToForm, integerValidator, toFeeTermsRequest, toPeriodRequest, toScopeRequest,
} from '../franchise-admin.forms';
import { compact } from '../franchise-admin.helpers';
import { FeeScheduleRequest, FeeScheduleRow, PageResult, RuleListFilter } from '../franchise-admin.models';
import { RuleScreenBase, RuleScreenMessages } from '../rule-screen.base';

/**
 * Fee schedules (`franchise.fee_schedule`): what a new franchise is charged and how many agents and members it may have, by scope.
 * A signed franchise keeps its own fee; the schedule is never read back into existing franchises.
 */
@Component({
  selector: 'app-fee-schedule',
  standalone: false,
  templateUrl: './fee-schedule.html',
  styleUrl: './franchise-screen.scss',
})
export class FeeScheduleScreen extends RuleScreenBase<FeeScheduleRow, FeeScheduleRequest> {
  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  readonly gstKeys = GST_TREATMENT_LABEL_KEYS;
  readonly baseKeys = PERCENTAGE_BASE_LABEL_KEYS;
  /** A fee schedule can also be a named plan that franchise packages pick. */
  readonly scopeLevels = PLAN_SCOPE_LEVELS;

  readonly terms = buildFeeTermsGroup(this.fb);
  readonly form = this.fb.group({
    scope: this.scope,
    period: this.period,
    terms: this.terms,
    currency: this.fb.control(DEFAULT_CURRENCY, currencyValidators),
    maxAgents: this.fb.control<number | null>(null, [Validators.min(1), integerValidator]),
    maxMembers: this.fb.control<number | null>(null, [Validators.min(1), integerValidator]),
  });

  protected readonly messages: RuleScreenMessages = {
    loadError: 'adminFranchise.feeSchedule.loadError',
    saveError: 'adminFranchise.feeSchedule.saveError',
    created: 'adminFranchise.feeSchedule.created',
    updated: 'adminFranchise.feeSchedule.updated',
    closed: 'adminFranchise.feeSchedule.closed',
    staleReload: 'adminFranchise.common.staleReload',
  };

  protected override summaryPath(): string | null {
    return '/fee-schedules';
  }

  protected override columnDefs(): readonly { key: string; labelKey: string }[] {
    return [
      { key: 'scope', labelKey: 'adminFranchise.fields.appliesTo' },
      { key: 'terms', labelKey: 'adminFranchise.fields.fee' },
      { key: 'gst', labelKey: 'adminFranchise.fields.gst' },
      { key: 'places', labelKey: 'adminFranchise.fields.places' },
      { key: 'scheduleVersion', labelKey: 'adminFranchise.fields.version' },
      { key: 'period', labelKey: 'adminFranchise.fields.period' },
      { key: 'status', labelKey: 'adminShared.fields.status' },
    ];
  }

  protected fetch(filter: RuleListFilter, page: number, size: number): Observable<PageResult<FeeScheduleRow>> {
    return this.service.listFeeSchedules(filter, page, size);
  }

  protected fetchOne(id: string): Observable<FeeScheduleRow> {
    return this.service.getFeeSchedule(id);
  }

  protected readPrivilege(): string {
    return this.privileges.feeRead;
  }

  protected override supportsNamedPlans(): boolean {
    return true;
  }

  protected create(request: FeeScheduleRequest): Observable<FeeScheduleRow> {
    return this.service.createFeeSchedule(request);
  }

  protected update(id: string, request: FeeScheduleRequest): Observable<FeeScheduleRow> {
    return this.service.updateFeeSchedule(id, request);
  }

  protected buildRequest(version: number | null): FeeScheduleRequest {
    const raw = this.form.getRawValue();
    const currency = raw.currency.trim().toUpperCase();
    return {
      ...toScopeRequest(raw.scope),
      ...toPeriodRequest(raw.period, version),
      ...compact({ maxAgents: raw.maxAgents, maxMembers: raw.maxMembers }),
      currency,
      terms: toFeeTermsRequest(raw.terms, currency),
    };
  }

  protected fillFrom(row: FeeScheduleRow): void {
    this.terms.setValue(feeTermsToForm(row.terms));
    const currency = row.currency?.trim()
      || currencyOfAmounts([row.terms.fixedAmount, row.terms.minAmount, row.terms.maxAmount], DEFAULT_CURRENCY);
    this.form.patchValue({ currency, maxAgents: row.maxAgents, maxMembers: row.maxMembers });
  }

  protected resetOwnParts(): void {
    this.terms.reset({
      feeType: 'FIXED', fixedAmount: '', percentageBp: null, percentageBase: '', minAmount: '', maxAmount: '', gstTreatment: 'NOT_APPLICABLE', gstRateBp: null,
    });
    this.form.patchValue({ currency: DEFAULT_CURRENCY, maxAgents: null, maxMembers: null });
  }
}
