import { Component, Input } from '@angular/core';
import {
  FEE_TYPES, FEE_TYPE_LABEL_KEYS, GST_TREATMENTS, GST_TREATMENT_LABEL_KEYS, PAYOUT_FEE_BASE, PERCENTAGE_BASES, PERCENTAGE_BASE_LABEL_KEYS,
} from '../franchise-admin.constants';
import { FeeTermsGroup } from '../franchise-admin.forms';

/** Fee terms (FIXED amount or PERCENTAGE of a base with caps) and their GST treatment; used by fee schedules and payout rules. */
@Component({
  selector: 'app-franchise-fee-terms',
  standalone: false,
  templateUrl: './franchise-fee-terms.html',
  styleUrl: './franchise-component.scss',
})
export class FranchiseFeeTerms {
  @Input({ required: true }) group!: FeeTermsGroup;
  /** A payout rule's fee: a percentage can only be of the payout amount. */
  @Input() payoutFee = false;
  /** Prefix for element ids so two instances on a page stay distinct. */
  @Input() idPrefix = 'fa-fee';
  /** Currency of the amounts (the rule's own); the amount fields show its symbol and decimal places. Empty: the app's currency. */
  @Input() currency = '';

  readonly feeTypes = FEE_TYPES;
  readonly feeTypeKeys = FEE_TYPE_LABEL_KEYS;
  readonly gstTreatments = GST_TREATMENTS;
  readonly gstKeys = GST_TREATMENT_LABEL_KEYS;
  readonly baseKeys = PERCENTAGE_BASE_LABEL_KEYS;

  get bases(): readonly string[] {
    return this.payoutFee ? [PAYOUT_FEE_BASE] : PERCENTAGE_BASES;
  }

  get isFixed(): boolean {
    return this.group.controls.feeType.value === 'FIXED';
  }

  get gstApplies(): boolean {
    return this.group.controls.gstTreatment.value !== 'NOT_APPLICABLE';
  }
}
