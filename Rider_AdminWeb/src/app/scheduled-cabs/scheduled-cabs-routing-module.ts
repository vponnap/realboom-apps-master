import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { ScheduledCabsComponent } from './scheduled-cabs.component';

const routes: Routes = [{ path: '', component: ScheduledCabsComponent }];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ScheduledCabsRoutingModule {}
