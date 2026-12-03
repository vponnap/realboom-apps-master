import { Component, ViewEncapsulation, inject } from '@angular/core';
import { REPORTS_STYLE_SCOPE_CLASS } from './reports-remote.constants';
import { ReportsI18nService } from './reports-i18n.service';

/**
 * What the reports portal renders inside Rider_Web's own Layout: no sidebar, no header, no login (the host provides the
 * chrome and the session), just the scope class of the portal's styles and the routed screen. Its stylesheet is
 * unencapsulated on purpose but scoped to that class, so nothing leaks onto the host's own pages.
 */
@Component({
  selector: 'app-reports-shell',
  standalone: false,
  template: '<div [class]="scopeClass"><router-outlet></router-outlet></div>',
  styleUrl: './reports-shell.scss',
  encapsulation: ViewEncapsulation.None,
})
export class ReportsShell {
  readonly scopeClass = REPORTS_STYLE_SCOPE_CLASS;

  constructor() {
    // Adds the portal's translations to the host's translate service as soon as the portal opens.
    void inject(ReportsI18nService).start();
  }
}
