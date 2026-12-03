import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { MATRIMONY_CONTENT_ROUTES } from '../matrimony-routes';
import { accessGuard } from '../shared/guards/access-guard';
import { SharedModule } from '../shared/shared-module';
import { MatrimonyShell } from './matrimony-shell';

/**
 * Federated entry point loaded by Rider_Web (the native-federation host shell) via
 * `loadRemoteModule('railcab-matrimony', './MatrimonyRoutes').then(m => m.MatrimonyRemoteEntryModule)`
 * (Rider_Web/src/app/app-routing-module.ts, path 'matrimony'). The exposed key ('./MatrimonyRoutes')
 * and class name are what that call site names, so change them in both places or neither.
 *
 * Exposes only the portal's content routes under one parent: Rider_Web owns sign-in, the session and
 * the page chrome, so there is no login, sidebar or header here. Every path is relative, so the portal
 * works under whatever prefix the host mounts it at.
 */
const routes: Routes = [
  {
    path: '',
    component: MatrimonyShell,
    canActivateChild: [accessGuard],
    children: MATRIMONY_CONTENT_ROUTES,
  },
];

@NgModule({
  declarations: [MatrimonyShell],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class MatrimonyRemoteEntryModule {}
