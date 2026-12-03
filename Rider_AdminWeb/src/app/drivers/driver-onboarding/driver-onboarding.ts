import { ChangeDetectorRef, Component, DestroyRef, OnDestroy, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Observable, Subscription, of } from 'rxjs';
import { finalize, map } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { SessionOrganizationService } from '../../shared/services/session-organization.service';
import {
  DRIVER_ONBOARDING_FRANCHISE_CODE_PARAM,
  DRIVER_ONBOARDING_FRANCHISE_ID_PARAM,
  DRIVER_ONBOARDING_MODE_DATA,
  DRIVER_ONBOARDING_MODE_OWNER,
  DRIVER_ONBOARDING_MODE_STAFF,
  DRIVER_ONBOARDING_PRIVILEGES,
  FRANCHISE_OWNER_HOME_URL,
} from './driver-onboarding.constants';
import { franchiseCities, franchiseOwnerDriversUrl, franchisesInCity, optionLabel } from './driver-onboarding.helpers';
import { OnboardingFieldError, OnboardingFormService } from './onboarding-form.service';
import { OnboardingRuntimeService } from './onboarding-runtime.service';
import {
  ONBOARDING_DOCUMENT_ACCEPT,
  ONBOARDING_DOCUMENT_HINTS,
  ONBOARDING_DOCUMENT_MAX_BYTES,
  ONBOARDING_DOCUMENT_MAX_MB,
  ONBOARDING_DOCUMENT_TYPES,
  ONBOARDING_TYPE_DRIVER,
} from './onboarding-schema.constants';
import {
  DriverFranchiseCity,
  DriverFranchiseOption,
  DriverOnboardingMode,
  OnboardingAnswer,
  OnboardingSchema,
  OnboardingSchemaField,
  OnboardingSchemaStep,
  OnboardingSubmission,
} from './onboarding-schema.models';

/**
 * Admin-side driver onboarding. The steps and questions are not written here: the page renders the form published for
 * the DRIVER onboarding type (Onboarding Forms), saves the answers step by step, uploads the documents and submits
 * the application, exactly as the driver app does. Approval then happens in Onboarding Reviews.
 *
 * Route data `onboardingMode`: staff (drivers/onboard) see the session's organization and pick a city and
 * franchise, or company-run; a franchise owner (franchise-drivers/onboard?franchiseId=...) onboards into their own
 * franchise, shown preset. Public mode opens the draft they shared; its organization and franchise remain those stored
 * on the submission. Staff and owners use the session's organization; switching it is the header's job.
 */
@Component({
  selector: 'app-driver-onboarding',
  templateUrl: './driver-onboarding.html',
  styleUrl: './driver-onboarding.scss',
  standalone: false,
})
export class DriverOnboarding implements OnInit, OnDestroy {
  private readonly runtime = inject(OnboardingRuntimeService);
  private readonly forms = inject(OnboardingFormService);
  private readonly errors = inject(ApiErrorService);
  private readonly notify = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly organizations = inject(SessionOrganizationService);
  private readonly destroyRef = inject(DestroyRef);

  get privileges() { return DRIVER_ONBOARDING_PRIVILEGES; }
  readonly optionLabel = optionLabel;
  readonly documentAccept = ONBOARDING_DOCUMENT_ACCEPT;
  get documentHints() { return ONBOARDING_DOCUMENT_HINTS; }
  readonly documentMaxMb = ONBOARDING_DOCUMENT_MAX_MB;

  schema: OnboardingSchema | null = null;
  steps: OnboardingSchemaStep[] = [];
  form: FormGroup | null = null;
  /** Index of the open step; `steps.length` is the review step. */
  stepIndex = 0;
  loading = true;
  notConfigured = false;
  loadFailed = false;
  saving = false;
  submission: OnboardingSubmission | null = null;
  submitted: OnboardingSubmission | null = null;
  /** File name shown for each uploaded DOCUMENT field, by field key. */
  documentNames: Record<string, string> = {};
  uploading: Record<string, boolean> = {};
  documentErrors: Record<string, string> = {};

  mode: DriverOnboardingMode = DRIVER_ONBOARDING_MODE_STAFF;
  /** The session organization's name; null until known (the template then says "your current organization"). */
  organizationName: string | null = null;
  /** Owner mode: the franchise from the query string, and its code for display. */
  ownerFranchiseId: string | null = null;
  ownerFranchiseCode: string | null = null;
  /** Owner mode opened without a franchise id: nothing can be created. */
  missingFranchise = false;
  /** Staff mode: the organization's active driver franchises, their cities, and the choice (null franchise = company-run). */
  franchiseOptions: DriverFranchiseOption[] = [];
  cities: DriverFranchiseCity[] = [];
  franchisesLoading = false;
  franchisesFailed = false;
  selectedCityId: string | null = null;
  selectedFranchiseId: string | null = null;
  /** The session organization's code, when known before the form is read (it is then sent with the form request). */
  organizationCode: string | null = null;
  /** The city the loaded form was fitted to (null: none); a different chosen city reads the form again. */
  schemaCity: string | null = null;
  private schemaLoad?: Subscription;
  shareUrl = '';
  private publicCity: string | null = null;

  get isPublic(): boolean { return this.mode === 'public'; }

  get canShare(): boolean {
    return !this.isPublic && !this.submitted && !!(this.ownerFranchiseId || this.selectedFranchiseId)
      && this.access.can(this.isOwner ? this.privileges.franchiseCreate : this.privileges.submissionCreate);
  }

  /** Creates the authorized draft first: its server-side franchise cannot be changed through the shared URL. */
  shareWithDriver(): void {
    if (!this.canShare || this.saving) return;
    this.saving = true;
    this.ensureSubmission().pipe(
      finalize(() => { this.saving = false; this.cdr.detectChanges(); }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: (submission) => {
        const url = new URL('/driver-onboarding', window.location.origin);
        // Submission ids are bearer access handles; keep them out of server access logs and referrer URLs.
        const params = new URLSearchParams({ submissionId: submission.id });
        if (this.organizationCode) params.set('organizationCode', this.organizationCode);
        if (this.selectedCityName) params.set('city', this.selectedCityName);
        url.hash = params.toString();
        this.shareUrl = url.toString();
      },
      error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.saveFailed'),
    });
  }

  private loadSharedSubmission(): void {
    const params = new URLSearchParams(this.route.snapshot.fragment ?? '');
    const id = params.get('submissionId')?.trim();
    if (!id) { this.loading = false; this.loadFailed = true; return; }
    this.organizationCode = params.get('organizationCode');
    this.publicCity = params.get('city');
    this.runtime.getSubmission(ONBOARDING_TYPE_DRIVER, id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (submission) => {
        this.submission = submission;
        this.ownerFranchiseId = submission.franchiseId ?? null;
        if (!['IN_PROGRESS', 'NEEDS_CORRECTION', 'REJECTED', 'ACCOUNT_CREATION_FAILED'].includes(submission.status)) {
          this.submitted = submission;
          this.loading = false;
          this.cdr.detectChanges();
          return;
        }
        this.loadSchema();
      },
      error: () => { this.loading = false; this.loadFailed = true; this.cdr.detectChanges(); },
    });
  }

  ngOnInit(): void {
    const snapshot = this.route.snapshot;
    if (snapshot?.data?.[DRIVER_ONBOARDING_MODE_DATA] === 'public') {
      this.mode = 'public';
      this.loadSharedSubmission();
      return;
    }
    this.mode = snapshot?.data?.[DRIVER_ONBOARDING_MODE_DATA] === DRIVER_ONBOARDING_MODE_OWNER
      ? DRIVER_ONBOARDING_MODE_OWNER
      : DRIVER_ONBOARDING_MODE_STAFF;
    this.loadOrganization();
    if (this.isOwner) {
      this.ownerFranchiseId = snapshot?.queryParamMap?.get(DRIVER_ONBOARDING_FRANCHISE_ID_PARAM)?.trim() || null;
      this.ownerFranchiseCode = snapshot?.queryParamMap?.get(DRIVER_ONBOARDING_FRANCHISE_CODE_PARAM)?.trim() || null;
      if (!this.ownerFranchiseId) {
        this.missingFranchise = true;
        this.loading = false;
        this.notify.error(this.translate.instant('adminDrivers.onboardingForm.placement.missingFranchise'));
        return;
      }
    } else if (this.canPickFranchise) {
      this.loadFranchiseOptions();
    }
    this.loadSchema();
  }

  get isOwner(): boolean {
    return this.mode === DRIVER_ONBOARDING_MODE_OWNER;
  }

  /** Staff may choose a franchise only when they can both list the franchises and create a submission naming one. */
  get canPickFranchise(): boolean {
    return !this.isOwner
      && this.access.can(DRIVER_ONBOARDING_PRIVILEGES.franchiseList)
      && this.access.can(DRIVER_ONBOARDING_PRIVILEGES.submissionCreate);
  }

  /** The choice is fixed once the submission exists (it was created in that franchise) and always in owner mode. */
  get placementLocked(): boolean {
    return this.isOwner || !!this.submission;
  }

  get franchisesOfCity(): DriverFranchiseOption[] {
    return franchisesInCity(this.franchiseOptions, this.selectedCityId);
  }

  /** The chosen franchise, or null for company-run. */
  get selectedFranchise(): DriverFranchiseOption | null {
    return this.franchiseOptions.find((option) => option.franchiseId === this.selectedFranchiseId) ?? null;
  }

  /** What the owner's franchise is shown as: its code when the link carried one, else its id. */
  get ownerFranchiseLabel(): string {
    return this.ownerFranchiseCode || this.ownerFranchiseId || '';
  }

  onCityChange(cityId: string | null): void {
    if (this.placementLocked) return;
    this.selectedCityId = cityId || null;
    this.selectedFranchiseId = null;
    // The form is fitted to the city (e.g. its vehicle types): read it again for a different one, keeping the answers.
    if (this.selectedCityName !== this.schemaCity) this.loadSchema();
  }

  /** Name of the chosen city (the chosen franchise's city), or null when none is chosen. */
  get selectedCityName(): string | null {
    if (this.isPublic) return this.publicCity;
    return this.cities.find((city) => city.cityId === this.selectedCityId)?.cityName ?? null;
  }

  ngOnDestroy(): void {
    this.schemaLoad?.unsubscribe();
  }

  onFranchiseChange(franchiseId: string | null): void {
    if (this.placementLocked) return;
    this.selectedFranchiseId = franchisesInCity(this.franchiseOptions, this.selectedCityId).some((f) => f.franchiseId === franchiseId)
      ? franchiseId
      : null;
  }

  loadFranchiseOptions(): void {
    this.franchisesLoading = true;
    this.franchisesFailed = false;
    this.runtime
      .getDriverFranchiseOptions()
      .pipe(
        finalize(() => { this.franchisesLoading = false; this.cdr.detectChanges(); }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (options) => {
          this.franchiseOptions = options ?? [];
          this.cities = franchiseCities(this.franchiseOptions);
          const presetId = this.route.snapshot.queryParamMap?.get(DRIVER_ONBOARDING_FRANCHISE_ID_PARAM);
          const preset = this.franchiseOptions.find((f) => f.franchiseId === presetId);
          if (preset && !this.submission) {
            this.selectedCityId = preset.cityId;
            this.selectedFranchiseId = preset.franchiseId;
            if (this.selectedCityName !== this.schemaCity) this.loadSchema();
          }
        },
        error: () => { this.franchisesFailed = true; },
      });
  }

  private loadOrganization(): void {
    this.organizations
      .current()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((org) => {
        this.organizationName = org?.name || null;
        this.organizationCode = org?.code || null;
        this.cdr.detectChanges();
      });
  }

  get isReview(): boolean {
    return this.stepIndex >= this.steps.length;
  }

  get currentStep(): OnboardingSchemaStep | null {
    return this.steps[this.stepIndex] ?? null;
  }

  get anyUploading(): boolean {
    return Object.values(this.uploading).some(Boolean);
  }

  /**
   * Reads the published form, fitted to the session's organization (when its code is already known) and the chosen city.
   * Answers already typed are kept, except a choice the new form no longer offers.
   */
  loadSchema(): void {
    if (this.isPublic && !this.submission) { this.loadSharedSubmission(); return; }
    this.schemaLoad?.unsubscribe(); // a newer request wins (its finalize must not end the new load's spinner)
    this.loading = true;
    this.loadFailed = false;
    this.notConfigured = false;
    const city = this.selectedCityName;
    const previous = (this.form?.getRawValue() ?? (this.isPublic ? this.submission?.answers : undefined)) as Record<string, OnboardingAnswer> | undefined;
    this.schemaLoad = this.runtime
      .getActiveSchema(ONBOARDING_TYPE_DRIVER, { organizationCode: this.organizationCode, city })
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (schema) => {
          this.schema = schema;
          this.schemaCity = city;
          this.steps = (schema.definition?.steps ?? []).filter((step) => step.fields?.length);
          this.notConfigured = this.steps.length === 0;
          this.form = this.notConfigured ? null : this.forms.buildForm(this.steps);
          if (this.form && previous) this.form.patchValue(this.answersStillOffered(previous));
          if (this.isPublic && previous) {
            for (const field of this.steps.flatMap((step) => step.fields)) {
              if (field.type === 'DOCUMENT' && previous[field.key]) this.documentNames[field.key] = field.label;
            }
          }
          this.stepIndex = 0;
        },
        error: (err: unknown) => {
          // No published form is a setup gap, not an outage.
          this.notConfigured = this.errors.toError(err).status === 404;
          this.loadFailed = !this.notConfigured;
        },
      });
  }

  control(field: OnboardingSchemaField) {
    return this.form?.get(field.key) ?? null;
  }

  errorFor(field: OnboardingSchemaField): OnboardingFieldError | null {
    return this.forms.errorFor(field, this.control(field));
  }

  /** Saves this step's answers, then opens the next step (or the review). */
  next(): void {
    const step = this.currentStep;
    if (!step || !this.form || this.saving) return;
    if (!this.forms.validateStep(this.form, step)) return;
    this.saving = true;
    this.save()
      .pipe(finalize(() => { this.saving = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: () => { this.stepIndex += 1; },
        error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.saveFailed'),
      });
  }

  back(): void {
    if (this.stepIndex > 0) this.stepIndex -= 1;
  }

  goToStep(index: number): void {
    if (index < this.stepIndex) this.stepIndex = index;
  }

  /** Sends the answers and submits the application for review. */
  submit(): void {
    if (!this.form || this.saving || this.anyUploading) return;
    const firstInvalid = this.steps.findIndex((step) => !this.forms.validateStep(this.form!, step));
    if (firstInvalid >= 0) {
      this.stepIndex = firstInvalid;
      return;
    }
    this.saving = true;
    this.save()
      .pipe(
        map((submission) => submission.id),
        finalize(() => { this.saving = false; this.cdr.detectChanges(); }),
      )
      .subscribe({
        next: (id) => {
          this.saving = true;
          this.runtime
            .submit(ONBOARDING_TYPE_DRIVER, id)
            .pipe(finalize(() => { this.saving = false; this.cdr.detectChanges(); }))
            .subscribe({
              next: (done) => {
                this.submitted = done;
                this.notify.success(this.translate.instant('adminDrivers.onboardingForm.toast.submitted'));
              },
              error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.submitFailed'),
            });
        },
        error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.saveFailed'),
      });
  }

  /** Uploads the file chosen or dropped for a DOCUMENT field and keeps the returned document id as that field's answer. */
  onFilesPicked(field: OnboardingSchemaField, files: File[]): void {
    const file = files[0];
    if (!file) return;
    delete this.documentErrors[field.key];
    if (!ONBOARDING_DOCUMENT_TYPES.has(file.type)) {
      this.documentErrors[field.key] = this.translate.instant('adminDrivers.onboardingForm.document.unsupported');
      return;
    }
    if (file.size > ONBOARDING_DOCUMENT_MAX_BYTES) {
      this.documentErrors[field.key] = this.translate.instant('adminDrivers.onboardingForm.document.tooLarge', { size: ONBOARDING_DOCUMENT_MAX_MB });
      return;
    }
    this.uploading[field.key] = true;
    this.ensureSubmission()
      .pipe(finalize(() => { this.uploading[field.key] = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (submission) => {
          this.runtime.uploadDocument(ONBOARDING_TYPE_DRIVER, submission.id, field.key, file)
            .pipe(finalize(() => { this.uploading[field.key] = false; this.cdr.detectChanges(); }))
            .subscribe({
              next: (documentId) => {
                const control = this.control(field);
                control?.setValue(documentId);
                control?.markAsTouched();
                this.documentNames[field.key] = file.name;
                this.cdr.detectChanges();
              },
              error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.uploadFailed'),
            });
        },
        error: (err: unknown) => this.errors.notify(err, 'adminDrivers.onboardingForm.toast.uploadFailed'),
      });
  }

  /** What the review step lists for a step's field. */
  reviewValue(field: OnboardingSchemaField): string {
    return this.forms.displayValue(field, this.control(field)?.value as OnboardingAnswer | undefined, this.documentNames[field.key]);
  }

  startAnother(): void {
    if (this.isPublic) return;
    this.shareUrl = '';
    this.form = null;
    this.submission = null;
    this.submitted = null;
    this.documentNames = {};
    this.documentErrors = {};
    this.loadSchema();
  }

  /** Staff go back to the drivers list; a franchise owner goes back to their franchise's drivers in Rider_Web. */
  backToDrivers(): void {
    if (this.isOwner) {
      void this.router.navigateByUrl(this.ownerFranchiseId ? franchiseOwnerDriversUrl(this.ownerFranchiseId) : FRANCHISE_OWNER_HOME_URL);
      return;
    }
    void this.router.navigate(['..'], { relativeTo: this.route });
  }

  /** The earlier answers minus a SELECT value the reloaded form no longer offers (e.g. a vehicle type not run in that city). */
  private answersStillOffered(previous: Record<string, OnboardingAnswer>): Record<string, OnboardingAnswer> {
    const kept = { ...previous };
    for (const field of this.steps.flatMap((step) => step.fields)) {
      if (field.type === 'SELECT' && kept[field.key] != null && !(field.options ?? []).includes(String(kept[field.key]))) {
        delete kept[field.key];
      }
    }
    return kept;
  }

  private ensureSubmission(): Observable<OnboardingSubmission> {
    return this.submission ? of(this.submission) : this.createSubmission().pipe(map((created) => (this.submission = created)));
  }

  /**
   * Owner: into their own franchise. Staff with the admin create privilege: in the chosen franchise or company-run, in the
   * session's organization. Anyone else: today's public runtime call (company-run).
   */
  private createSubmission(): Observable<OnboardingSubmission> {
    if (this.isPublic) throw new Error('Open the onboarding link shared by your franchise.');
    if (this.isOwner && this.ownerFranchiseId) return this.runtime.createFranchiseDriverSubmission(this.ownerFranchiseId);
    if (this.access.can(DRIVER_ONBOARDING_PRIVILEGES.submissionCreate)) {
      return this.runtime.createAdminDriverSubmission(this.canPickFranchise ? this.selectedFranchiseId : null);
    }
    return this.runtime.createSubmission(ONBOARDING_TYPE_DRIVER);
  }

  private save(): Observable<OnboardingSubmission> {
    const form = this.form;
    if (!form) throw new Error('The onboarding form is not loaded');
    return new Observable<OnboardingSubmission>((subscriber) => {
      this.ensureSubmission().subscribe({
        next: (submission) => {
          this.runtime
            .patchAnswers(ONBOARDING_TYPE_DRIVER, submission.id, this.forms.toAnswers(form, this.steps))
            .subscribe({
              next: (saved) => { this.submission = saved; subscriber.next(saved); subscriber.complete(); },
              error: (err: unknown) => subscriber.error(err),
            });
        },
        error: (err: unknown) => subscriber.error(err),
      });
    });
  }
}
