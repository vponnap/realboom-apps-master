import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigVehicleTypes } from './vehicle-types';
import { ConfigVehicleTypesRoutingModule } from './vehicle-types-routing-module';

/** Vehicle-type catalogue (Rider_ConfigService `/config/vehicle-types`) with each type's passenger capacity and city switches. */
@NgModule({
  declarations: [ConfigVehicleTypes],
  imports: [SharedModule, SharedUiModule, ConfigVehicleTypesRoutingModule],
})
export class ConfigVehicleTypesModule {}
