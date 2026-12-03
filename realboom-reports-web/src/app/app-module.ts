import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { NgModule, provideBrowserGlobalErrorListeners, provideZoneChangeDetection } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { provideAnimations } from '@angular/platform-browser/animations';
import { RouterModule, Routes } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { provideRouStaleBundleRecovery } from 'rou-shared-lib';
import { App } from './app';
import { devSessionInterceptor } from './dev-session.interceptor';
import { ReportsRemoteEntryModule } from './remote-entry/reports-remote-entry-module';

/**
 * Local-development entry only (`ng serve`). In production this app is a federated remote: Rider_Web loads
 * ReportsRemoteEntryModule through the federation manifest and provides the session, privileges, theme, language and
 * toasts. Standalone there is no login of its own: put a Rider access token in localStorage (`access_token`) and the
 * privileges in `user_privileges`, or load the remote into Rider_Web instead.
 */
const routes: Routes = [{ path: '', loadChildren: () => Promise.resolve(ReportsRemoteEntryModule) }];

@NgModule({
  declarations: [App],
  imports: [BrowserModule, RouterModule.forRoot(routes), TranslateModule.forRoot({ fallbackLang: 'en' })],
  providers: [
    provideRouStaleBundleRecovery(),
    provideBrowserGlobalErrorListeners(),
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideAnimations(),
    provideHttpClient(withInterceptors([devSessionInterceptor])),
  ],
  bootstrap: [App],
})
export class AppModule {}
