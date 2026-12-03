import { NgModule } from '@angular/core';
import { AreaMap } from '../../shared/map/area-map';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigCities } from './cities';
import { ConfigCitiesRoutingModule } from './cities-routing-module';
import { CityDispatchSettings } from './city-dispatch-settings';

/** Cities master (Rider_ConfigService `/config/cities`) with each city's service area and dispatch & radius settings. */
@NgModule({
  declarations: [ConfigCities, CityDispatchSettings],
  imports: [SharedModule, SharedUiModule, AreaMap, ConfigCitiesRoutingModule],
})
export class ConfigCitiesModule {}
