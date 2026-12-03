import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { StationQueueComponent } from './station-queue.component';

const routes: Routes = [
  { path: '', component: StationQueueComponent },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class StationQueueRoutingModule {}
