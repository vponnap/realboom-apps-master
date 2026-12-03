import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { FranchiseClosePanel } from './components/franchise-close-panel';
import { FranchiseCodePipe } from './components/franchise-code.pipe';
import { FranchisePicker } from './components/franchise-picker';
import { FranchiseFeeTerms } from './components/franchise-fee-terms';
import { FranchiseFormHeader } from './components/franchise-form-header';
import { FranchiseMoneyPipe } from './components/franchise-money.pipe';
import { FranchiseScopeFields } from './components/franchise-scope-fields';
import { FranchiseScopeFilter } from './components/franchise-scope-filter';
import { FranchiseAdminRoutingModule } from './franchise-admin-routing-module';
import { CommissionPlansScreen } from './screens/commission-plans';
import { DriverSubscriptionsScreen } from './screens/driver-subscriptions';
import { FeeScheduleScreen } from './screens/fee-schedule';
import { FranchiseLedgerScreen } from './screens/franchise-ledger';
import { PayoutApprovalsScreen } from './screens/payout-approvals';
import { PayoutRulesScreen } from './screens/payout-rules';
import { ReferralPlansScreen } from './screens/referral-plans';
import { RuleResolverScreen } from './screens/rule-resolver';

/** The franchise money-rule screens (Rider_FranchiseService): fee schedule, commission and referral plans, payout rules, resolver, approvals, ledger, driver subscriptions. */
@NgModule({
  declarations: [
    FeeScheduleScreen, CommissionPlansScreen, ReferralPlansScreen, PayoutRulesScreen, RuleResolverScreen, PayoutApprovalsScreen, FranchiseLedgerScreen,
    DriverSubscriptionsScreen,
    FranchiseScopeFilter, FranchiseScopeFields, FranchiseFeeTerms, FranchiseClosePanel, FranchiseMoneyPipe,
    FranchisePicker, FranchiseCodePipe, FranchiseFormHeader,
  ],
  imports: [SharedModule, SharedUiModule, FranchiseAdminRoutingModule],
})
export class FranchiseAdminModule {}
