import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../shared/shared-module';
import { Workspace } from './workspace';

const routes: Routes = [{ path: '', component: Workspace }];

/** The operations workspace: notes, to-dos, team tasks and handover notes. */
@NgModule({
  declarations: [Workspace],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class WorkspaceModule {}
