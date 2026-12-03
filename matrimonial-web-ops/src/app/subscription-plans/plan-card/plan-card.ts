import { Component, EventEmitter, Input, Output } from '@angular/core';

import { SubscriptionPlan } from '../../shared/models/models';
import { SUBSCRIPTION_PLANS_PRIVILEGES } from '../subscription-plans.constants';
import { PlanBenefitLine, planBenefitLines, planDuration } from '../subscription-plans.helpers';

/**
 * One plan as a customer reads it: tier, price (with the discount), length and what it includes. The same card is the list's
 * building block and the editor's live preview; the Ops actions and member figures show only outside the preview.
 */
@Component({
  selector: 'app-plan-card',
  standalone: false,
  templateUrl: './plan-card.html',
  styleUrl: './plan-card.scss',
})
export class PlanCard {
  @Input({ required: true }) plan!: SubscriptionPlan;
  /** True in the editor: no actions or member figures, only the customer's view. */
  @Input() preview = false;
  @Input() members = 0;
  @Input() expiringSoon = 0;
  /** True while an action on this plan is in flight. */
  @Input() busy = false;

  @Output() edit = new EventEmitter<SubscriptionPlan>();
  @Output() duplicate = new EventEmitter<SubscriptionPlan>();
  @Output() activate = new EventEmitter<SubscriptionPlan>();
  @Output() deactivate = new EventEmitter<SubscriptionPlan>();

  readonly privileges = SUBSCRIPTION_PLANS_PRIVILEGES;

  get lines(): PlanBenefitLine[] {
    return planBenefitLines(this.plan);
  }

  get duration(): { key: string; params: Record<string, unknown> } {
    return planDuration(this.plan.durationDays);
  }
}
