import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { FleetMap } from './fleet-map';
import { FleetMapRoutingModule } from './fleet-map-routing-module';

@NgModule({
  declarations: [FleetMap],
  imports: [SharedModule, SharedUiModule, FleetMapRoutingModule],
})
export class FleetMapModule {}
