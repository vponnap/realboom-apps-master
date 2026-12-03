import { NgModule } from '@angular/core';
import { SharedModule } from '../../shared/shared-module';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminReportJobs } from './report-jobs';
import { TrainAdminReportJobsRoutingModule } from './report-jobs-routing-module';

@NgModule({
  declarations: [TrainAdminReportJobs],
  imports: [SharedModule, SharedUiModule, TrainAdminReportJobsRoutingModule],
})
export class TrainAdminReportJobsModule {}
