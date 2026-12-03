import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Items } from './items';

const routes: Routes = [
  { path: '', component: Items },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ItemsRoutingModule {}
