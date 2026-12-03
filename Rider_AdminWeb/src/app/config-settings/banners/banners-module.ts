import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigBanners } from './banners';
import { ConfigBannersRoutingModule } from './banners-routing-module';

/** Banners (Rider_ConfigService `/config/banners`). */
@NgModule({
  declarations: [ConfigBanners],
  imports: [SharedModule, SharedUiModule, ConfigBannersRoutingModule],
})
export class ConfigBannersModule {}
