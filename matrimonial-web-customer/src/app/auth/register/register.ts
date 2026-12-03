import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_FALLBACK_COUNTRY, RouReferenceBinder, RouReferenceList, RouReferenceOptionsService, rouReadSetting } from 'rou-shared-lib';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { EMPTY, Observable } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { BrandingService } from '../../core/services/branding.service';
import { DEFAULT_COUNTRY_CODE } from '../../core/constants/self-registration.constants';
import { GEO_PARENT_FIELD, REFERENCE_CATEGORY_BY_FIELD } from '../../core/constants/reference-lists.constants';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { ANSWER_KEYS, DATE_OF_BIRTH_FIELD_KEY, DEFAULT_MINIMUM_AGE_YEARS, PHONE_EXAMPLE, SELECT_ENUM_BY_FIELD, REGISTER_ERROR_FALLBACK_KEY, REGISTER_ERROR_KEYS, REGISTER_I18N, REGISTER_PATHS } from './register.constants';
import { answersFrom, birthDateBounds, buildForm, countryForCallingCode, errorCodeOf, errorTextOf, fieldsOf } from './register.helpers';
import { RegisterField } from './register.models';
import { RegisterService } from './register.service';

/** Where the form is in its life: reading the published form, ready, or not offered. */
type FormState = 'loading' | 'ready' | 'disabled' | 'failed';

/**
 * "Create account", step 1 of 2: the member's details, as the deployment's published sign-up form asks for them. The fields come from
 * the form definition (the platform's onboarding service), so a deployment can ask for more or less without a new release. Nothing
 * secret is asked here: the email is proved by a code on the next step and the password is chosen after the account exists.
 */
@Component({
  selector: 'app-register',
  templateUrl: './register.html',
  styleUrls: ['../login/login.scss', './register.scss'],
  standalone: false,
})
export class Register implements OnInit {
  private readonly register = inject(RegisterService);
  private readonly config = inject(SelfRegistrationConfigService);
  /** Which field reads which reference list, and which waits for another (state for country, city for state). */
  private readonly references = new RouReferenceBinder(
    inject(RouReferenceOptionsService),
    REFERENCE_CATEGORY_BY_FIELD,
    GEO_PARENT_FIELD,
    (key) => this.form.get(key)?.value,
  );
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly appPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (ISO alpha-2): a fixed value or one that follows the organization. */
  private get appPhoneCountry(): string {
    return rouReadSetting(this.appPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }

  readonly branding = inject(BrandingService).branding;
  readonly i18n = REGISTER_I18N;

  state: FormState = 'loading';
  fields: RegisterField[] = [];
  form: FormGroup = new FormGroup({});
  loading = false;
  /** The organization every sign-up of this deployment joins, when it fixes one. */
  private organizationCode: string | undefined;
  /** The calling code a number typed without one gets (a deployment setting). */
  countryCode = DEFAULT_COUNTRY_CODE;
  readonly phoneExample = PHONE_EXAMPLE;
  /** The country the phone picker starts on (ISO code), from the deployment's calling code. */
  countryIso = this.appPhoneCountry;
  readonly birthDateBounds = birthDateBounds(DEFAULT_MINIMUM_AGE_YEARS);
  readonly dateOfBirthKey = DATE_OF_BIRTH_FIELD_KEY;
  readonly minimumAgeYears = DEFAULT_MINIMUM_AGE_YEARS;
  /** Why the last attempt failed: the service's own message (API data, shown as is) or a translated fallback. */
  errorMessage: string | null = null;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    this.config
      .features()
      .pipe(
        switchMap((features) => {
          this.organizationCode = features.organizationCode ?? undefined;
          this.countryCode = features.defaultCountryCode ?? DEFAULT_COUNTRY_CODE;
          this.countryIso = countryForCallingCode(this.countryCode, this.appPhoneCountry);
          if (!features.registrationEnabled) {
            this.state = 'disabled';
            return EMPTY;
          }
          return this.register.schema();
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (schema) => {
          this.fields = fieldsOf(schema);
          this.form = buildForm(this.fields, this.countryCode);
          this.watchGeoParents();
          this.state = this.fields.some((field) => field.key === ANSWER_KEYS.email) ? 'ready' : 'failed';
          this.cdr.markForCheck();
        },
        error: () => {
          this.state = 'failed';
          this.cdr.markForCheck();
        },
        complete: () => this.cdr.markForCheck(),
      });
  }

  /** True when the field is drawn as a searchable drop-down over a reference list (religion, community, country, state, city, ...). */
  isReference(field: RegisterField): boolean {
    return field.type === 'TEXT' && this.references.has(field.key);
  }

  /** The list of a reference field: read once per session, under the chosen country or state for a state or city. */
  listFor(field: RegisterField): Observable<RouReferenceList> {
    return this.references.list$(field.key);
  }

  /** "Choose Country first." for a state or city whose parent is not chosen, otherwise null. */
  blockedHint(field: RegisterField): string | null {
    const parentKey = this.references.parentKey(field.key);
    if (!parentKey || this.references.parentValue(field.key)) return null;
    const label = this.fields.find((candidate) => candidate.key === parentKey)?.label ?? parentKey;
    return this.translate.instant('customerApp.shared.searchableSelect.chooseFirst', { label });
  }

  /** The retry action of a list that could not be read. */
  retryList(field: RegisterField): void {
    this.references.retry(field.key);
  }

  /** Changing the country or state by hand clears the answer that followed it. */
  private watchGeoParents(): void {
    for (const [childKey, parentKey] of Object.entries(GEO_PARENT_FIELD)) {
      const parent = this.form.get(parentKey);
      const child = this.form.get(childKey);
      if (!parent || !child) continue;
      parent.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
        child.setValue('');
        this.cdr.markForCheck();
      });
    }
  }

  /** True when the field was touched and breaks one of its rules. */
  showError(field: RegisterField): boolean {
    const control = this.form.get(field.key);
    return !!control && control.touched && control.invalid;
  }

  /** What a select option shows: the translated name of an enum code (Male, Never married, ...), else the option as the form sent it. */
  optionLabel(field: RegisterField, option: string): string {
    const enumName = SELECT_ENUM_BY_FIELD[field.key];
    if (!enumName) return option;
    const key = `customerApp.profile.enums.${enumName}.${option}`;
    const label = this.translate.instant(key);
    return label === key ? option : label;
  }

  /** The message under a field: its own (API data) when the form defines one for a pattern, otherwise a translated one. */
  errorFor(field: RegisterField): string {
    const control = this.form.get(field.key);
    if (control?.hasError('future')) return this.translate.instant(this.i18n.dateInFuture);
    if (control?.hasError('minAge')) return this.translate.instant(this.i18n.dateTooYoung, { years: control.getError('minAge') });
    if (control?.hasError('phone')) return this.translate.instant(this.i18n.phoneInvalid, { example: this.phoneExample, code: this.countryCode });
    if (control?.hasError('pattern') && field.patternErrorMessage) return field.patternErrorMessage;
    return this.translate.instant(control?.hasError('required') ? this.i18n.required : this.i18n.invalid);
  }

  submit(): void {
    if (this.loading) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const answers = answersFrom(this.fields, this.form.getRawValue(), this.countryCode);
    const email = String(answers[ANSWER_KEYS.email] ?? '');
    this.loading = true;
    this.errorMessage = null;
    const kept = this.register.current;
    const submission$ = kept ? this.register.saveAnswers(kept.submissionId, answers) : this.register.createSubmission(this.organizationCode).pipe(
      switchMap((created) => this.register.saveAnswers(created.id, answers)),
    );
    submission$
      .pipe(
        switchMap((saved) => {
          this.register.start({ submissionId: saved.id, email, answers });
          return this.register.sendEmailCode(email);
        }),
        finalize(() => {
          this.loading = false;
          this.cdr.markForCheck();
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => void this.router.navigateByUrl(REGISTER_PATHS.verify),
        error: (error: unknown) => (this.errorMessage = this.messageFor(error)),
      });
  }

  private messageFor(error: unknown): string {
    const code = errorCodeOf(error);
    if (code && REGISTER_ERROR_KEYS[code]) return this.translate.instant(REGISTER_ERROR_KEYS[code]);
    return errorTextOf(error) ?? this.translate.instant(REGISTER_ERROR_FALLBACK_KEY);
  }
}
