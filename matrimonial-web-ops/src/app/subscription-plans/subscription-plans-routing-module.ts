import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { MATRIMONY_SUBSCRIPTION_PLAN_EDITOR_SCREEN_KEY, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { PlanEditor } from './editor/plan-editor';
import { SubscriptionPlans } from './subscription-plans';

const editorData = { [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_SUBSCRIPTION_PLAN_EDITOR_SCREEN_KEY };

const routes: Routes = [
  { path: '', component: SubscriptionPlans },
  { path: 'new', component: PlanEditor, data: editorData },
  { path: ':id/edit', component: PlanEditor, data: editorData },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class SubscriptionPlansRoutingModule {}
