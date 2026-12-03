import { Injectable, inject } from '@angular/core';
import { RouReferenceOptionsService } from 'rou-shared-lib';
import { Observable, combineLatest } from 'rxjs';
import { map } from 'rxjs/operators';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { LANDING_BROWSE_CATEGORIES, LANDING_BROWSE_ICONS, LANDING_BROWSE_LIMIT, LANDING_BROWSE_TITLE_KEYS, LandingBrowseCategory } from './landing.constants';
import { browseValues } from './landing.helpers';

/** One "Browse by" group of the opening page. */
export interface LandingBrowseGroup {
  category: LandingBrowseCategory;
  titleKey: string;
  icon: string;
  values: string[];
}

/**
 * What the public opening page reads before sign-in: whether visitors may create an account, and a few values of the
 * public reference lists for the "Browse by" groups. Both calls need no token; a failure leaves the page usable.
 */
@Injectable({ providedIn: 'root' })
export class LandingService {
  private readonly references = inject(RouReferenceOptionsService);
  private readonly registration = inject(SelfRegistrationConfigService);

  /** True when the deployment lets visitors sign up (false when the setting cannot be read). */
  registrationOffered$(): Observable<boolean> {
    return this.registration.features().pipe(map((features) => features.registrationEnabled));
  }

  /** The "Browse by" groups that have values; a list that is loading or failed is left out. */
  browseGroups$(): Observable<LandingBrowseGroup[]> {
    return combineLatest(LANDING_BROWSE_CATEGORIES.map((category) => this.references.list$(category))).pipe(
      map((lists) =>
        LANDING_BROWSE_CATEGORIES.map((category, index) => ({
          category,
          titleKey: LANDING_BROWSE_TITLE_KEYS[category],
          icon: LANDING_BROWSE_ICONS[category],
          values: browseValues(lists[index], LANDING_BROWSE_LIMIT),
        })).filter((group) => group.values.length > 0),
      ),
    );
  }
}
