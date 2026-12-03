import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { Activations } from './activations';
import { ActivationsRoutingModule } from './activations-routing-module';

@NgModule({
  declarations: [Activations],
  imports: [SharedModule, ActivationsRoutingModule],
})
export class ActivationsModule {}
