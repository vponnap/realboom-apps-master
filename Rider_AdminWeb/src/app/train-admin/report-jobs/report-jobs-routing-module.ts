import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { TrainAdminReportJobs } from './report-jobs';

// The screen key and permission are set on the route that lazy-loads this module (train-admin-routing-module).
const routes: Routes = [{ path: '', component: TrainAdminReportJobs }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class TrainAdminReportJobsRoutingModule {}
