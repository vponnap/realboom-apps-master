import { provideRouStaleBundleRecovery } from 'rou-shared-lib';
import {
  NgModule,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZoneChangeDetection,
} from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { BrowserAnimationsModule } from '@angular/platform-browser/animations';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';

import { AppRoutingModule } from './app-routing-module';
import { App } from './app';
// Layout/Header/Sidebar are declared in SharedModule now (see its own comment) so they can also
// be used by AdminRemoteEntryModule (the native-federation remote entry point) without an
// NG6007 "declared by more than one NgModule" compile error.
import { SharedModule } from './shared/shared-module';
import { authInterceptorFn } from './shared/interceptors/auth-interceptor';
import { TranslateModule } from '@ngx-translate/core';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';
import { DEFAULT_LANGUAGE, LanguageService } from './shared/services/language-service';

@NgModule({
  declarations: [
    App,
  ],
  imports: [
    BrowserModule,
    BrowserAnimationsModule,
    FormsModule,
    ReactiveFormsModule,
    AppRoutingModule,
    SharedModule,
    // i18n: root TranslateService + HTTP loader for src/assets/i18n/{lang}.json -- same config as
    // Rider_Web's AppModule. ngx-translate v17's TranslateHttpLoader takes no constructor args
    // (the old `useFactory: (http) => new TranslateHttpLoader(http, prefix)` form is gone) -- it's
    // configured via provideTranslateHttpLoader. useHttpBackend bypasses HTTP interceptors so
    // the auth interceptor never touches static translation file requests.
    // Standalone only: when federated, AdminRemoteEntryModule is loaded into Rider_Web's
    // injector and uses the host's TranslateService (this AppModule is never bootstrapped).
    TranslateModule.forRoot({
      loader: provideTranslateHttpLoader({
        prefix: './assets/i18n/',
        suffix: '.json',
        useHttpBackend: true,
      }),
      fallbackLang: DEFAULT_LANGUAGE,
    }),
  ],
  providers: [
    // A tab left open across a deployment asks for chunks the new build no longer has: reload once to get the new build.
    provideRouStaleBundleRecovery(),
    provideBrowserGlobalErrorListeners(),
    // Explicit: Angular 21 defaults to zoneless without it, even with zone.js in polyfills.
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideHttpClient(withInterceptors([authInterceptorFn])),
    // Activate the persisted UI language (localStorage 'app_language' -- same key as Rider_Web,
    // default 'en') and load its JSON before bootstrap completes, so nothing renders in English
    // first. init() never rejects.
    provideAppInitializer(() => inject(LanguageService).init()),
  ],
  bootstrap: [App],
})
export class AppModule {}
