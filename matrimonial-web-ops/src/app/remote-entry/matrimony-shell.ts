import { Component, ViewEncapsulation, inject } from '@angular/core';

import { OPS_STYLE_SCOPE_CLASS } from '../shared/ops-style-scope.constants';
import { OpsI18nService } from '../shared/services/ops-i18n-service';

/**
 * What the matrimony portal renders inside Rider_Web's own Layout: no sidebar, no header (the host
 * provides the chrome), just the toast outlet the screens report through, the routed screen and the
 * scope class for the portal's design system. Its stylesheet carries that design system into the host
 * - unencapsulated on purpose, but scoped to the class so nothing leaks onto the host's own pages.
 */
@Component({
  selector: 'app-matrimony-shell',
  standalone: false,
  templateUrl: './matrimony-shell.html',
  styleUrl: './matrimony-shell.scss',
  encapsulation: ViewEncapsulation.None,
})
export class MatrimonyShell {
  readonly scopeClass = OPS_STYLE_SCOPE_CLASS;

  constructor() {
    // Adds the portal's translations to the host's translate service as soon as the portal opens.
    void inject(OpsI18nService).start();
  }
}
