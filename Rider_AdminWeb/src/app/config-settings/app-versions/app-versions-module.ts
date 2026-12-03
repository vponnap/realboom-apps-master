import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { ConfigAppVersions } from './app-versions';
import { ConfigAppVersionsRoutingModule } from './app-versions-routing-module';

/** App versions (Rider_ConfigService `/config/app-versions`). */
@NgModule({
  declarations: [ConfigAppVersions],
  imports: [SharedModule, SharedUiModule, ConfigAppVersionsRoutingModule],
})
export class ConfigAppVersionsModule {}
