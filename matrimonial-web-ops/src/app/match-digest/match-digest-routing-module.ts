import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { MatchDigest } from './match-digest';

const routes: Routes = [{ path: '', component: MatchDigest }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class MatchDigestRoutingModule {}
