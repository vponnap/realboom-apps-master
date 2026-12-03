import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SessionRequired } from './session-required/session-required';
import { STANDALONE_NO_SESSION_ROUTE } from './shared/services/host-session.constants';

/**
 * Standalone (local development) routing only. The portal has no header or side navigation of its own:
 * Rider_Web provides that chrome. Standalone mounts the very same MatrimonyRemoteEntryModule that Rider_Web
 * loads, so what is developed here is what the host renders.
 */
const routes: Routes = [
  { path: STANDALONE_NO_SESSION_ROUTE.replace(/^\//, ''), component: SessionRequired },
  {
    path: '',
    loadChildren: () =>
      import('./remote-entry/matrimony-remote-entry-module').then((m) => m.MatrimonyRemoteEntryModule),
  },
];

@NgModule({
  imports: [RouterModule.forRoot(routes, { onSameUrlNavigation: 'reload' })],
  exports: [RouterModule],
})
export class AppRoutingModule {}
