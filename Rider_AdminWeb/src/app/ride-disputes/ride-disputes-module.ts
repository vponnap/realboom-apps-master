import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { RideDisputes } from './ride-disputes';
import { RideDisputesRoutingModule } from './ride-disputes-routing-module';

@NgModule({
  declarations: [RideDisputes],
  imports: [SharedModule, SharedUiModule, RideDisputesRoutingModule],
})
export class RideDisputesModule {}
