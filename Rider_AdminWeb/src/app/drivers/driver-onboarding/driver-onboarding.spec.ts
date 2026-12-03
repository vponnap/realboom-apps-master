import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { SessionOrganization } from '../../shared/models/session-organization.models';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { SessionOrganizationService } from '../../shared/services/session-organization.service';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { DriverOnboarding } from './driver-onboarding';
import { OnboardingRuntimeService } from './onboarding-runtime.service';
import { DriverFranchiseOption, OnboardingSchema, OnboardingSchemaField, OnboardingSubmission } from './onboarding-schema.models';

const fields: OnboardingSchemaField[] = [
  { key: 'name', label: 'Name', type: 'TEXT', required: true },
  { key: 'licence', label: 'Licence', type: 'DOCUMENT', required: false },
];
const schema = (steps = [{ key: 's1', title: 'One', fields }, { key: 's2', title: 'Empty', fields: [] }]): OnboardingSchema =>
  partial<OnboardingSchema>({ id: 'sc', definition: { steps } });
const franchises: DriverFranchiseOption[] = [
  { franchiseId: 'f1', code: 'HYD-01', name: 'East', cityId: 'hyd', cityName: 'Hyderabad' },
  { franchiseId: 'f3', code: 'BLR-01', name: 'Central', cityId: 'blr', cityName: 'Bengaluru' },
];
const STAFF_PRIVILEGES = ['DRIVER_ONBOARDING_FRANCHISE_LIST', 'DRIVER_ONBOARDING_SUBMISSION_CREATE'];
const submission = (id = 'sub1'): OnboardingSubmission => partial<OnboardingSubmission>({ id, status: 'IN_PROGRESS' });

describe('DriverOnboarding', () => {
  const runtime = {
    getActiveSchema: vi.fn(), createSubmission: vi.fn(), patchAnswers: vi.fn(), uploadDocument: vi.fn(), submit: vi.fn(),
    getDriverFranchiseOptions: vi.fn(), createAdminDriverSubmission: vi.fn(), createFranchiseDriverSubmission: vi.fn(),
    getSubmission: vi.fn(),
  };
  const errors = { toError: vi.fn((e: unknown) => e as { status: number }), notify: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const router = { navigate: vi.fn(() => Promise.resolve(true)), navigateByUrl: vi.fn(() => Promise.resolve(true)) };
  const organizations = { current: vi.fn() };
  let access: PrivilegeStub;
  let route: { snapshot: { data: Record<string, unknown>; queryParamMap: ReturnType<typeof convertToParamMap>; fragment?: string } };

  beforeEach(async () => {
    runtime.getActiveSchema.mockReset().mockReturnValue(of(schema()));
    runtime.createSubmission.mockReset().mockReturnValue(of(submission()));
    runtime.patchAnswers.mockReset().mockReturnValue(of(submission()));
    runtime.uploadDocument.mockReset().mockReturnValue(of('doc9'));
    runtime.submit.mockReset().mockReturnValue(of(partial<OnboardingSubmission>({ id: 'sub1', status: 'SUBMITTED' })));
    errors.notify.mockClear();
    notify.success.mockClear();
    notify.error.mockClear();
    router.navigate.mockClear();
    router.navigateByUrl.mockClear();
    runtime.getDriverFranchiseOptions.mockReset().mockReturnValue(of(franchises));
    runtime.createAdminDriverSubmission.mockReset().mockReturnValue(of(submission('adm1')));
    runtime.createFranchiseDriverSubmission.mockReset().mockReturnValue(of(submission('own1')));
    organizations.current.mockReset().mockReturnValue(of(partial<SessionOrganization>({ tenantId: 't1', name: 'Acme Cabs' })));
    access = new PrivilegeStub([]);
    route = { snapshot: { data: {}, queryParamMap: convertToParamMap({}) } };
    await TestBed.configureTestingModule({
      declarations: [DriverOnboarding],
      imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), SharedUiModule, RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: OnboardingRuntimeService, useValue: runtime },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notify },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useFactory: () => route },
        { provide: RouPrivilegeAccessService, useFactory: () => access },
        { provide: SessionOrganizationService, useValue: organizations },
      ],
    }).compileComponents();
  });

  function create(): DriverOnboarding {
    const fixture = TestBed.createComponent(DriverOnboarding);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const picked = (file: File | null): File[] => (file ? [file] : []);

  it('shares an owner-authorized draft, with the access handle in the fragment', () => {
    access = new PrivilegeStub(['FRANCHISE_DRIVER_ONBOARDING_CREATE']);
    route.snapshot.data = { onboardingMode: 'owner' };
    route.snapshot.queryParamMap = convertToParamMap({ franchiseId: 'f1' });
    const page = create();
    page.shareWithDriver();
    expect(runtime.createFranchiseDriverSubmission).toHaveBeenCalledWith('f1');
    const link = new URL(page.shareUrl);
    expect(link.pathname).toBe('/driver-onboarding');
    expect(link.search).toBe('');
    expect(new URLSearchParams(link.hash.slice(1)).get('submissionId')).toBe('own1');
    page.shareWithDriver();
    expect(runtime.createFranchiseDriverSubmission).toHaveBeenCalledTimes(1);
  });

  it('opens a shared draft without consulting the session or allowing a new placement', () => {
    route.snapshot.data = { onboardingMode: 'public' };
    route.snapshot.fragment = 'submissionId=shared1&organizationCode=ACME';
    runtime.getSubmission.mockReturnValue(of({ ...submission('shared1'), franchiseId: 'f1', answers: {} }));
    const page = create();
    expect(runtime.getSubmission).toHaveBeenCalledWith('DRIVER', 'shared1');
    expect(organizations.current).not.toHaveBeenCalled();
    expect(page.ownerFranchiseId).toBe('f1');
    expect(page.canShare).toBe(false);
    expect(page.placementLocked).toBe(true);
    expect(runtime.createSubmission).not.toHaveBeenCalled();
  });

  it('does not open a new application for a missing or submitted shared link', () => {
    route.snapshot.data = { onboardingMode: 'public' };
    expect(create().loadFailed).toBe(true);
    route.snapshot.fragment = 'submissionId=shared1';
    runtime.getSubmission.mockReturnValue(of({ ...submission('shared1'), status: 'SUBMITTED' }));
    const page = create();
    expect(page.submitted?.status).toBe('SUBMITTED');
    expect(page.form).toBeNull();
    expect(runtime.createSubmission).not.toHaveBeenCalled();
  });

  it('loads the active schema, keeping only steps with fields', () => {
    const c = create();
    expect(runtime.getActiveSchema).toHaveBeenCalledWith('DRIVER', { organizationCode: null, city: null });
    expect(c.steps).toHaveLength(1);
    expect(c.form).not.toBeNull();
    expect(c.currentStep?.key).toBe('s1');
    expect(c.isReview).toBe(false);
    expect(c.loading).toBe(false);
    expect(c.control(fields[0])).not.toBeNull();
    expect(c.anyUploading).toBe(false);
  });

  it('treats 404 as not configured, other errors as a failure, and an empty form as not configured', () => {
    runtime.getActiveSchema.mockReturnValue(throwError(() => ({ status: 404 })));
    const c = create();
    expect(c.notConfigured).toBe(true);
    expect(c.loadFailed).toBe(false);
    runtime.getActiveSchema.mockReturnValue(throwError(() => ({ status: 500 })));
    c.loadSchema();
    expect(c.loadFailed).toBe(true);
    expect(c.notConfigured).toBe(false);
    runtime.getActiveSchema.mockReturnValue(of(schema([])));
    c.loadSchema();
    expect(c.notConfigured).toBe(true);
    expect(c.form).toBeNull();
    expect(c.currentStep).toBeNull();
    c.next();
    expect(runtime.patchAnswers).not.toHaveBeenCalled();
  });

  it('does not advance until the step is valid, then saves answers and moves on', () => {
    const c = create();
    c.next();
    expect(runtime.patchAnswers).not.toHaveBeenCalled();
    expect(c.errorFor(fields[0])?.key).toBe('adminDrivers.onboardingForm.errors.required');
    c.control(fields[0])?.setValue('Asha');
    c.next();
    expect(runtime.createSubmission).toHaveBeenCalledTimes(1);
    expect(runtime.patchAnswers).toHaveBeenCalledWith('DRIVER', 'sub1', { name: 'Asha' });
    expect(c.stepIndex).toBe(1);
    expect(c.isReview).toBe(true);
    expect(c.reviewValue(fields[0])).toBe('Asha');
    c.back();
    expect(c.stepIndex).toBe(0);
    c.back();
    expect(c.stepIndex).toBe(0);
    c.next();
    expect(runtime.createSubmission).toHaveBeenCalledTimes(1);
    c.goToStep(5);
    expect(c.stepIndex).toBe(1);
    c.goToStep(0);
    expect(c.stepIndex).toBe(0);
  });

  it('reports a save failure and stays on the step', () => {
    runtime.patchAnswers.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    c.control(fields[0])?.setValue('Asha');
    c.next();
    expect(errors.notify).toHaveBeenCalledWith(expect.anything(), 'adminDrivers.onboardingForm.toast.saveFailed');
    expect(c.stepIndex).toBe(0);
    expect(c.saving).toBe(false);
    runtime.createSubmission.mockReturnValue(throwError(() => new Error('x')));
    c.submission = null;
    c.next();
    expect(errors.notify).toHaveBeenCalledTimes(2);
  });

  it('submits: jumps to the first invalid step, otherwise saves and submits', () => {
    const c = create();
    c.stepIndex = 1;
    c.submit();
    expect(c.stepIndex).toBe(0);
    expect(runtime.submit).not.toHaveBeenCalled();
    c.control(fields[0])?.setValue('Asha');
    c.submit();
    expect(runtime.submit).toHaveBeenCalledWith('DRIVER', 'sub1');
    expect(c.submitted?.status).toBe('SUBMITTED');
    expect(notify.success).toHaveBeenCalled();
  });

  it('reports submit and save failures, and ignores submit while uploading or saving', () => {
    const c = create();
    c.control(fields[0])?.setValue('Asha');
    runtime.submit.mockReturnValue(throwError(() => new Error('x')));
    c.submit();
    expect(errors.notify).toHaveBeenLastCalledWith(expect.anything(), 'adminDrivers.onboardingForm.toast.submitFailed');
    runtime.patchAnswers.mockReturnValue(throwError(() => new Error('x')));
    c.submit();
    expect(errors.notify).toHaveBeenLastCalledWith(expect.anything(), 'adminDrivers.onboardingForm.toast.saveFailed');
    runtime.submit.mockClear();
    c.uploading['licence'] = true;
    expect(c.anyUploading).toBe(true);
    c.submit();
    expect(runtime.submit).not.toHaveBeenCalled();
  });

  it('uploads a valid document and stores its id; rejects bad type or size', () => {
    const c = create();
    c.onFilesPicked(fields[1], picked(null));
    expect(runtime.uploadDocument).not.toHaveBeenCalled();
    c.onFilesPicked(fields[1], picked(new File(['x'], 'a.exe', { type: 'application/x-msdownload' })));
    expect(c.documentErrors['licence']).toBe('adminDrivers.onboardingForm.document.unsupported');
    const big = new File(['x'], 'big.pdf', { type: 'application/pdf' });
    Object.defineProperty(big, 'size', { value: 11 * 1024 * 1024 });
    c.onFilesPicked(fields[1], picked(big));
    expect(c.documentErrors['licence']).toBe('adminDrivers.onboardingForm.document.tooLarge');
    c.onFilesPicked(fields[1], picked(new File(['x'], 'l.png', { type: 'image/png' })));
    expect(runtime.uploadDocument).toHaveBeenCalledWith('DRIVER', 'sub1', 'licence', expect.any(File));
    expect(c.control(fields[1])?.value).toBe('doc9');
    expect(c.documentNames['licence']).toBe('l.png');
    expect(c.documentErrors['licence']).toBeUndefined();
    expect(c.uploading['licence']).toBe(false);
    expect(c.reviewValue(fields[1])).toBe('l.png');
  });

  it('shows each document field as the shared drop area, and a dropped file is uploaded and shown as done', () => {
    const fixture = TestBed.createComponent(DriverOnboarding);
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    const zone = host.querySelector('.ob-doc rou-file-drop .rou-drop') as HTMLElement;
    expect(zone).not.toBeNull();
    expect(host.querySelector('.ob-doc .rou-drop__label')?.textContent).toContain('Licence');
    expect(host.querySelector('.ob-doc .rou-drop__hint')?.textContent).toContain('JPG, PNG, WebP, PDF');
    expect(host.querySelector('.ob-doc__done')).toBeNull();

    const event = new Event('drop', { cancelable: true });
    Object.defineProperty(event, 'dataTransfer', { value: { files: [new File(['x'], 'dl.pdf', { type: 'application/pdf' })] } });
    zone.dispatchEvent(event);
    fixture.detectChanges();

    expect(runtime.uploadDocument).toHaveBeenCalledWith('DRIVER', 'sub1', 'licence', expect.any(File));
    expect(host.querySelector('.ob-doc__done')?.textContent).toContain('dl.pdf');
  });

  it('reports upload failures from creating the submission or the upload itself', () => {
    const c = create();
    runtime.createSubmission.mockReturnValue(throwError(() => new Error('x')));
    c.onFilesPicked(fields[1], picked(new File(['x'], 'l.png', { type: 'image/png' })));
    expect(errors.notify).toHaveBeenLastCalledWith(expect.anything(), 'adminDrivers.onboardingForm.toast.uploadFailed');
    runtime.createSubmission.mockReturnValue(of(submission()));
    runtime.uploadDocument.mockReturnValue(throwError(() => new Error('x')));
    c.onFilesPicked(fields[1], picked(new File(['x'], 'l.png', { type: 'image/png' })));
    expect(errors.notify).toHaveBeenCalledTimes(2);
    expect(c.uploading['licence']).toBe(false);
  });

  it('starts another application and goes back to the drivers list', () => {
    const c = create();
    c.submission = submission();
    c.submitted = submission();
    c.documentNames = { a: 'b' };
    c.startAnother();
    expect(c.submission).toBeNull();
    expect(c.submitted).toBeNull();
    expect(c.documentNames).toEqual({});
    expect(runtime.getActiveSchema).toHaveBeenCalledTimes(2);
    c.backToDrivers();
    expect(router.navigate).toHaveBeenCalledWith(['..'], expect.anything());
  });

  describe('organization and franchise', () => {
    function render() {
      const fixture = TestBed.createComponent(DriverOnboarding);
      fixture.detectChanges();
      const host = fixture.nativeElement as HTMLElement;
      const text = (testId: string): string => host.querySelector(`[data-testid="${testId}"]`)?.textContent?.trim() ?? '';
      return { fixture, c: fixture.componentInstance, host, text };
    }

    function asOwner(params: Record<string, string>): void {
      route = { snapshot: { data: { onboardingMode: 'owner' }, queryParamMap: convertToParamMap(params) } };
    }

    it('shows the session organization read-only with the header hint, and the franchise picker for staff who may use it', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      const { c, host, text } = render();
      expect(c.isOwner).toBe(false);
      expect(text('ob-organization')).toBe('Acme Cabs');
      expect(host.textContent).toContain('adminDrivers.onboardingForm.placement.organizationHint');
      expect(runtime.getDriverFranchiseOptions).toHaveBeenCalledTimes(1);
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).not.toBeNull();
      expect(c.cities.map((city) => city.cityName)).toEqual(['Bengaluru', 'Hyderabad']);
      expect(c.selectedFranchiseId).toBeNull();
      expect(c.selectedFranchise).toBeNull();
    });

    it('creates company-run through the admin call by default', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      const { c } = render();
      c.control(fields[0])?.setValue('Asha');
      c.next();
      expect(runtime.createAdminDriverSubmission).toHaveBeenCalledWith(null);
      expect(runtime.createSubmission).not.toHaveBeenCalled();
      expect(runtime.patchAnswers).toHaveBeenCalledWith('DRIVER', 'adm1', { name: 'Asha' });
    });

    it('creates in the chosen franchise, then locks the choice and shows it', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      const { c, fixture, host, text } = render();
      c.onFranchiseChange('f1');
      expect(c.selectedFranchiseId).toBeNull(); // no city chosen yet
      c.onCityChange('hyd');
      expect(c.franchisesOfCity.map((f) => f.franchiseId)).toEqual(['f1']);
      c.onFranchiseChange('f3');
      expect(c.selectedFranchiseId).toBeNull(); // not a franchise of that city
      c.onFranchiseChange('f1');
      expect(c.selectedFranchise?.code).toBe('HYD-01');
      c.control(fields[0])?.setValue('Asha');
      c.next();
      expect(runtime.createAdminDriverSubmission).toHaveBeenCalledWith('f1');
      expect(c.placementLocked).toBe(true);
      c.onCityChange('blr');
      c.onFranchiseChange(null);
      expect(c.selectedFranchiseId).toBe('f1');
      fixture.detectChanges();
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).toBeNull();
      expect(text('ob-fixed-franchise')).toBe('East (HYD-01)');
    });

    it('reads the form again for the chosen city with the organization code, keeping answers the new form still offers', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      organizations.current.mockReturnValue(of({ tenantId: 't1', code: 'ACME', name: 'Acme Cabs' }));
      const vehicle: OnboardingSchemaField = { key: 'vehicle', label: 'Vehicle', type: 'SELECT', required: true, options: ['AUTO', 'BIKE'] };
      const withVehicle = (options: string[]) => schema([{ key: 's1', title: 'One', fields: [fields[0], { ...vehicle, options }] }]);
      runtime.getActiveSchema.mockReturnValue(of(withVehicle(['AUTO', 'BIKE'])));
      const { c } = render();
      expect(runtime.getActiveSchema).toHaveBeenLastCalledWith('DRIVER', { organizationCode: 'ACME', city: null });
      c.form?.patchValue({ name: 'Asha', vehicle: 'BIKE' });
      runtime.getActiveSchema.mockReturnValue(of(withVehicle(['AUTO'])));
      c.onCityChange('hyd');
      expect(runtime.getActiveSchema).toHaveBeenLastCalledWith('DRIVER', { organizationCode: 'ACME', city: 'Hyderabad' });
      expect(c.schemaCity).toBe('Hyderabad');
      expect(c.form?.get('name')?.value).toBe('Asha');
      expect(c.form?.get('vehicle')?.value).toBeNull(); // BIKE is not run in that city
      c.onFranchiseChange('f1');
      c.onCityChange('hyd');
      expect(runtime.getActiveSchema).toHaveBeenCalledTimes(2); // same city: no new request
      c.onCityChange('blr');
      expect(runtime.getActiveSchema).toHaveBeenLastCalledWith('DRIVER', { organizationCode: 'ACME', city: 'Bengaluru' });
      c.ngOnDestroy();
    });

    it('shows SELECT options by their label while keeping the code as the value', () => {
      const vehicle: OnboardingSchemaField = {
        key: 'vehicle', label: 'Vehicle', type: 'SELECT', required: true, options: ['AUTO', 'BIKE'], optionLabels: { AUTO: 'Auto rickshaw' },
      };
      runtime.getActiveSchema.mockReturnValue(of(schema([{ key: 's1', title: 'One', fields: [vehicle] }])));
      const { c, fixture } = render();
      const select = fixture.debugElement.query(By.css('rou-searchable-select')).componentInstance as { listed: readonly string[]; value: string };
      expect(select.listed).toEqual(['adminDrivers.onboardingForm.selectPlaceholder', 'Auto rickshaw', 'BIKE']);
      expect(c.optionLabel(vehicle, 'BIKE')).toBe('BIKE');
      c.control(vehicle)?.setValue('AUTO');
      fixture.detectChanges();
      expect(select.value).toBe('Auto rickshaw');
      expect(c.form?.getRawValue()).toEqual({ vehicle: 'AUTO' });
      expect(c.reviewValue(vehicle)).toBe('Auto rickshaw');
    });

    it('changing the city goes back to company-run', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      const { c } = render();
      c.onCityChange('hyd');
      c.onFranchiseChange('f1');
      c.onCityChange('');
      expect(c.selectedCityId).toBeNull();
      expect(c.selectedFranchiseId).toBeNull();
    });

    it('hides the picker without the list privilege and creates through the public call without the create privilege', () => {
      const { c, host, text } = render();
      expect(c.canPickFranchise).toBe(false);
      expect(runtime.getDriverFranchiseOptions).not.toHaveBeenCalled();
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).toBeNull();
      expect(text('ob-fixed-franchise')).toBe('adminDrivers.onboardingForm.placement.companyRun');
      c.control(fields[0])?.setValue('Asha');
      c.next();
      expect(runtime.createSubmission).toHaveBeenCalledWith('DRIVER');
      expect(runtime.createAdminDriverSubmission).not.toHaveBeenCalled();
    });

    it('with the create privilege but not the list one, creates company-run through the admin call', () => {
      access = new PrivilegeStub(['DRIVER_ONBOARDING_SUBMISSION_CREATE']);
      const { c, host } = render();
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).toBeNull();
      c.control(fields[0])?.setValue('Asha');
      c.next();
      expect(runtime.createAdminDriverSubmission).toHaveBeenCalledWith(null);
    });

    it('with the list privilege but not the create one, offers no picker (the public call is company-run only)', () => {
      access = new PrivilegeStub(['DRIVER_ONBOARDING_FRANCHISE_LIST']);
      const { c, host } = render();
      expect(c.canPickFranchise).toBe(false);
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).toBeNull();
    });

    it('reports franchises that could not be loaded and loads them again on retry', () => {
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      runtime.getDriverFranchiseOptions.mockReturnValue(throwError(() => new Error('down')));
      const { c, fixture, host } = render();
      expect(c.franchisesFailed).toBe(true);
      expect(c.franchisesLoading).toBe(false);
      expect(host.textContent).toContain('adminDrivers.onboardingForm.placement.franchisesFailed');
      runtime.getDriverFranchiseOptions.mockReturnValue(of([]));
      c.loadFranchiseOptions();
      fixture.detectChanges();
      expect(c.franchisesFailed).toBe(false);
      expect(host.textContent).toContain('adminDrivers.onboardingForm.placement.noFranchises');
    });

    it('says "your current organization" while the organization name is unknown', () => {
      organizations.current.mockReturnValue(of(null));
      const { text } = render();
      expect(text('ob-organization')).toBe('adminDrivers.onboardingForm.placement.organizationCurrent');
    });

    it('owner mode: shows the franchise preset, creates in it and goes back to the franchise drivers in Rider_Web', () => {
      asOwner({ franchiseId: 'f9', franchiseCode: 'VZG-07' });
      access = new PrivilegeStub(STAFF_PRIVILEGES);
      const { c, host, text } = render();
      expect(c.isOwner).toBe(true);
      expect(c.placementLocked).toBe(true);
      expect(runtime.getDriverFranchiseOptions).not.toHaveBeenCalled();
      expect(host.querySelector('[data-testid="ob-franchise-picker"]')).toBeNull();
      expect(text('ob-owner-franchise')).toBe('VZG-07');
      expect(text('ob-organization')).toBe('Acme Cabs');
      c.control(fields[0])?.setValue('Asha');
      c.next();
      expect(runtime.createFranchiseDriverSubmission).toHaveBeenCalledWith('f9');
      expect(runtime.createAdminDriverSubmission).not.toHaveBeenCalled();
      expect(runtime.createSubmission).not.toHaveBeenCalled();
      c.backToDrivers();
      expect(router.navigateByUrl).toHaveBeenCalledWith('/access-management/franchises/f9/drivers');
      expect(router.navigate).not.toHaveBeenCalled();
    });

    it('owner mode shows the franchise id when the link carries no code', () => {
      asOwner({ franchiseId: 'f9' });
      const { c } = render();
      expect(c.ownerFranchiseLabel).toBe('f9');
    });

    it('owner mode without a franchise id: says so, loads nothing, and goes back to the owner franchises', () => {
      asOwner({ franchiseCode: 'VZG-07' });
      const { c, host } = render();
      expect(c.missingFranchise).toBe(true);
      expect(c.loading).toBe(false);
      expect(c.form).toBeNull();
      expect(notify.error).toHaveBeenCalledWith('adminDrivers.onboardingForm.placement.missingFranchise');
      expect(runtime.getActiveSchema).not.toHaveBeenCalled();
      expect(host.querySelector('.ob-missing')).not.toBeNull();
      (host.querySelector('.ob-missing button') as HTMLButtonElement).click();
      expect(router.navigateByUrl).toHaveBeenCalledWith('/access-management/my-franchises');
    });
  });
});
