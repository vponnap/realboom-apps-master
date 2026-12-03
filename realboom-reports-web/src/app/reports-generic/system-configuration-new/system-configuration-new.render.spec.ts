import { Location } from '@angular/common';
import { ErrorHandler } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouApplicationsService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { applicationsLookupStub, testApplication } from '../../../testing/applications-lookup.stub';
import { fireAll, refresh, touchAll } from '../../../testing/render-harness';
import { APIPath } from '../../shared/api-enum';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { STORAGE_PROVIDERS } from './system-configuration-new.constants';
import { FailureConfig, SystemConfigurationNewComponent } from './system-configuration-new.component';

/** Only CLOUD is offered in the picker, but stored configurations may carry the other two, so the template renders them. */
const APPS = [testApplication('PAYMENTS_APP', 'Payments', 1), testApplication('MATRIMONY_APP', 'Matrimony', 2)];

const ALL_PROVIDERS = [STORAGE_PROVIDERS[0], { ...STORAGE_PROVIDERS[0], key: 'SFTP' }, { ...STORAGE_PROVIDERS[0], key: 'MOUNT' }];

describe('SystemConfigurationNewComponent template', { timeout: 120_000 }, () => {
  let fixture: ComponentFixture<SystemConfigurationNewComponent>;
  let c: SystemConfigurationNewComponent;
  let errors: unknown[] = [];
  let post: Record<'doPostPreToken' | 'doPostInqWithEncryption' | 'doPostAutoSaveWithEncryption' | 'doPostMongoTest' | 'doPost' | 'doPostGetAllWithSearch', ReturnType<typeof vi.fn>>;
  let lookup: ReturnType<typeof applicationsLookupStub>;
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let location: { back: ReturnType<typeof vi.fn> };

  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';
  const show = async (step: number): Promise<void> => {
    c.step = step;
    await refresh(fixture);
  };
  /** Types a value into every editable input and leaves it, so validators (pattern, min, max) run. */
  async function fill(value: string): Promise<void> {
    root().querySelectorAll<HTMLInputElement>('input').forEach((input) => {
      if (input.readOnly || input.type === 'checkbox' || input.type === 'file') return;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
    });
    await refresh(fixture);
  }
  /** Shows every validation message by emptying, then breaking, then overflowing the fields. */
  async function exercise(): Promise<number> {
    await fill('');
    await touchAll(fixture);
    await fill('@@ bad value @@');
    await touchAll(fixture);
    await fill('-5');
    await touchAll(fixture);
    await fill('99999999999');
    await touchAll(fixture);
    const skip = (el: { nativeElement: unknown }): boolean => {
      const node = el.nativeElement as HTMLElement;
      return node instanceof HTMLElement && (!!node.closest('rpt-stepper') || !!node.closest('.sc-footer'));
    };
    const { fired, own } = await fireAll(fixture, errors, 'system-configuration-new.component', skip);
    expect(own).toEqual([]);
    return fired;
  }

  async function setup(
    id: string | null = null,
    options: { apps?: ReturnType<typeof testApplication>[]; usedNames?: string[]; failing?: boolean } = {},
  ): Promise<void> {
    localStorage.clear();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: Object.values(REPORTS_PRIVILEGES) }));
    errors = [];
    post = {
      doPostPreToken: vi.fn(() => of({ success: true, responseObject: { aesKey: 'k', key_index: 'idx' }, message: 'ok' })),
      doPostInqWithEncryption: vi.fn(() => of({ success: false, message: 'none' })),
      doPostAutoSaveWithEncryption: vi.fn(() => of({ success: true, message: 'saved' })),
      doPostMongoTest: vi.fn(() => of({ success: true, message: 'ok', responseObject: { connectionActive: true, failures: [] } })),
      doPost: vi.fn(() => of({ success: true, message: 'ok', responseObject: { connectionActive: true } })),
      doPostGetAllWithSearch: vi.fn(() => of({ success: true, responseObject: { records: (options.usedNames ?? []).map((productName) => ({ productName })) } })),
    };
    lookup = applicationsLookupStub(options.apps ?? APPS, options.failing ?? false);
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RouApplicationsService, useValue: lookup },
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: Location, useValue: location },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
      ],
    });
    fixture = TestBed.createComponent(SystemConfigurationNewComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
  }

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
    TestBed.inject(AesAlgorithmService, undefined, { optional: true })?.clear();
    localStorage.clear();
  });

  it('starts on the system step, asks for the AES context and shows the sidebar', async () => {
    await setup();
    expect(post.doPostPreToken).toHaveBeenCalledTimes(1);
    expect(text()).toContain('reports.systemConfig.stepNav.application.title');
    expect(root().querySelectorAll('.rpt-step').length).toBeGreaterThan(3);
    expect(root().querySelector('app-loader')).toBeNull();
    c.isLoading = true;
    await refresh(fixture);
    expect(root().querySelector('app-loader')).toBeTruthy();
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('shows the required message of the application picker once it was touched', async () => {
    await setup();
    expect(root().querySelector('select#sc-modName')).toBeTruthy();
    expect(root().querySelector('input#sc-modName')).toBeNull();
    const select = root().querySelector<HTMLSelectElement>('select#sc-modName')!;
    select.dispatchEvent(new Event('blur'));
    await refresh(fixture);
    expect(text()).toContain('reports.systemConfig.application.required');
  });

  it('renders the MONGO database step with its certificate uploads and the failure table', async () => {
    await setup();
    c.config.databaseProvider = 'MONGO' as never;
    c.config.databaseConnectionVerified = false;
    await show(1);
    expect(text()).toContain('reports.systemConfig');
    c.config.databaseConnectionVerified = true;
    c.failures = [{ collection: 'c', field: 'f', reason: 'r' } satisfies FailureConfig];
    await show(1);
    expect(text()).toContain('r');
    c.config.collectionsFieldMetadataLoaded = true;
    c.config.databaseConfig.pemCertificate = { filePath: 'a.pem' } as never;
    c.config.databaseConfig.pemPrivateKey = { filePath: 'k.pem' } as never;
    c.config.databaseConfig.collectionFieldMetadata = { filePath: 'm.json' } as never;
    await show(1);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the DREMIO database step', async () => {
    await setup();
    c.config.databaseProvider = 'DREMIO' as never;
    c.config.databaseConfig.dremioDatabaseUri = 'http://dremio';
    c.config.databaseConfig.collectionFieldMetadata = { filePath: 'm.xlsx' } as never;
    await show(1);
    expect(text()).toContain('reports.systemConfig');
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the storage step for every selected provider', async () => {
    await setup();
    await show(2);
    expect(text()).toContain('reports.systemConfig');
    c.selectedFileStorageProviders = [...ALL_PROVIDERS];
    c.config.storageProvider = ['CLOUD', 'SFTP', 'MOUNT'] as never;
    c.config.cloudConnectionVerified = false;
    c.config.sftpConnectionVerified = false;
    await show(2);
    expect(c.selectedFileStorageProviders.length).toBe(3);
    expect(root().querySelector('.selected-providers-box')).toBeTruthy();
    expect(await exercise()).toBeGreaterThan(0);
    c.config.cloudConnectionVerified = true;
    c.config.sftpConnectionVerified = true;
    await show(2);
  });

  it('renders the report step for XLSX, PDF and merchant scope', async () => {
    await setup();
    c.selectedReportFormat = [];
    c.isReportType = true;
    await show(3);
    expect(text()).toContain('reports.systemConfig');
    c.selectedReportFormat = ['XLSX', 'PDF'];
    c.config.reportScope = 'MERCHANT';
    c.config.merchantConfigEndpoint = 'http://m';
    c.config.authToken = 't';
    await show(3);
    expect(root().querySelectorAll('input').length).toBeGreaterThan(4);
    expect(await exercise()).toBeGreaterThan(0);
    c.config.reportScope = 'BOTH';
    await show(3);
  });

  it('renders the review step with every selected provider', async () => {
    await setup();
    c.selectedFileStorageProviders = [...ALL_PROVIDERS];
    c.config.databaseProvider = 'MONGO' as never;
    c.selectedReportFormat = ['XLSX', 'PDF'];
    await show(4);
    expect(root().querySelector('.reviewprovider-cloudcard')).toBeTruthy();
    expect(root().querySelector('.reviewprovider-localcard')).toBeTruthy();
    expect(root().querySelector('.reviewprovider-sftpcard')).toBeTruthy();
    expect(text()).toContain('reports.systemConfig');
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('walks the sidebar and footer buttons', async () => {
    await setup();
    const buttons = () => Array.from(root().querySelectorAll<HTMLButtonElement>('.sc-footer button'));
    expect(buttons().length).toBeGreaterThan(1);
    buttons()[0].click();
    expect(location.back).toHaveBeenCalled();
    root().querySelectorAll<HTMLElement>('.rpt-step')[2].click();
    expect(c.step).toBe(0);
    [0, 1, 2, 3].forEach((n) => c.markStepCompleted(n));
    await refresh(fixture);
    root().querySelectorAll<HTMLElement>('.rpt-step')[2].click();
    expect(c.step).toBe(2);
    await refresh(fixture);
    const prev = buttons()[1];
    prev?.click();
    expect(c.step).toBe(1);
    c.step = 4;
    await refresh(fixture);
    const save = buttons().find((b) => b.textContent?.includes('reviewAndSubmit'));
    expect(save).toBeTruthy();
  });

  describe('step rail, footer and summary', () => {
    const steps = (): HTMLElement[] => Array.from(root().querySelectorAll<HTMLElement>('.rpt-step'));
    const next = (): HTMLButtonElement => root().querySelector<HTMLButtonElement>('.sc-btn-next')!;
    const reason = (): string => (root().querySelector('#sc-next-reason')?.textContent ?? '').trim();
    async function pick(id: string, code: string): Promise<void> {
      const select = root().querySelector<HTMLSelectElement>(`#${id}`)!;
      select.value = code;
      select.dispatchEvent(new Event('change'));
      select.dispatchEvent(new Event('blur'));
      await refresh(fixture);
    }
    async function type(id: string, value: string): Promise<void> {
      const input = root().querySelector<HTMLInputElement>(`#${id}`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
      await refresh(fixture);
    }

    it('renders the step rail and the compact bar, the card shows the step title and description', async () => {
      await setup();
      expect(root().querySelector('rpt-stepper nav ol.rpt-list')).toBeTruthy();
      expect(root().querySelector('rpt-stepper .rpt-compact select.rpt-jump')).toBeTruthy();
      expect(steps().length).toBe(5);
      expect(steps()[0].getAttribute('aria-current')).toBe('step');
      expect(steps().slice(1).every((s) => s.getAttribute('aria-disabled') === 'true')).toBe(true);
      expect(root().querySelector('.sc-step-title')!.textContent).toContain('reports.systemConfig.stepNav.application.title');
      expect(root().querySelector('.sc-step-desc')!.textContent).toContain('reports.systemConfig.stepNav.application.description');
      expect(root().querySelector('.rpt-status')!.textContent).toContain('reports.systemConfig.autosave.title');
      expect(root().querySelector('.sc-hint#sc-asKey-hint')!.textContent).toContain('reports.systemConfig.hints.aesKey');
      expect(root().querySelector('#sc-asKey')!.getAttribute('placeholder')).toBe('reports.systemConfig.placeholders.aesKey');
      expect(root().querySelector('#sc-des')!.getAttribute('placeholder')).toBe('reports.systemConfig.placeholders.description');
      // grid placement: the AES key takes two cells (room for its hint), the description a full row
      expect(root().querySelector('#sc-asKey')!.closest('.sc-field')!.classList.contains('sc-wide')).toBe(true);
      expect(root().querySelector('#sc-des')!.closest('.sc-field')!.classList.contains('sc-span-2')).toBe(true);
      expect(root().querySelector('.sc-footer #sc-next-reason')).toBeTruthy();
    });

    it('hides Previous on the first step and shows it from the second step on', async () => {
      await setup();
      expect(root().querySelector('.sc-btn-prev')).toBeNull();
      await show(1);
      expect(root().querySelector('.sc-btn-prev')).toBeTruthy();
    });

    it('explains why Next is disabled, and unlocks the next step once the fields are valid', async () => {
      await setup();
      const translate = TestBed.inject(TranslateService);
      translate.setTranslation('en', {
        reports: {
          systemConfig: {
            fields: { productName: 'Application Name', description: 'Description' },
            nextBlocked: { fillIn: 'Fill in: {{fields}}', fix: 'Check the format of: {{fields}}', listSeparator: ', ' },
          },
        },
      });
      translate.use('en');
      await refresh(fixture);
      expect(next().disabled).toBe(true);
      expect(next().getAttribute('aria-describedby')).toBe('sc-next-reason');
      expect(reason()).toMatch(/^Fill in: (Application Name, Description|Description, Application Name)$/);

      await type('sc-des', 'Reports of the payments app');
      expect(reason()).toBe('Fill in: Application Name');

      await pick('sc-modName', 'PAYMENTS_APP');
      expect(next().disabled).toBe(false);
      expect(reason()).toBe('');

      next().click();
      await refresh(fixture);
      expect(c.step).toBe(1);
      expect(steps()[0].closest('li')!.classList.contains('is-done')).toBe(true);
      expect(steps()[1].getAttribute('aria-current')).toBe('step');
      expect(steps()[2].getAttribute('aria-disabled')).toBe('true');
      await vi.waitFor(() => expect(c.lastSavedAt).not.toBeNull());
      await refresh(fixture);
      expect(root().querySelector('.rpt-status')!.textContent).toContain('reports.systemConfig.stepNav.savedAt');

      steps()[0].click();
      await refresh(fixture);
      expect(c.step).toBe(0);
    });

    it('shows a grouped summary that never shows secrets in clear, with an Edit link per step', async () => {
      await setup();
      const secrets = {
        aes: 'clear-aes-key',
        uri: 'mongodb://user:pw@host/db',
        keystore: 'Passw0rdOk',
        access: 'AKIAIOSFODNN7EXAMPLE',
        secret: 'wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY',
        sftp: 'sftp-pass',
        token: 'merchant-token',
      };
      c.config.productName = 'Payments';
      c.config.aesKey = secrets.aes;
      c.config.databaseProvider = 'MONGO' as never;
      c.config.databaseConfig.databaseUri = secrets.uri;
      c.config.databaseConfig.keyStorePassword = secrets.keystore;
      c.config.databaseConfig.pemCertificate = { fileName: 'server.pem' } as never;
      c.selectedFileStorageProviders = [...ALL_PROVIDERS];
      Object.assign(c.cloud, { accessKeyId: secrets.access, secretKey: secrets.secret, bucketName: 'bucket-a' });
      Object.assign(c.sftp, { sftpPassword: secrets.sftp, sftpHost: 'sftp.example.com' });
      c.config.reportScope = 'MERCHANT';
      c.config.authToken = secrets.token;
      c.selectedReportFormat = ['PDF'];
      await show(4);
      for (const value of Object.values(secrets)) {
        expect(text()).not.toContain(value);
      }
      expect(root().querySelectorAll('.sc-secret').length).toBe(7);
      expect(text()).toContain('•');
      expect(text()).toContain('Payments');
      expect(text()).toContain('server.pem');
      expect(text()).toContain('bucket-a');
      expect(text()).toContain('sftp.example.com');
      expect(root().querySelectorAll('.sc-summary dl.sc-dl').length).toBeGreaterThanOrEqual(4);

      const edits = (): HTMLButtonElement[] => Array.from(root().querySelectorAll<HTMLButtonElement>('.sc-summary .edit-btn'));
      expect(edits().length).toBe(4);
      expect(edits()[1].getAttribute('aria-label')).toContain('reports.systemConfig.review.editSection');
      [0, 1, 2, 3].forEach((n) => c.markStepCompleted(n));
      await refresh(fixture);
      edits()[2].click();
      expect(c.step).toBe(2);

      c.config.databaseProvider = 'DREMIO' as never;
      c.config.databaseConfig.dremioDatabaseUri = 'http://dremio-secret-host';
      c.config.databaseConfig.password = 'dremio-pass';
      await show(4);
      expect(text()).not.toContain('dremio-pass');
      expect(text()).not.toContain('dremio-secret-host');
    });

    it('lets the storage and format cards be picked from the keyboard', async () => {
      await setup();
      await show(2);
      const card = root().querySelector<HTMLElement>('.provider-card')!;
      expect(card.getAttribute('role')).toBe('checkbox');
      expect(card.getAttribute('aria-checked')).toBe('false');
      card.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
      await refresh(fixture);
      expect(c.isSelected('CLOUD')).toBe(true);
      expect(root().querySelector('.provider-card')!.getAttribute('aria-checked')).toBe('true');
      await show(3);
      root().querySelectorAll<HTMLElement>('.report-format-card')[0].dispatchEvent(new KeyboardEvent('keydown', { key: ' ' }));
      await refresh(fixture);
      expect(c.selectedReportFormat).toContain('XLSX');
      expect(root().querySelectorAll('.report-format-card')[0].getAttribute('aria-checked')).toBe('true');
    });
  });

  it('hides the next button without the save privilege', async () => {
    localStorage.clear();
    await setup();
    localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['OTHER'] }));
    fixture.destroy();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: RouApplicationsService, useValue: applicationsLookupStub(APPS) },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: Location, useValue: location },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({}) } } },
      ],
    });
    fixture = TestBed.createComponent(SystemConfigurationNewComponent);
    fixture.detectChanges(false);
    await fixture.whenStable();
    await refresh(fixture);
    expect(root().querySelectorAll('.sc-footer .btn-primary').length).toBe(0);
  });

  describe('application picker (step 1)', () => {
    const select = () => root().querySelector<HTMLSelectElement>('select#sc-modName');
    const optionLabels = () => Array.from(select()!.options).map((o) => o.textContent!.trim());
    const next = (): HTMLButtonElement => root().querySelector<HTMLButtonElement>('.sc-btn-next')!;
    const type = async (id: string, value: string): Promise<void> => {
      const input = root().querySelector<HTMLInputElement>(`#${id}`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
      input.dispatchEvent(new Event('blur'));
      await refresh(fixture);
    };
    const choose = async (code: string): Promise<void> => {
      select()!.value = code;
      select()!.dispatchEvent(new Event('change'));
      await refresh(fixture);
    };

    it('offers the applications of the organization as "Name (CODE)" and stores the picked code as productName', async () => {
      await setup();
      expect(optionLabels()).toEqual(expect.arrayContaining(['Payments (PAYMENTS_APP)', 'Matrimony (MATRIMONY_APP)']));
      expect(post.doPostGetAllWithSearch).toHaveBeenCalledWith(APIPath.SYSTEM_CONFIGURATION_GETALL, 0, 50, {});
      await choose('MATRIMONY_APP');
      expect(c.config.productName).toBe('MATRIMONY_APP');
      expect(root().querySelector('.sc-application-link')).toBeNull();
    });

    it('does not offer an application that already has a system configuration', async () => {
      await setup(null, { usedNames: ['PAYMENTS_APP'] });
      const labels = optionLabels();
      expect(labels).toContain('Matrimony (MATRIMONY_APP)');
      expect(labels).not.toContain('Payments (PAYMENTS_APP)');
    });

    it('shows the empty state with a link to Access management when nothing is left to configure', async () => {
      await setup(null, { usedNames: ['PAYMENTS_APP', 'MATRIMONY_APP'] });
      expect(c.noApplicationAvailable).toBe(true);
      expect(text()).toContain('reports.systemConfig.application.emptyBefore');
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
      root().querySelector<HTMLAnchorElement>('.sc-application-link')!.click();
      expect(navigate).toHaveBeenCalledWith('/access-management/applications');
      expect(next().disabled).toBe(true);
    });

    it('shows the empty state when the organization has no application at all', async () => {
      await setup(null, { apps: [] });
      expect(c.noApplicationAvailable).toBe(true);
      expect(text()).toContain('reports.systemConfig.application.emptyLink');
    });

    it('shows an error with a retry that reloads the lookup', async () => {
      await setup(null, { failing: true });
      expect(c.appStatus).toBe('error');
      expect(text()).toContain('reports.systemConfig.application.error');
      lookup.refresh.mockClear();
      root().querySelector<HTMLButtonElement>('.invalid-feedback button')!.click();
      expect(lookup.refresh).toHaveBeenCalledTimes(1);
    });

    it('keeps "Next" blocked until an application is picked, like the old required input', async () => {
      await setup();
      await type('sc-des', 'Reports');
      expect(next().disabled).toBe(true);
      await choose('PAYMENTS_APP');
      expect(next().disabled).toBe(false);
    });

    it('is read-only on edit and shows the friendly name next to the code', async () => {
      await setup('cfg-1');
      c.config.productName = 'PAYMENTS_APP';
      await refresh(fixture);
      expect(select()).toBeNull();
      const input = root().querySelector<HTMLInputElement>('input#sc-modName')!;
      expect(input.readOnly).toBe(true);
      expect(input.value).toBe('Payments (PAYMENTS_APP)');
      expect(c.isLegacyApplication).toBe(false);
      expect(root().querySelector('#sc-modName-legacy')).toBeNull();
      expect(post.doPostGetAllWithSearch).not.toHaveBeenCalled();
    });

    it('shows a legacy free-text name as it is, read-only, with a warning that readiness cannot see it', async () => {
      await setup('cfg-1');
      c.config.productName = 'My old name';
      await refresh(fixture);
      const input = root().querySelector<HTMLInputElement>('input#sc-modName')!;
      expect(input.readOnly).toBe(true);
      expect(input.value).toBe('My old name');
      expect(root().querySelector('#sc-modName-legacy')!.textContent).toContain('reports.systemConfig.application.legacyWarning');
    });
  });
});
