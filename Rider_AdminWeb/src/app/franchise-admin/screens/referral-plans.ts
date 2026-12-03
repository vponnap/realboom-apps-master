import { Component } from '@angular/core';
import { Validators } from '@angular/forms';
import { Observable } from 'rxjs';
import { FRANCHISE_ADMIN_PRIVILEGES, PLAN_SCOPE_LEVELS, VALUE_TYPES, VALUE_TYPE_LABEL_KEYS } from '../franchise-admin.constants';
import {
  basisPointsValidators, integerValidator, optionalMoney, referralRateValidator, toPeriodRequest, toScopeRequest,
} from '../franchise-admin.forms';
import { compact, moneyToAmount, moneyToText } from '../franchise-admin.helpers';
import { PageResult, ReferralPlanRequest, ReferralPlanRow, RuleListFilter, ValueType } from '../franchise-admin.models';
import { RuleScreenBase, RuleScreenMessages } from '../rule-screen.base';

/** Referral plans (`franchise.referral_plans`): what a referrer earns, carved out of the remainder party's share. One level only. */
@Component({
  selector: 'app-referral-plans',
  standalone: false,
  templateUrl: './referral-plans.html',
  styleUrl: './franchise-screen.scss',
})
export class ReferralPlansScreen extends RuleScreenBase<ReferralPlanRow, ReferralPlanRequest> {
  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  readonly valueTypes = VALUE_TYPES;
  readonly valueTypeKeys = VALUE_TYPE_LABEL_KEYS;
  /** A referral plan can also be a named plan that franchise packages pick. */
  readonly scopeLevels = PLAN_SCOPE_LEVELS;

  readonly rate = this.fb.group({
    valueType: this.fb.control<ValueType>('PERCENTAGE'),
    basisPoints: this.fb.control<number | null>(null, basisPointsValidators(0)),
    fixedAmount: this.fb.control('', optionalMoney),
    minAmount: this.fb.control('', optionalMoney),
    maxAmount: this.fb.control('', optionalMoney),
  }, { validators: referralRateValidator });

  readonly form = this.fb.group({
    scope: this.scope,
    period: this.period,
    rate: this.rate,
    maxReferralsPerMember: this.fb.control<number | null>(null, [Validators.min(1), integerValidator]),
  });

  protected readonly messages: RuleScreenMessages = {
    loadError: 'adminFranchise.referralPlans.loadError',
    saveError: 'adminFranchise.referralPlans.saveError',
    created: 'adminFranchise.referralPlans.created',
    updated: 'adminFranchise.referralPlans.updated',
    closed: 'adminFranchise.referralPlans.closed',
    staleReload: 'adminFranchise.common.staleReload',
  };

  get isFixed(): boolean {
    return this.rate.controls.valueType.value === 'FIXED';
  }

  protected override summaryPath(): string | null {
    return '/referral-plans';
  }

  protected override columnDefs(): readonly { key: string; labelKey: string }[] {
    return [
      { key: 'scope', labelKey: 'adminFranchise.fields.appliesTo' },
      { key: 'rate', labelKey: 'adminFranchise.fields.rate' },
      { key: 'maxReferralsPerMember', labelKey: 'adminFranchise.fields.maxReferralsPerMember' },
      { key: 'ruleVersion', labelKey: 'adminFranchise.fields.version' },
      { key: 'period', labelKey: 'adminFranchise.fields.period' },
      { key: 'status', labelKey: 'adminShared.fields.status' },
    ];
  }

  protected fetch(filter: RuleListFilter, page: number, size: number): Observable<PageResult<ReferralPlanRow>> {
    return this.service.listReferralPlans(filter, page, size);
  }

  protected fetchOne(id: string): Observable<ReferralPlanRow> {
    return this.service.getReferralPlan(id);
  }

  protected readPrivilege(): string {
    return this.privileges.referralRead;
  }

  protected override supportsNamedPlans(): boolean {
    return true;
  }

  protected create(request: ReferralPlanRequest): Observable<ReferralPlanRow> {
    return this.service.createReferralPlan(request);
  }

  protected update(id: string, request: ReferralPlanRequest): Observable<ReferralPlanRow> {
    return this.service.updateReferralPlan(id, request);
  }

  protected buildRequest(version: number | null): ReferralPlanRequest {
    const raw = this.form.getRawValue();
    const rate = raw.rate;
    const currency = this.appCurrency();
    const rateParts = rate.valueType === 'FIXED'
      ? { fixedAmount: moneyToAmount(rate.fixedAmount, currency) }
      : { basisPoints: rate.basisPoints, minAmount: moneyToAmount(rate.minAmount, currency), maxAmount: moneyToAmount(rate.maxAmount, currency) };
    return {
      ...toScopeRequest(raw.scope),
      ...toPeriodRequest(raw.period, version),
      valueType: rate.valueType,
      ...compact({ ...rateParts, maxReferralsPerMember: raw.maxReferralsPerMember }),
    };
  }

  protected fillFrom(row: ReferralPlanRow): void {
    this.rate.setValue({
      valueType: row.rate.valueType,
      basisPoints: row.rate.basisPoints,
      fixedAmount: moneyToText(row.rate.fixedAmount),
      minAmount: moneyToText(row.rate.minAmount),
      maxAmount: moneyToText(row.rate.maxAmount),
    });
    this.form.patchValue({ maxReferralsPerMember: row.maxReferralsPerMember });
  }

  protected resetOwnParts(): void {
    this.rate.reset({ valueType: 'PERCENTAGE', basisPoints: null, fixedAmount: '', minAmount: '', maxAmount: '' });
    this.form.patchValue({ maxReferralsPerMember: null });
  }
}
