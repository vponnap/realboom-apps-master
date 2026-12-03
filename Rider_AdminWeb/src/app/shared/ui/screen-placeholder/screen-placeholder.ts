import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { SCREEN_KEY_ROUTE_DATA } from '../../constants/screen-keys';

/**
 * PLACEHOLDER routed by every not-yet-built admin screen. Each screen agent replaces this component in its own
 * routing module with the real one; nothing else references it. Shows the route's screen key so the stub is
 * identifiable in the running app.
 */
@Component({
  selector: 'app-screen-placeholder',
  standalone: false,
  templateUrl: './screen-placeholder.html',
  styleUrl: './screen-placeholder.scss',
})
export class ScreenPlaceholder {
  readonly screenKey: string = String(inject(ActivatedRoute).snapshot.data[SCREEN_KEY_ROUTE_DATA] ?? '');
}
