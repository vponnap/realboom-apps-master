import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { MatchDigest } from './match-digest';
import { MatchDigestRoutingModule } from './match-digest-routing-module';

@NgModule({
  declarations: [MatchDigest],
  imports: [SharedModule, MatchDigestRoutingModule],
})
export class MatchDigestModule {}
