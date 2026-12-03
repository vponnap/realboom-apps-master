import { Component, inject } from '@angular/core';
import { RouAppearanceService } from 'rou-shared-lib';

/** Root of the local-development entry: just the routed remote. Not used inside Rider_Web. */
@Component({
  selector: 'app-root',
  template: '<router-outlet></router-outlet>',
  standalone: false,
})
export class App {
  constructor() {
    // Applies the look remembered in this browser (text size, compact spacing, high contrast, reduced motion) as soon as the app opens.
    // Inside Rider_Web the same <html> carries the user's saved choices, so nothing more is needed there.
    inject(RouAppearanceService);
  }
}
