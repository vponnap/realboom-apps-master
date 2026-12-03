import { NgModule } from '@angular/core';
import { CanDeactivateFn, RouterModule, Routes } from '@angular/router';
import { FareEngine } from './fare-engine';

/** Blocks leaving the route while the fare config or a draft polygon has unsaved edits. */
const fareEnginePendingChangesGuard: CanDeactivateFn<FareEngine> = (component) =>
  !component.hasPendingChanges() || component.confirmDiscardChanges();

const routes: Routes = [
  { path: '', component: FareEngine, canDeactivate: [fareEnginePendingChangesGuard] },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class FareEngineRoutingModule {}
