import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { FareEngineRoutingModule } from './fare-engine-routing-module';
import { FareEngine } from './fare-engine';

@NgModule({
  declarations: [FareEngine],
  imports: [SharedModule, FareEngineRoutingModule],
})
export class FareEngineModule {}
