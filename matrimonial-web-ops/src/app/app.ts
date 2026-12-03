import { Component, inject } from '@angular/core';
import { RouAppearanceService } from 'rou-shared-lib';

@Component({
  selector: 'app-root',
  templateUrl: './app.html',
  standalone: false,
  styleUrl: './app.scss',
})
export class App {
  constructor() {
    // Applies the look remembered in this browser (text size, compact spacing, high contrast, reduced motion) as soon as the app opens.
    // Inside Rider_Web the same <html> carries the user's saved choices, so nothing more is needed there.
    inject(RouAppearanceService);
  }
}
