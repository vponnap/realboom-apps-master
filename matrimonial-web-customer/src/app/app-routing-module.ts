import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { Login } from './auth/login/login';
import { ChangePassword } from './auth/change-password/change-password';
import { ALLOW_TEMPORARY_PASSWORD, authGuard } from './core/guards/auth.guard';
import { sessionGuard } from './core/guards/session.guard';
import { guestGuard } from './core/guards/guest.guard';
import { Layout } from './layout/layout';
import { Register } from './auth/register/register';
import { RegisterDone } from './auth/register/register-done';
import { RegisterVerify } from './auth/register/register-verify';

/**
 * Top-level routes. The login page is for visitors; everything else lives in the signed-in shell and needs a session
 * (authGuard re-checks on every in-app navigation, so a session cleared elsewhere cannot keep browsing).
 * Screen audit keys come from SCREEN_KEYS_BY_ROUTE (login, home) or each route's `data.screenKey`.
 */
const routes: Routes = [
  // The public opening page; a signed-in member is sent to their home page by guestGuard.
  {
    path: '',
    pathMatch: 'full',
    canActivate: [guestGuard],
    loadChildren: () => import('./features/landing/landing-module').then((m) => m.LandingModule),
  },
  { path: 'login', canActivate: [guestGuard], component: Login },
  // "Create account": the form, the email check with the choice of a password, and the last page. The last one has no guestGuard:
  // a member who just chose a password is already signed in when they arrive.
  { path: 'register', canActivate: [guestGuard], component: Register },
  { path: 'register/verify', canActivate: [guestGuard], component: RegisterVerify },
  { path: 'register/done', component: RegisterDone },
  // Public: the Terms and the Privacy Policy can be read before signing in (and are linked from the login page).
  { path: 'legal', loadChildren: () => import('./features/legal/legal-module').then((m) => m.LegalModule) },
  {
    path: '',
    component: Layout,
    // The shell needs a session; each page then runs authGuard, which holds a member with a temporary password at change-password.
    canActivate: [sessionGuard],
    canActivateChild: [authGuard],
    children: [
      // Inside the shell, so the member keeps the header and side menu while they replace a temporary password (or change their own).
      { path: 'change-password', component: ChangePassword, data: { [ALLOW_TEMPORARY_PASSWORD]: true } },
      { path: 'home', loadChildren: () => import('./features/home/home-module').then((m) => m.HomeModule) },
      { path: 'profile', loadChildren: () => import('./features/profile/profile-module').then((m) => m.ProfileModule) },
      { path: 'stories', loadChildren: () => import('./features/stories/stories-module').then((m) => m.StoriesModule) },
      { path: 'credits', loadChildren: () => import('./features/credits/credits-module').then((m) => m.CreditsModule) },
      // Declares its own `plans` and `payments` paths, so it is mounted without a prefix.
      { path: '', loadChildren: () => import('./features/store/store-module').then((m) => m.StoreModule) },
      { path: 'my-agent', loadChildren: () => import('./features/my-agent/my-agent-module').then((m) => m.MyAgentModule) },
      { path: 'help', loadChildren: () => import('./features/help/help-module').then((m) => m.HelpModule) },
      { path: 'settings', loadChildren: () => import('./features/settings/settings-module').then((m) => m.SettingsModule) },
      { path: 'notifications', loadChildren: () => import('./features/notifications/notifications-module').then((m) => m.NotificationsModule) },
      { path: 'messages', loadChildren: () => import('./features/messages/messages-module').then((m) => m.MessagesModule) },
      { path: 'interests', loadChildren: () => import('./features/interests/interests-module').then((m) => m.InterestsModule) },
      // Declares its own `favorites`, `viewers`, `blocked` and `referrals` paths, so it is mounted without a prefix.
      { path: '', loadChildren: () => import('./features/connections/connections-module').then((m) => m.ConnectionsModule) },
      // Declares its own `search` and `members/:id` paths, so it is mounted without a prefix.
      { path: '', loadChildren: () => import('./features/members/members-module').then((m) => m.MembersModule) },
    ],
  },
  { path: '**', redirectTo: 'home' },
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule],
})
export class AppRoutingModule {}
