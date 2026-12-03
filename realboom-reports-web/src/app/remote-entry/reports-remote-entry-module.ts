import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../shared/shared.module';
import { ReportsShell } from './reports-shell';

/**
 * Federated entry point loaded by Rider_Web via
 * `loadRemoteModule('railcab-reports', './ReportsRoutes').then(m => m.ReportsRemoteEntryModule)`
 * (Rider_Web/src/app/app-routing-module.ts, path 'reports'). The exposed key and class name are what that call site
 * names, so change them in both places or neither.
 *
 * Exposes only the screens: Rider_Web owns sign-in, the session, privileges, sidebar, header, theme, language,
 * timezone, toasts and the idle timeout, so none of those exist here. Paths are relative to the mount prefix.
 */
const routes: Routes = [
  {
    path: '',
    component: ReportsShell,
    children: [
      {
        path: '',
        loadChildren: () => import('../reports-generic/reports-generic.module').then((m) => m.ReportsGenericModule),
      },
    ],
  },
];

@NgModule({
  declarations: [ReportsShell],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class ReportsRemoteEntryModule {}
