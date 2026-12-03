import { NgModule } from '@angular/core';
import { AreaMap } from '../../shared/map/area-map';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigServiceability } from './serviceability';
import { ConfigServiceabilityRoutingModule } from './serviceability-routing-module';

/** Serviceability check (Rider_ConfigService `/config/serviceability` + Rider_PricingService estimate). */
@NgModule({
  declarations: [ConfigServiceability],
  imports: [SharedModule, SharedUiModule, AreaMap, ConfigServiceabilityRoutingModule],
})
export class ConfigServiceabilityModule {}
