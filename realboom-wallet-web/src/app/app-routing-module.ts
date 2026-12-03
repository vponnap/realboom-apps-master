import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Login } from './auth/login/login';
import { APP_ROUTES, WALLET_HOME_SCREEN_KEY } from './core/constants/wallet-access.constants';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';
import { landingGuard } from './core/guards/landing.guard';
import { portalGuard } from './core/guards/portal.guard';
import { Layout } from './layout/layout';

/**
 * Top-level routes. '' never renders: landingGuard redirects to the user's area or the login page. The agent and
 * admin areas load lazily inside the signed-in shell; their parent routes carry no permission (each child screen
 * has permissionGuard + `data.permission`), so a user denied one screen can always land on their area.
 * The login screen's audit key ('auth.login') comes from SCREEN_KEYS_BY_ROUTE.
 */
const routes: Routes = [
  { path: '', pathMatch: 'full', canActivate: [landingGuard], children: [] },
  { path: APP_ROUTES.login, canActivate: [guestGuard], component: Login },
  {
    path: '',
    component: Layout,
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: [
      { path: APP_ROUTES.home, canActivate: [portalGuard], data: { screenKey: WALLET_HOME_SCREEN_KEY }, loadChildren: () => import('./home/home-module').then((m) => m.HomeModule) },
      { path: APP_ROUTES.agent, loadChildren: () => import('./agent/agent-module').then((m) => m.AgentModule) },
      { path: APP_ROUTES.admin, loadChildren: () => import('./admin/admin-module').then((m) => m.AdminModule) },
    ],
  },
  { path: '**', redirectTo: '' },
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule],
})
export class AppRoutingModule {}
