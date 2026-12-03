import { Component, DOCUMENT, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouAppearanceService } from 'rou-shared-lib';
import { TranslateService } from '@ngx-translate/core';
import { APP_TITLE_KEY } from './core/constants/branding.constants';
import { TOAST_DISMISS_KEY } from './core/constants/shared-texts.constants';
import { BrandingService } from './core/services/branding.service';

/** Root component: toast host + router outlet. Applies the deployment's branding to the tab title and favicon. */
@Component({
  selector: 'app-root',
  templateUrl: './app.html',
  standalone: false,
})
export class App {
  readonly toastDismissKey = TOAST_DISMISS_KEY;

  constructor() {
    // Applies the look remembered in this browser (text size, compact spacing, high contrast, reduced motion) as soon as the app opens.
    // Inside Rider_Web the same <html> carries the user's saved choices, so nothing more is needed there.
    inject(RouAppearanceService);
    // Created after the app initializers (branding + language) have resolved, so both are available here.
    const { branding } = inject(BrandingService);
    const doc = inject(DOCUMENT);
    inject(Title).setTitle(inject(TranslateService).instant(APP_TITLE_KEY, { appName: branding.appName }));
    const favicon = doc.querySelector<HTMLLinkElement>("link[rel~='icon']");
    if (favicon) favicon.href = branding.favicon;
  }
}
