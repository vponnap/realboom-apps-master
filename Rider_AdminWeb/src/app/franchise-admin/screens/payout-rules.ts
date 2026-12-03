import { Component } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { DEFAULT_CURRENCY, FRANCHISE_ADMIN_PRIVILEGES, GST_TREATMENT_LABEL_KEYS } from '../franchise-admin.constants';
import {
  buildFeeTermsGroup, currencyOfAmounts, currencyValidators, feeTermsToForm, optionalMoney, payoutRuleValidator, toFeeTermsRequest, toPeriodRequest, toScopeRequest,
} from '../franchise-admin.forms';
import { compact, moneyToAmount, moneyToText } from '../franchise-admin.helpers';
import { PageResult, PayoutRuleRequest, PayoutRuleRow, RuleListFilter } from '../franchise-admin.models';
import { RuleScreenBase, RuleScreenMessages } from '../rule-screen.base';

/** Payout rules (`franchise.payout_rules`): the smallest payout and the fee taken from a payout, by scope. */
@Component({
  selector: 'app-payout-rules',
  standalone: false,
  templateUrl: './payout-rules.html',
  styleUrl: './franchise-screen.scss',
})
export class PayoutRulesScreen extends RuleScreenBase<PayoutRuleRow, PayoutRuleRequest> {
  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  readonly gstKeys = GST_TREATMENT_LABEL_KEYS;

  readonly fee = buildFeeTermsGroup(this.fb, true);
  readonly form = this.fb.group({
    scope: this.scope,
    period: this.period,
    minimumAmount: this.fb.control('', optionalMoney),
    hasFee: this.fb.control(false),
    fee: this.fee,
    currency: this.fb.control(DEFAULT_CURRENCY, currencyValidators),
  }, { validators: payoutRuleValidator });

  protected readonly messages: RuleScreenMessages = {
    loadError: 'adminFranchise.payoutRules.loadError',
    saveError: 'adminFranchise.payoutRules.saveError',
    created: 'adminFranchise.payoutRules.created',
    updated: 'adminFranchise.payoutRules.updated',
    closed: 'adminFranchise.payoutRules.closed',
    staleReload: 'adminFranchise.common.staleReload',
  };

  constructor() {
    super();
    this.fee.disable();
    this.form.controls.hasFee.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((on) => this.toggleFee(on));
  }

  private toggleFee(on: boolean): void {
    if (on) {
      this.fee.enable({ emitEvent: false });
    } else {
      this.fee.disable({ emitEvent: false });
    }
  }

  protected override summaryPath(): string | null {
    return '/payout-rules';
  }

  protected override columnDefs(): readonly { key: string; labelKey: string }[] {
    return [
      { key: 'scope', labelKey: 'adminFranchise.fields.appliesTo' },
      { key: 'minimumAmount', labelKey: 'adminFranchise.fields.minimumAmount' },
      { key: 'fee', labelKey: 'adminFranchise.fields.payoutFee' },
      { key: 'ruleVersion', labelKey: 'adminFranchise.fields.version' },
      { key: 'period', labelKey: 'adminFranchise.fields.period' },
      { key: 'status', labelKey: 'adminShared.fields.status' },
    ];
  }

  protected fetch(filter: RuleListFilter, page: number, size: number): Observable<PageResult<PayoutRuleRow>> {
    return this.service.listPayoutRules(filter, page, size);
  }

  protected fetchOne(id: string): Observable<PayoutRuleRow> {
    return this.service.getPayoutRule(id);
  }

  protected readPrivilege(): string {
    return this.privileges.payoutRuleRead;
  }

  protected create(request: PayoutRuleRequest): Observable<PayoutRuleRow> {
    return this.service.createPayoutRule(request);
  }

  protected update(id: string, request: PayoutRuleRequest): Observable<PayoutRuleRow> {
    return this.service.updatePayoutRule(id, request);
  }

  protected buildRequest(version: number | null): PayoutRuleRequest {
    const raw = this.form.getRawValue();
    const currency = raw.currency.trim().toUpperCase();
    return {
      ...toScopeRequest(raw.scope),
      ...toPeriodRequest(raw.period, version),
      currency,
      ...compact({ minimumAmount: moneyToAmount(raw.minimumAmount, currency) }),
      ...(raw.hasFee ? { fee: toFeeTermsRequest(raw.fee, currency) } : {}),
    };
  }

  protected fillFrom(row: PayoutRuleRow): void {
    const currency = row.currency?.trim() || currencyOfAmounts(
      [row.minimumAmount, row.fee?.fixedAmount, row.fee?.minAmount, row.fee?.maxAmount], DEFAULT_CURRENCY,
    );
    this.form.patchValue({ minimumAmount: moneyToText(row.minimumAmount), currency });
    this.form.controls.hasFee.setValue(!!row.fee);
    if (row.fee) {
      this.fee.setValue(feeTermsToForm(row.fee));
    }
  }

  protected resetOwnParts(): void {
    this.form.controls.hasFee.setValue(false);
    this.fee.reset({
      feeType: 'FIXED', fixedAmount: '', percentageBp: null, percentageBase: 'PAYOUT_AMOUNT', minAmount: '', maxAmount: '', gstTreatment: 'NOT_APPLICABLE', gstRateBp: null,
    });
    this.fee.disable();
    this.form.patchValue({ minimumAmount: '', currency: DEFAULT_CURRENCY });
  }
}
