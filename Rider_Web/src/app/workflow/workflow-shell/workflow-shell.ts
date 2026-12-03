import { Component } from '@angular/core';

/** Page chrome for the Workflow screens: heading plus tabs between Tasks, Definitions, Instance and Reports. The Start process tab is hidden (its route, /workflow/start, still works). */
@Component({
  selector: 'app-workflow-shell',
  standalone: false,
  templateUrl: './workflow-shell.html',
  styleUrl: './workflow-shell.scss',
})
export class WorkflowShell {
  readonly tabs = [
    { path: '/workflow/tasks', labelKey: 'workflow.tabs.tasks', icon: 'bi-list-check' },
    { path: '/workflow/definitions', labelKey: 'workflow.tabs.definitions', icon: 'bi-diagram-3' },
    { path: '/workflow/instances', labelKey: 'workflow.tabs.instance', icon: 'bi-search' },
    { path: '/workflow/reports', labelKey: 'workflow.tabs.reports', icon: 'bi-bar-chart-line' },
  ];
}
