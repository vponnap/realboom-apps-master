import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { Location } from '@angular/common';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { NEVER, EMPTY, of, throwError } from 'rxjs';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { SystemConfigApplicationsService } from './system-configuration-new.applications.service';
import { STORAGE_PROVIDERS } from './system-configuration-new.constants';
import { SystemConfigurationNewComponent } from './system-configuration-new.component';

function newAesKey(): string {
  return btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32))));
}

describe('SystemConfigurationNewComponent', () => {
  let postService: Record<string, ReturnType<typeof vi.fn>>;
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let location: { back: ReturnType<typeof vi.fn> };
  let aes: AesAlgorithmService;
  let applicationsApi: { load: ReturnType<typeof vi.fn> };
  const aesKey = newAesKey();

  function create(id: string | null): SystemConfigurationNewComponent {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
        { provide: Location, useValue: location },
        { provide: PostService, useValue: postService },
        { provide: ToastService, useValue: toaster },
        { provide: SystemConfigApplicationsService, useValue: applicationsApi },
      ],
    });
    aes = TestBed.inject(AesAlgorithmService);
    aes.setContext(aesKey, 'idx-1');
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      reports: { systemConfig: { errors: { required: '{{field}} is required' }, fields: { region: 'Region' }, toasts: { securityError: 'Security Error' } } },
    });
    translate.use('en');
    const component = TestBed.runInInjectionContext(
      () =>
        new SystemConfigurationNewComponent(
          postService as unknown as PostService,
          TestBed.inject(ActivatedRoute),
          location as unknown as Location,
          { detectChanges: vi.fn() } as unknown as ChangeDetectorRef,
          toaster as unknown as ToastService,
          aes,
        ),
    );
    component.ngOnInit();
    return component;
  }

  beforeEach(() => {
    postService = {
      doPostPreToken: vi.fn(() => EMPTY),
      doPostInqWithEncryption: vi.fn(),
      doPostAutoSaveWithEncryption: vi.fn(() => of({ success: true, message: 'saved' })),
      doPostMongoTest: vi.fn(),
      doPost: vi.fn(),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    applicationsApi = { load: vi.fn(() => of({ applications: [], usedCodes: [] })) };
  });

  it('picks the privilege by mode: create without an id, update with one', () => {
    expect(create(null).savePrivilege).toBe(REPORTS_PRIVILEGES.systemConfigCreate);
    TestBed.resetTestingModule();
    const edit = create('cfg-1');
    expect(edit.savePrivilege).toBe(REPORTS_PRIVILEGES.systemConfigSave);
    expect(edit.isEditMode).toBe(true);
  });

  it('formats field errors with the translated field name', () => {
    expect(create(null).fieldError('required', 'region')).toBe('Region is required');
  });

  it('fetches the AES context on init and stores it', () => {
    postService['doPostPreToken'].mockReturnValue(of({ success: true, responseObject: { aesKey: 'k', key_index: 'i' }, message: 'ok' }));
    const c = create(null);
    expect(postService['doPostPreToken']).toHaveBeenCalledWith(APIPath.PRETOKENIZE_AES, { id: '' });
    expect(aes.getKeyIndex()).toBe('i');
    expect(c.isCreateTrue).toBe(true);
  });

  it('loads and decrypts an existing configuration, restoring providers and completed steps', async () => {
    const stored = new SystemConfig();
    stored.id = 'cfg-1';
    stored.productName = 'Switch';
    stored.aesKey = await aes.encryptAESGCM('product-aes-key', aesKey);
    const cloud = Object.assign(new FileStorageInfo(), { provider: 'CLOUD', region: 'ap-south-1', bucketName: 'bucket' });
    cloud.accessKeyId = await aes.encryptAESGCM('AKIAIOSFODNN7EXAMPLE', aesKey);
    cloud.secretKey = await aes.encryptAESGCM('wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY', aesKey);
    stored.fileStorageInfo = [cloud];
    stored.reportFormat = ['PDF'];
    stored.reportType = ['GENERAL'];
    stored.stepsCompleted = 2;
    postService['doPostInqWithEncryption'].mockReturnValue(of({ success: true, responseObject: stored, message: 'ok' }));
    const c = create('cfg-1');

    await c.systemConfigInq('cfg-1');
    await vi.waitFor(() => expect(c.cloud.region).toBe('ap-south-1'));

    expect(postService['doPostInqWithEncryption']).toHaveBeenCalledWith(APIPath.SYSTEM_CONFIGURATION_INQ, 'cfg-1', 'idx-1');
    expect(c.config.aesKey).toBe('product-aes-key');
    expect(c.cloud.accessKeyId).toBe('AKIAIOSFODNN7EXAMPLE');
    expect(c.cloud.secretKey).toBe('wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY');
    expect(c.isSelected('CLOUD')).toBe(true);
    expect(c.selectedReportFormat).toEqual(['PDF']);
    expect([0, 1, 2].map((s) => c.isStepEnabled(s))).toEqual([true, true, true]);
    expect(c.isStepEnabled(3)).toBe(false);
  });

  it('refuses to load without an encryption key', async () => {
    const c = create('cfg-1');
    aes.clear();
    await c.systemConfigInq('cfg-1');
    expect(postService['doPostInqWithEncryption']).not.toHaveBeenCalled();
    expect(toaster.error).toHaveBeenCalledWith('Security Error', expect.any(String));
    expect(c.isLoading).toBe(false);
  });

  describe('connection tests', () => {
    it('marks the cloud connection verified only when the backend reports it active', () => {
      const c = create(null);
      postService['doPost'].mockReturnValueOnce(of({ success: true, message: 'down', responseObject: { connectionActive: false } }));
      c.CloudTestConnection();
      expect(c.config.cloudConnectionVerified).toBeFalsy();
      expect(toaster.error).toHaveBeenCalled();

      postService['doPost'].mockReturnValueOnce(of({ success: true, message: 'up', responseObject: { connectionActive: true } }));
      c.CloudTestConnection();
      expect(postService['doPost']).toHaveBeenLastCalledWith(APIPath.SYSTEM_CONFIG_TESTCONNECTION, c.cloud);
      expect(c.cloud.provider).toBe('CLOUD');
      expect(c.config.cloudConnectionVerified).toBe(true);
    });

    it('editing a cloud field resets the verified flag', () => {
      const c = create(null);
      c.config.cloudConnectionVerified = true;
      c.CloudConfigChange();
      expect(c.config.cloudConnectionVerified).toBe(false);
    });

    it('database test needs both success and an active connection; a transport error shows an error toast', () => {
      const c = create(null);
      c.config.databaseProvider = 'MONGO' as never;
      postService['doPostMongoTest'].mockReturnValueOnce(of({ success: false, message: 'no', responseObject: { connectionActive: true } }));
      c.DatabaseTestConnection();
      expect(c.config.databaseConnectionVerified).toBeFalsy();

      postService['doPostMongoTest'].mockReturnValueOnce(of({ success: true, message: 'ok', responseObject: { connectionActive: true } }));
      c.DatabaseTestConnection();
      expect(c.config.databaseConnectionVerified).toBe(true);
      expect(c.config.databaseConfig.databaseProvider).toBe('MONGO');

      postService['doPostMongoTest'].mockReturnValueOnce(throwError(() => ({ errorMessage: 'boom' })));
      c.DatabaseTestConnection();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'boom');
      expect(c.isLoading).toBe(false);
    });

    it('metadata reload marks the metadata loaded and lists the failures', () => {
      const c = create(null);
      postService['doPostMongoTest'].mockReturnValue(
        of({ success: true, message: 'ok', responseObject: { connectionActive: true, failures: [{ collection: 'c', field: 'f', reason: 'r' }] } }),
      );
      c.ReloadCustomFieldCollections();
      expect(postService['doPostMongoTest']).toHaveBeenCalledWith(APIPath.RELOAD_CUSTOMIZEDCOLLECTIONDATA, c.config.databaseConfig, '', 'TEST');
      expect(c.config.collectionsFieldMetadataLoaded).toBe(true);
      expect(c.failures.length).toBe(1);
    });
  });

  describe('wizard', () => {
    it('blocks "Next" on the data source step until the connection and metadata are ready', () => {
      const c = create(null);
      c.step = 1;
      expect(c.isNextDisabled()).toBe(true);
      c.config.databaseConnectionVerified = true;
      c.config.databaseConfig.collectionFieldMetadata = { id: 'm' } as never;
      expect(c.isNextDisabled()).toBe(true);
      c.config.collectionsFieldMetadataLoaded = true;
      expect(c.isNextDisabled()).toBe(false);
    });

    it('needs a report format on the report step', () => {
      const c = create(null);
      c.step = 3;
      c.selectedReportFormat = [];
      expect(c.isNextDisabled()).toBe(true);
      c.selectReportFormats('CSV');
      expect(c.selectedReportFormat).toEqual(['CSV']);
      expect(c.isNextDisabled()).toBe(false);
      c.selectReportFormats('CSV');
      expect(c.selectedReportFormat).toEqual([]);
    });

    it('storage step: a selected cloud provider needs a passed test', () => {
      const c = create(null);
      c.step = 2;
      c.toggleFileStorageProvider(STORAGE_PROVIDERS[0]);
      expect(c.isSelected('CLOUD')).toBe(true);
      // as in the original, selecting the provider marks it verified; editing a credential resets that
      expect(c.config.cloudConnectionVerified).toBe(true);
      expect(c.isNextDisabled()).toBe(false);
      c.CloudConfigChange();
      expect(c.isNextDisabled()).toBe(true);
      c.config.cloudConnectionVerified = true;
      expect(c.isNextDisabled()).toBe(false);
      c.toggleFileStorageProvider(STORAGE_PROVIDERS[0]);
      expect(c.isSelected('CLOUD')).toBe(false);
      expect(c.isNextDisabled()).toBe(true);
    });

    it('"Next" saves a draft, completes the step and moves on; steps can be revisited only once completed', async () => {
      const c = create(null);
      c.nextStep();
      expect(c.step).toBe(1);
      expect(c.stepCompletion.systemConfig).toBe(true);
      c.prevStep();
      expect(c.step).toBe(0);
      c.goToStep(3);
      expect(c.step).toBe(0);
      c.goToStep(1);
      expect(c.step).toBe(1);
      await vi.waitFor(() => expect(postService['doPostAutoSaveWithEncryption']).toHaveBeenCalled());
    });
  });

  describe('step rail and the reason under "Next"', () => {
    it('reports done and locked steps to the rail and keeps the arrays stable between checks', () => {
      const c = create(null);
      expect(c.completedStepKeys).toEqual([]);
      expect(c.lockedStepKeys).toEqual(['dataSource', 'storage', 'reportFormat', 'review']);
      const locked = c.lockedStepKeys;
      expect(c.lockedStepKeys).toBe(locked);
      c.nextStep();
      expect(c.step).toBe(1);
      expect(c.completedStepKeys).toEqual(['application']);
      expect(c.lockedStepKeys).toEqual(['storage', 'reportFormat', 'review']);
      expect(c.currentStep.key).toBe('dataSource');
    });

    it('a rail selection goes through goToStep, so a locked step is refused', () => {
      const c = create(null);
      c.onStepSelect({ index: 2, key: 'storage' });
      expect(c.step).toBe(0);
      [0, 1].forEach((n) => c.markStepCompleted(n));
      c.onStepSelect({ index: 2, key: 'storage' });
      expect(c.step).toBe(2);
    });

    it('falls back to the first step definition for an out-of-range step', () => {
      const c = create(null);
      c.step = 9;
      expect(c.currentStep.key).toBe('application');
    });

    it('is empty while "Next" is enabled', () => {
      const c = create(null);
      c.step = 3;
      c.selectedReportFormat = ['CSV'];
      expect(c.nextBlockedReason()).toBe('');
    });

    it('names the step condition on the data source, storage and report steps', () => {
      const c = create(null);
      c.step = 1;
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.testDatabase');
      c.config.databaseConnectionVerified = true;
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.uploadMetadata');
      c.config.databaseConfig.collectionFieldMetadata = { id: 'm' } as never;
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.reloadMetadata');
      c.config.collectionsFieldMetadataLoaded = true;
      expect(c.nextBlockedReason()).toBe('');

      c.step = 2;
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.selectStorage');
      c.toggleFileStorageProvider(STORAGE_PROVIDERS[0]);
      c.CloudConfigChange();
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.testStorage');

      c.step = 3;
      c.selectedReportFormat = undefined as never;
      expect(c.nextBlockedReason()).toBe('reports.systemConfig.nextBlocked.selectFormat');
    });

    it('lists the missing and the invalid fields with their translated names', () => {
      const c = create(null);
      const translate = TestBed.inject(TranslateService);
      translate.setTranslation('en', {
        reports: {
          systemConfig: {
            fields: { productName: 'Application Name', description: 'Description', aesKey: 'AES Key' },
            nextBlocked: { fillIn: 'Fill in: {{fields}}', fix: 'Check the format of: {{fields}}', listSeparator: ', ', generic: 'Complete the required fields' },
          },
        },
      }, true);
      c.configForm = {
        form: {
          invalid: true,
          controls: {
            modName: { invalid: true, errors: { required: true } },
            des: { invalid: true, errors: { required: true } },
            asKey: { invalid: true, errors: { pattern: {} } },
          },
        },
      } as never;
      expect(c.nextBlockedReason()).toBe('Fill in: Application Name, Description · Check the format of: AES Key');

      c.configForm = { form: { invalid: true, controls: { unknown: { invalid: true, errors: { required: true } } } } } as never;
      expect(c.nextBlockedReason()).toBe('Complete the required fields');
    });

    it('formats summary values and attachment names', () => {
      const c = create(null);
      expect(c.display('')).toBe(c.emptyValue);
      expect(c.display(12)).toBe('12');
      expect(c.fileNameOf(undefined)).toBe('');
      expect(c.fileNameOf({ fileName: 'a.pem' } as never)).toBe('a.pem');
      c.selectedReportFormat = undefined as never;
      expect(c.isFormatSelected('PDF')).toBe(false);
      expect(c.selectedFormatCount()).toBe(0);
      c.selectedReportFormat = ['PDF'];
      expect(c.isFormatSelected('PDF')).toBe(true);
      expect(c.selectedFormatCount()).toBe(1);
    });

    it('remembers when the last draft was saved, not the final save', async () => {
      const c = create(null);
      expect(c.lastSavedAt).toBeNull();
      await c.save(false);
      await vi.waitFor(() => expect(c.lastSavedAt).toBeInstanceOf(Date));
      const saved = c.lastSavedAt;
      await c.save(true);
      await vi.waitFor(() => expect(location.back).toHaveBeenCalled());
      expect(c.lastSavedAt).toBe(saved);
    });
  });

  describe('save', () => {
    it('creates with encrypted secrets, fixed report type and the browser time zone, then goes back', async () => {
      const c = create(null);
      c.config.aesKey = 'product-aes-key';
      c.config.databaseConfig.databaseUri = 'mongodb://u:p@h/db';
      c.selectedReportFormat = ['XLSX'];
      c.cloud = Object.assign(new FileStorageInfo(), { provider: 'CLOUD', accessKeyId: 'AKIAIOSFODNN7EXAMPLE', secretKey: 'wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY', region: 'ap-south-1', bucketName: 'bucket' });
      c.toggleFileStorageProvider(STORAGE_PROVIDERS[0]);
      c.step = 4;

      // The original encrypts config.fileStorageInfo before rebuilding it from the cloud/sftp blocks, so the storage
      // secrets are encrypted from the second save on (every "Next" saves a draft); the final submit is such a save.
      await c.save(false);
      await c.save(true);

      expect(postService['doPostAutoSaveWithEncryption'].mock.calls[0][0]).toBe(APIPath.SYSTEM_CONFIGURATION_CRE);
      const [endpoint, payload, action, keyIndex] = postService['doPostAutoSaveWithEncryption'].mock.calls[1];
      expect(endpoint).toBe(APIPath.SYSTEM_CONFIGURATION_CRE);
      expect(action).toBe('FINAL_SUBMIT');
      expect(keyIndex).toBe('idx-1');
      expect(payload.reportType).toEqual(['GENERAL']);
      expect(payload.reportFormat).toEqual(['XLSX']);
      expect(payload.stepsCompleted).toBe(4);
      expect(payload.storageProvider).toEqual(['CLOUD']);
      expect(payload.businessTimeZone).toBe(Intl.DateTimeFormat().resolvedOptions().timeZone);
      expect(payload.databaseConfig.useEncryption).toBe(true);
      expect(await aes.decryptAESGCM(payload.aesKey, aesKey)).toBe('product-aes-key');
      expect(await aes.decryptAESGCM(payload.databaseConfig.databaseUri, aesKey)).toBe('mongodb://u:p@h/db');
      expect(await aes.decryptAESGCM(payload.fileStorageInfo[0].secretKey, aesKey)).toBe('wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY');
      expect(location.back).toHaveBeenCalled();
    });

    it('updates when editing and stays on the page for a draft save', async () => {
      const c = create('cfg-1');
      c.step = 1;
      await c.save(false);
      expect(postService['doPostAutoSaveWithEncryption'].mock.calls[0][0]).toBe(APIPath.SYSTEM_CONFIGURATION_UPD);
      expect(location.back).not.toHaveBeenCalled();
    });

    it('shows an error and stays when the backend rejects the save', async () => {
      postService['doPostAutoSaveWithEncryption'].mockReturnValue(of({ success: false, message: 'denied' }));
      const c = create(null);
      await c.save(true);
      expect(toaster.error).toHaveBeenCalledWith(expect.any(String), 'denied');
      expect(location.back).not.toHaveBeenCalled();
    });

    it('does not call the API without an encryption key', async () => {
      const c = create(null);
      aes.clear();
      await c.save(true);
      expect(postService['doPostAutoSaveWithEncryption']).not.toHaveBeenCalled();
      expect(toaster.error).toHaveBeenCalled();
    });
  });

  describe('application picker', () => {
    const apps = [
      { code: 'PAYMENTS_APP', name: 'Payments', type: 'WEB', displayOrder: 1 },
      { code: 'MATRIMONY_APP', name: 'Matrimony', type: 'WEB', displayOrder: 2 },
    ];

    it('is loading until the lookup answers', () => {
      applicationsApi.load.mockReturnValue(NEVER);
      expect(create(null).appStatus).toBe('loading');
    });

    it('loads for create including the configured codes, and keeps them for the picker', () => {
      applicationsApi.load.mockReturnValue(of({ applications: apps, usedCodes: ['PAYMENTS_APP'] }));
      const c = create(null);
      expect(applicationsApi.load).toHaveBeenCalledWith(true, false);
      expect(c.appStatus).toBe('ready');
      expect(c.usedCodes).toEqual(['PAYMENTS_APP']);
      expect(c.noApplicationAvailable).toBe(false);
    });

    it('does not read the configured codes on edit', () => {
      applicationsApi.load.mockReturnValue(of({ applications: apps, usedCodes: [] }));
      create('cfg-1');
      expect(applicationsApi.load).toHaveBeenCalledWith(false, false);
    });

    it('reports an error status when the lookup fails and retries with a forced refresh', () => {
      applicationsApi.load.mockReturnValueOnce(throwError(() => new Error('down')));
      const c = create(null);
      expect(c.appStatus).toBe('error');
      applicationsApi.load.mockReturnValue(of({ applications: apps, usedCodes: [] }));
      c.loadApplications(true);
      expect(applicationsApi.load).toHaveBeenLastCalledWith(true, true);
      expect(c.appStatus).toBe('ready');
    });

    it('treats every configured application as "none available"', () => {
      applicationsApi.load.mockReturnValue(of({ applications: apps, usedCodes: ['PAYMENTS_APP', 'MATRIMONY_APP'] }));
      expect(create(null).noApplicationAvailable).toBe(true);
    });

    it('flags a stored name that is not an application code, and shows a known code with its name', () => {
      applicationsApi.load.mockReturnValue(of({ applications: apps, usedCodes: [] }));
      const c = create('cfg-1');
      c.config.productName = 'free text';
      expect(c.isLegacyApplication).toBe(true);
      expect(c.applicationDisplay).toBe('free text');
      c.config.productName = 'PAYMENTS_APP';
      expect(c.isLegacyApplication).toBe(false);
      expect(c.applicationDisplay).toBe('Payments (PAYMENTS_APP)');
    });

    it('does not warn about a legacy name while the lookup is not ready or when creating', () => {
      applicationsApi.load.mockReturnValue(NEVER);
      const edit = create('cfg-1');
      edit.config.productName = 'free text';
      expect(edit.isLegacyApplication).toBe(false);
    });
  });
});
