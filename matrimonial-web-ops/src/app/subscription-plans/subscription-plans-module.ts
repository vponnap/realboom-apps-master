import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { PlanEditor } from './editor/plan-editor';
import { PlanCard } from './plan-card/plan-card';
import { SubscriptionPlans } from './subscription-plans';
import { SubscriptionPlansRoutingModule } from './subscription-plans-routing-module';

@NgModule({
  declarations: [SubscriptionPlans, PlanEditor, PlanCard],
  imports: [SharedModule, SubscriptionPlansRoutingModule],
})
export class SubscriptionPlansModule {}
