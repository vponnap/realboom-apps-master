import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { PhotoVerification } from './photo-verification';
import { PhotoVerificationRoutingModule } from './photo-verification-routing-module';

@NgModule({
  declarations: [PhotoVerification],
  imports: [SharedModule, PhotoVerificationRoutingModule],
})
export class PhotoVerificationModule {}
