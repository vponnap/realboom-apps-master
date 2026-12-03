import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { BlocksPage } from './blocks';

const routes: Routes = [{ path: '', component: BlocksPage }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class BlocksRoutingModule {}
