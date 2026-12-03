import { NgModule, inject } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { WALLET_HOME_SCREEN_KEY } from '../core/constants/wallet-access.constants';
import { landingGuard } from '../core/guards/landing.guard';
import { portalGuard } from '../core/guards/portal.guard';
import { enterHostMode } from '../core/utils/wallet-host';
import { SharedModule } from '../shared/shared-module';
import { WalletI18nService } from './wallet-i18n.service';
import {
  WALLET_HOST_BASE,
  WALLET_HOST_DENIED_PATH,
  WALLET_HOST_LOGIN_PATH,
} from './wallet-remote.constants';

/**
 * Federated entry point loaded by Rider_Web via
 * `loadRemoteModule('railcab-wallet', './WalletRoutes').then(m => m.WalletRemoteEntryModule)`
 * (Rider_Web/src/app/app-routing-module.ts, path 'wallet'). The exposed key and class name are what that call site
 * names, so change them in both places or neither.
 *
 * Exposes only the screens: Rider_Web owns sign-in, the session, the sidebar and the header, so this portal's own
 * login, layout, idle timeout and language switch are not part of it. Paths are relative to the mount prefix.
 */
const routes: Routes = [
  { path: '', pathMatch: 'full', canActivate: [landingGuard], children: [] },
  { path: 'home', canActivate: [portalGuard], data: { screenKey: WALLET_HOME_SCREEN_KEY }, loadChildren: () => import('../home/home-module').then((m) => m.HomeModule) },
  { path: 'agent', loadChildren: () => import('../agent/agent-module').then((m) => m.AgentModule) },
  { path: 'admin', loadChildren: () => import('../admin/admin-module').then((m) => m.AdminModule) },
];

@NgModule({
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class WalletRemoteEntryModule {
  constructor() {
    // Before any screen or guard of the portal runs: links, sign-in and denial behave as a guest of Rider_Web.
    enterHostMode(WALLET_HOST_BASE, WALLET_HOST_LOGIN_PATH, WALLET_HOST_DENIED_PATH);
    void inject(WalletI18nService).start();
  }
}
