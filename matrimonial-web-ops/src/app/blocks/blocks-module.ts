import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { BlocksPage } from './blocks';
import { BlocksRoutingModule } from './blocks-routing-module';

@NgModule({
  declarations: [BlocksPage],
  imports: [SharedModule, BlocksRoutingModule],
})
export class BlocksModule {}
