import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormControl } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouNotificationService, RouReferenceBinder, RouReferenceList, RouReferenceOptionsService, rouAmountValue } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { DIETS, MARITAL_STATUSES, enumKey } from '../../profile/profile.constants';
import { PREFERENCE_PICKER_CATEGORY, PREFERENCE_PICKER_TARGET, SETTINGS_PATHS } from '../settings.constants';
import { PreferenceFormValue, addToList, toPreferenceForm, toPreferenceInput, toggleCode } from '../settings.helpers';
import { SettingsService } from '../settings.service';

/** The kind of partner the member is looking for; the suggestions and search lean on it. Every field is optional. */
@Component({
  selector: 'app-partner-preferences',
  templateUrl: './partner-preferences.html',
  styleUrl: './partner-preferences.scss',
  standalone: false,
})
export class PartnerPreferences implements OnInit {
  private readonly service = inject(SettingsService);
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  /** Which pick-from-the-list box reads which reference list (none waits for another: any state or city can be wanted). */
  private readonly references = new RouReferenceBinder(inject(RouReferenceOptionsService), PREFERENCE_PICKER_CATEGORY, {}, () => null);

  readonly backPath = SETTINGS_PATHS.account;
  readonly diets = DIETS;
  readonly maritalStatuses = MARITAL_STATUSES;
  readonly enumKey = enumKey;

  readonly form = this.fb.nonNullable.group({
    minAge: this.fb.control<number | null>(null),
    maxAge: this.fb.control<number | null>(null),
    minHeightCm: this.fb.control<number | null>(null),
    maxHeightCm: this.fb.control<number | null>(null),
    minAnnualIncome: this.fb.control<RouAmount | null>(null),
    maxAnnualIncome: this.fb.control<RouAmount | null>(null),
    communities: [''],
    locations: [''],
    education: [''],
    professions: [''],
    diets: this.fb.nonNullable.control<string[]>([]),
    maritalStatuses: this.fb.nonNullable.control<string[]>([]),
  });

  /** The pick-from-the-list boxes. Choosing a value adds it to the typed field and clears the box, ready for the next one. */
  readonly pickers: Readonly<Record<string, FormControl<string | null>>> = Object.fromEntries(
    Object.keys(PREFERENCE_PICKER_CATEGORY).map((key) => [key, new FormControl<string | null>(null)]),
  );

  constructor() {
    for (const [key, control] of Object.entries(this.pickers)) {
      control.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((value) => this.addPicked(key, value));
    }
  }

  loading = true;
  failed = false;
  saving = false;
  /** Shown when a minimum is higher than its maximum. */
  rangeError = false;

  ngOnInit(): void {
    this.service
      .partnerPreferences()
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (data) => this.form.reset(toPreferenceForm(data)),
        error: () => (this.failed = true),
      });
  }

  /** The reference list behind a pick-from-the-list box, with its loading / failed status. */
  listFor(key: string): Observable<RouReferenceList> {
    return this.references.list$(key);
  }

  retryList(key: string): void {
    this.references.retry(key);
  }

  /** Adds a picked value to the typed field the box belongs to, then empties the box. */
  private addPicked(key: string, value: string | null): void {
    if (!value) return;
    const target = this.form.controls[PREFERENCE_PICKER_TARGET[key]];
    target.setValue(addToList(target.value, value));
    target.markAsDirty();
    this.pickers[key].setValue(null, { emitEvent: false });
    this.cdr.markForCheck();
  }

  isChosen(control: 'diets' | 'maritalStatuses', code: string): boolean {
    return this.form.controls[control].value.includes(code);
  }

  choose(control: 'diets' | 'maritalStatuses', code: string, on: boolean): void {
    const field = this.form.controls[control];
    field.setValue(toggleCode(field.value, code, on));
  }

  save(): void {
    if (this.saving) return;
    const value = this.form.getRawValue() as PreferenceFormValue;
    this.rangeError = this.outOfOrder(value.minAge, value.maxAge) || this.outOfOrder(value.minHeightCm, value.maxHeightCm) || this.outOfOrder(rouAmountValue(value.minAnnualIncome), rouAmountValue(value.maxAnnualIncome));
    if (this.rangeError) return;
    this.saving = true;
    this.service
      .savePartnerPreferences(toPreferenceInput(value))
      .pipe(finalize(() => { this.saving = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.toast.success(this.translate.instant('customerApp.preferences.saved'));
          void this.router.navigateByUrl(this.backPath);
        },
        error: () => this.toast.error(this.translate.instant('customerApp.preferences.errors.save')),
      });
  }

  private outOfOrder(min: number | null, max: number | null): boolean {
    return min !== null && max !== null && min > max;
  }
}
