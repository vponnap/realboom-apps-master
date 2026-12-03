import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { SharedUiModule } from '../shared/ui/shared-ui-module';
import { ChangeRequestsRoutingModule } from './change-requests-routing-module';
import { ChangeRequestsList } from './change-requests';
import { ChangeRequestDetail } from './change-request-detail';

/** Change requests (maker-checker review). List and detail screens. */
@NgModule({
  declarations: [ChangeRequestsList, ChangeRequestDetail],
  imports: [SharedModule, SharedUiModule, ChangeRequestsRoutingModule],
})
export class ChangeRequestsModule {}
