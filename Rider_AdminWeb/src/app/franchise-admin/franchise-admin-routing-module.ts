import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../auth/permission-guard';
import { SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import {
  FRANCHISE_ADMIN_FORM_SCREEN_KEYS, FRANCHISE_ADMIN_PERMISSIONS, FRANCHISE_ADMIN_SCREEN_KEYS, RULE_FORM_MODE_ROUTE_DATA, RULE_FORM_PATHS,
  RULE_LIST_PATH_ROUTE_DATA,
} from './franchise-admin.constants';
import { RuleFormMode } from './rule-screen.base';
import { CommissionPlansScreen } from './screens/commission-plans';
import { DriverSubscriptionsScreen } from './screens/driver-subscriptions';
import { FeeScheduleScreen } from './screens/fee-schedule';
import { FranchiseLedgerScreen } from './screens/franchise-ledger';
import { PayoutApprovalsScreen } from './screens/payout-approvals';
import { PayoutRulesScreen } from './screens/payout-rules';
import { ReferralPlansScreen } from './screens/referral-plans';
import { RuleResolverScreen } from './screens/rule-resolver';

/** One screen: its component, the permission that opens it and the key its view is reported under. */
function screen(path: string, component: Routes[number]['component'], permission: string, screenKey: string): Routes[number] {
  return { path, component, canActivate: [permissionGuard], data: { permission, [SCREEN_KEY_ROUTE_DATA]: screenKey } };
}

/**
 * A rule screen: its list, plus its add, change and new-version pages (the same component, opened as a page of its own like
 * the UAM forms). The pages are opened with the list's own permission; each save is still checked against its privilege.
 */
function ruleScreen(path: string, component: Routes[number]['component'], permission: string, screenKey: string, formScreenKey: string): Routes {
  const list = screen(path, component, permission, screenKey);
  const page = (pagePath: string, mode: RuleFormMode): Routes[number] => {
    const route = screen(`${path}/${pagePath}`, component, permission, formScreenKey);
    return { ...route, data: { ...route.data, [RULE_LIST_PATH_ROUTE_DATA]: path, [RULE_FORM_MODE_ROUTE_DATA]: mode } };
  };
  return [
    { ...list, data: { ...list.data, [RULE_LIST_PATH_ROUTE_DATA]: path } },
    page(RULE_FORM_PATHS.create, 'create'),
    page(`:id/${RULE_FORM_PATHS.edit}`, 'edit'),
    page(`:id/${RULE_FORM_PATHS.version}`, 'version'),
  ];
}

/** Routes of the franchise money rules and ledger (mounted at `franchise-admin`); each screen has its own permission. */
export const FRANCHISE_ADMIN_ROUTES: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'fee-schedule' },
  ...ruleScreen('fee-schedule', FeeScheduleScreen, FRANCHISE_ADMIN_PERMISSIONS.feeSchedule, FRANCHISE_ADMIN_SCREEN_KEYS.feeSchedule,
    FRANCHISE_ADMIN_FORM_SCREEN_KEYS.feeSchedule),
  ...ruleScreen('commission-plans', CommissionPlansScreen, FRANCHISE_ADMIN_PERMISSIONS.commissionPlans, FRANCHISE_ADMIN_SCREEN_KEYS.commissionPlans,
    FRANCHISE_ADMIN_FORM_SCREEN_KEYS.commissionPlans),
  ...ruleScreen('referral-plans', ReferralPlansScreen, FRANCHISE_ADMIN_PERMISSIONS.referralPlans, FRANCHISE_ADMIN_SCREEN_KEYS.referralPlans,
    FRANCHISE_ADMIN_FORM_SCREEN_KEYS.referralPlans),
  ...ruleScreen('payout-rules', PayoutRulesScreen, FRANCHISE_ADMIN_PERMISSIONS.payoutRules, FRANCHISE_ADMIN_SCREEN_KEYS.payoutRules,
    FRANCHISE_ADMIN_FORM_SCREEN_KEYS.payoutRules),
  screen('rule-resolver', RuleResolverScreen, FRANCHISE_ADMIN_PERMISSIONS.ruleResolver, FRANCHISE_ADMIN_SCREEN_KEYS.ruleResolver),
  screen('payout-approvals', PayoutApprovalsScreen, FRANCHISE_ADMIN_PERMISSIONS.payoutApprovals, FRANCHISE_ADMIN_SCREEN_KEYS.payoutApprovals),
  screen('ledger', FranchiseLedgerScreen, FRANCHISE_ADMIN_PERMISSIONS.ledger, FRANCHISE_ADMIN_SCREEN_KEYS.ledger),
  screen('driver-subscriptions', DriverSubscriptionsScreen, FRANCHISE_ADMIN_PERMISSIONS.driverSubscriptions,
    FRANCHISE_ADMIN_SCREEN_KEYS.driverSubscriptions),
];

@NgModule({
  imports: [RouterModule.forChild(FRANCHISE_ADMIN_ROUTES)],
  exports: [RouterModule],
})
export class FranchiseAdminRoutingModule {}
