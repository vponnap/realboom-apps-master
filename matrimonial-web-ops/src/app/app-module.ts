import { provideRouStaleBundleRecovery } from 'rou-shared-lib';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  NgModule,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZoneChangeDetection,
} from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { provideAnimations } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';

import { App } from './app';
import { AppRoutingModule } from './app-routing-module';
import { SessionRequired } from './session-required/session-required';
import { authInterceptorFn } from './shared/interceptors/auth-interceptor';
import { OpsI18nService } from './shared/services/ops-i18n-service';
import { SESSION_ENDED_ROUTE } from './shared/services/auth-service';
import { STANDALONE_NO_SESSION_ROUTE } from './shared/services/host-session.constants';
import { SharedModule } from './shared/shared-module';

@NgModule({
  declarations: [App, SessionRequired],
  // Standalone only: inside Rider_Web the host provides the root TranslateService and the language switch.
  imports: [BrowserModule, SharedModule, AppRoutingModule, TranslateModule.forRoot({ fallbackLang: 'en' })],
  providers: [
    // A tab left open across a deployment asks for chunks the new build no longer has: reload once to get the new build.
    provideRouStaleBundleRecovery(),
    provideBrowserGlobalErrorListeners(),
    // Angular 21 defaults new projects to zoneless; this app follows the
    // reference architecture's classic zone.js model instead (see main.ts),
    // so change detection must be explicitly opted into rather than assumed.
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideAnimations(),
    provideAppInitializer(() => inject(OpsI18nService).start()),
    // No host here, so no host login to send an expired session to.
    { provide: SESSION_ENDED_ROUTE, useValue: STANDALONE_NO_SESSION_ROUTE },
    provideHttpClient(withInterceptors([authInterceptorFn])),
  ],
  bootstrap: [App],
})
export class AppModule {}
