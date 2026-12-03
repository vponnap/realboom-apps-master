import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../shared/shared-module';
import { WorkflowHistoryModule } from './history/workflow-history.module';
import { WorkflowShell } from './workflow-shell/workflow-shell';
import { WorkflowTasks } from './tasks/workflow-tasks';
import { CompleteTaskDialog } from './tasks/complete-task-dialog/complete-task-dialog';
import { AddCommentDialog } from './tasks/add-comment-dialog/add-comment-dialog';
import { ReassignDialog } from './tasks/reassign-dialog/reassign-dialog';
import { WorkflowReports } from './reports/workflow-reports';
import { WorkflowStart } from './start/workflow-start';
import { WorkflowInstanceView } from './instance/workflow-instance';
import { WorkflowDefinitions } from './definitions/workflow-definitions';
import { WorkflowDefinition } from './definitions/definition/workflow-definition';
import { BpmnGraphView } from './definitions/bpmn-graph-view/bpmn-graph-view';

const routes: Routes = [
  {
    path: '',
    component: WorkflowShell,
    children: [
      { path: '', redirectTo: 'tasks', pathMatch: 'full' },
      { path: 'tasks', component: WorkflowTasks },
      { path: 'start', component: WorkflowStart },
      { path: 'definitions', component: WorkflowDefinitions },
      { path: 'definitions/:key', component: WorkflowDefinition },
      { path: 'reports', component: WorkflowReports },
      { path: 'instances', component: WorkflowInstanceView },
      { path: 'instances/:id', component: WorkflowInstanceView },
    ],
  },
];

@NgModule({
  declarations: [WorkflowShell, WorkflowTasks, CompleteTaskDialog, AddCommentDialog, ReassignDialog, WorkflowReports, WorkflowStart, WorkflowInstanceView, WorkflowDefinitions, WorkflowDefinition, BpmnGraphView],
  imports: [SharedModule, WorkflowHistoryModule, RouterModule.forChild(routes)],
})
export class WorkflowModule {}
