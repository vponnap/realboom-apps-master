import { ROU_DEFAULT_THEMES, RouThemeService, provideRouStaleBundleRecovery } from 'rou-shared-lib';
import {
  NgModule,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZoneChangeDetection,
} from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { BrowserModule } from '@angular/platform-browser';
import { BrowserAnimationsModule } from '@angular/platform-browser/animations';
import { NgIdleModule } from '@ng-idle/core';
import { TranslateModule } from '@ngx-translate/core';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';

import { App } from './app';
import { AppRoutingModule } from './app-routing-module';
import { AuthModule } from './auth/auth-module';
import { DEFAULT_LANGUAGE, I18N_PREFIX, I18N_SUFFIX } from './core/constants/language.constants';
import { CoreModule } from './core/core-module';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { BrandingService } from './core/services/branding.service';
import { IdleTimeoutService } from './core/services/idle-timeout.service';
import { LanguageService } from './core/services/language.service';
import { ScreenViewService } from './core/services/screen-view.service';
import { LayoutModule } from './layout/layout-module';

@NgModule({
  declarations: [App],
  imports: [
    BrowserModule,
    BrowserAnimationsModule,
    AppRoutingModule,
    CoreModule,
    AuthModule,
    LayoutModule,
    // Idle-session timeout (IdleTimeoutService): provides the @ng-idle watcher it drives.
    NgIdleModule.forRoot(),
    // i18n: src/assets/i18n/{lang}.json. useHttpBackend keeps the auth interceptor off translation file requests.
    TranslateModule.forRoot({
      loader: provideTranslateHttpLoader({ prefix: I18N_PREFIX, suffix: I18N_SUFFIX, useHttpBackend: true }),
      fallbackLang: DEFAULT_LANGUAGE,
    }),
  ],
  providers: [
    // A tab left open across a deployment asks for chunks the new build no longer has: reload once to get the new build.
    provideRouStaleBundleRecovery(),
    provideBrowserGlobalErrorListeners(),
    // rou-shared-lib's components are written for zone.js change detection.
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideHttpClient(withInterceptors([authInterceptor])),
    // First visit (no saved choice): the Pasupu Kumkuma theme, its dark version when the OS prefers dark; the header toggle flips between the two.
    { provide: ROU_DEFAULT_THEMES, useValue: { light: 'pasupu', dark: 'pasupu-dark' } },
    // RouThemeService (providedIn: 'root') only sets <html data-theme> once something injects it; the header does, but the
    // sign-in and register pages have none, so create it at startup to theme them too.
    provideAppInitializer(() => {
      inject(RouThemeService);
    }),
    // The persisted UI language's JSON is loaded before the first render (never rejects).
    provideAppInitializer(() => inject(LanguageService).init()),
    // Per-deployment branding (environment.configFile), read synchronously afterwards (never rejects).
    provideAppInitializer(() => inject(BrandingService).load()),
    // Warns, then signs out, a signed-in user who has been inactive.
    provideAppInitializer(() => {
      inject(IdleTimeoutService).start();
    }),
    // Reports opened screens to the audit trail (best effort; never blocks navigation).
    provideAppInitializer(() => {
      inject(ScreenViewService).start();
    }),
  ],
  bootstrap: [App],
})
export class AppModule {}
