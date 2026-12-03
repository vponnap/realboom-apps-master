import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { Sos } from './sos';
import { SosRoutingModule } from './sos-routing-module';

@NgModule({
  declarations: [Sos],
  imports: [SharedModule, SharedUiModule, SosRoutingModule],
})
export class SosModule {}
