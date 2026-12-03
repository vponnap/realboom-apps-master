import { Component, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { BrandingService } from '../../core/services/branding.service';
import {
  LANDING_FEATURES,
  LANDING_HERO_POINTS,
  LANDING_HERO_ILLUSTRATION,
  LANDING_PATHS,
  LANDING_SECTIONS,
  LANDING_STEPS,
} from './landing.constants';
import { LandingBrowseGroup, LandingService } from './landing.service';

/**
 * The public opening page (the app's address before sign-in): what the service is, how it works, a few "Browse by"
 * groups from the public reference lists, and the way in. "Login" goes to the sign-in page, "Register free" to sign-up
 * (shown only when the deployment offers it). A signed-in member never sees this page: the route sends them home.
 */
@Component({
  selector: 'app-landing',
  templateUrl: './landing.html',
  styleUrl: './landing.scss',
  standalone: false,
})
export class Landing {
  private readonly landing = inject(LandingService);

  readonly branding = inject(BrandingService).branding;
  readonly paths = LANDING_PATHS;
  readonly sections = LANDING_SECTIONS;
  readonly steps = LANDING_STEPS;
  readonly features = LANDING_FEATURES;
  readonly heroPoints = LANDING_HERO_POINTS;
  readonly heroIllustration = LANDING_HERO_ILLUSTRATION;
  readonly year = new Date().getFullYear();

  readonly registrationOffered$: Observable<boolean> = this.landing.registrationOffered$();
  readonly browseGroups$: Observable<LandingBrowseGroup[]> = this.landing.browseGroups$();

  /** Where a "Browse by" value or a "Get started" button leads: sign-up when offered, otherwise sign-in. */
  joinPath(registrationOffered: boolean | null): string {
    return registrationOffered ? this.paths.register : this.paths.login;
  }

  /** Scrolls to a section without changing the URL (a plain "#id" link would fight the router's base href). */
  jump(event: Event, id: string): void {
    event.preventDefault();
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}
