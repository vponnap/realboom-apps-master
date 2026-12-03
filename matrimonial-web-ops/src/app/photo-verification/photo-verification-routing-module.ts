import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { PhotoVerification } from './photo-verification';

const routes: Routes = [{ path: '', component: PhotoVerification }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class PhotoVerificationRoutingModule {}
