import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouNotificationService } from 'rou-shared-lib';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { EngagementPolicyService } from '../../../core/services/engagement-policy.service';
import { engagementErrorKey } from '../../../core/utils/engagement.utils';
import {
  ABOUT_ME_MAX_LENGTH,
  BODY_TYPES,
  CONFIG_CATEGORY_BY_CONTROL,
  CREATED_BY,
  DIETS,
  FAMILY_TYPES,
  FAMILY_VALUES,
  GENDERS,
  GEO_PARENT_CONTROL,
  HEIGHT_RANGE_CM,
  LOCKED_PERSONAL_CONTROLS,
  MARITAL_STATUSES,
  PROFILE_PATHS,
  enumKey,
} from '../profile.constants';
import { ProfileFormValue, optionsUnder, toFormValue, toProfileInput } from '../profile.helpers';
import { ConfigCategory, GeoOptions, ProfileDetail } from '../profile.models';
import { ProfileService } from '../profile.service';

/** Create the member's profile, or change it when it exists. The managed lists (religion, education, ...) are suggestions only. */
@Component({
  selector: 'app-profile-edit',
  templateUrl: './profile-edit.html',
  styleUrl: './profile-edit.scss',
  standalone: false,
})
export class ProfileEdit implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(ProfileService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly engagement = inject(EngagementPolicyService);
  private readonly destroyRef = inject(DestroyRef);
  private geo: GeoOptions = { states: [], cities: [] };

  readonly overviewPath = PROFILE_PATHS.overview;
  readonly heightRange = HEIGHT_RANGE_CM;
  readonly aboutMax = ABOUT_ME_MAX_LENGTH;
  readonly enumKey = enumKey;
  readonly choices = {
    gender: GENDERS,
    maritalStatus: MARITAL_STATUSES,
    diet: DIETS,
    bodyType: BODY_TYPES,
    familyType: FAMILY_TYPES,
    familyValues: FAMILY_VALUES,
    createdBy: CREATED_BY,
  } as const;
  /** Today, as yyyy-MM-dd: the latest date of birth the date picker allows. */
  readonly today = new Date().toISOString().slice(0, 10);

  readonly form = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.maxLength(100)]],
    gender: ['', Validators.required],
    dateOfBirth: ['', Validators.required],
    maritalStatus: ['', Validators.required],
    heightCm: this.fb.control<number | null>(null, [Validators.min(HEIGHT_RANGE_CM.min), Validators.max(HEIGHT_RANGE_CM.max)]),
    community: [''],
    religion: [''],
    motherTongue: [''],
    education: [''],
    profession: [''],
    annualIncome: this.fb.control<RouAmount | null>(null),
    country: [''],
    state: [''],
    city: [''],
    aboutMe: ['', Validators.maxLength(ABOUT_ME_MAX_LENGTH)],
    diet: [''],
    gothram: [''],
    nakshatra: [''],
    bodyType: [''],
    familyType: [''],
    familyValues: [''],
    createdBy: ['SELF'],
  });

  /** Suggestion lists by form control (religion, community, ...), filled from the platform's managed values. */
  suggestions: Record<string, string[]> = {};
  existing: ProfileDetail | null = null;
  loading = true;
  saving = false;
  failed = false;
  errorKey: string | null = null;
  /** True when the agent has verified name, gender and date of birth, so the member cannot change them. */
  detailsLocked = false;

  ngOnInit(): void {
    const controls = Object.keys(CONFIG_CATEGORY_BY_CONTROL);
    forkJoin({
      profile: this.service.mine(),
      lists: forkJoin(controls.map((control) => this.service.options(CONFIG_CATEGORY_BY_CONTROL[control] as ConfigCategory))),
      geo: this.service.geoOptions(),
      policy: this.engagement.load(),
    })
      .pipe(finalize(() => this.done()))
      .subscribe({
        next: ({ profile, lists, geo, policy }) => {
          controls.forEach((control, i) => (this.suggestions[control] = lists[i]));
          this.geo = geo;
          this.existing = profile;
          if (profile) this.form.reset(toFormValue(profile));
          this.detailsLocked = !!profile && !policy.personalDetailsEditable;
          if (this.detailsLocked) {
            LOCKED_PERSONAL_CONTROLS.forEach((name) => this.form.controls[name].disable());
          }
          this.refreshGeoSuggestions();
          this.watchGeoParents();
        },
        error: () => (this.failed = true),
      });
  }

  /** Characters typed so far in the about-me box. */
  get aboutLength(): number {
    return this.form.controls.aboutMe.value.length;
  }

  get isEdit(): boolean {
    return this.existing !== null;
  }

  control(name: keyof ProfileFormValue) {
    return this.form.controls[name];
  }

  save(): void {
    if (this.saving) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const input = toProfileInput(this.form.getRawValue());
    this.saving = true;
    this.errorKey = null;
    (this.isEdit ? this.service.update(input) : this.service.create(input))
      .pipe(finalize(() => { this.saving = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.toast.success(this.translate.instant(this.isEdit ? 'customerApp.profile.saved' : 'customerApp.profile.created'));
          void this.router.navigateByUrl(this.overviewPath);
        },
        error: (error: unknown) => (this.errorKey = engagementErrorKey(error) ?? 'customerApp.profile.errors.save'),
      });
  }

  /** The states of the chosen country and the cities of the chosen state; the fields stay free text when nothing is listed. */
  private refreshGeoSuggestions(): void {
    this.suggestions['state'] = optionsUnder(this.geo.states, this.form.controls.country.value);
    this.suggestions['city'] = optionsUnder(this.geo.cities, this.form.controls.state.value);
  }

  /** Changing the country or state by hand clears the answer that followed it and refreshes the suggestions. */
  private watchGeoParents(): void {
    for (const [childName, parentName] of Object.entries(GEO_PARENT_CONTROL)) {
      this.form.controls[parentName as 'country' | 'state'].valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
        this.form.controls[childName as 'state' | 'city'].setValue('');
        this.refreshGeoSuggestions();
        this.cdr.markForCheck();
      });
    }
  }

  private done(): void {
    this.loading = false;
    this.cdr.markForCheck();
  }
}
