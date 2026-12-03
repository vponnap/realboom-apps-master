import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { PlatformConfig } from './platform-config';
import { PlatformConfigRoutingModule } from './platform-config-routing-module';

@NgModule({
  declarations: [PlatformConfig],
  imports: [SharedModule, PlatformConfigRoutingModule],
})
export class PlatformConfigModule {}
