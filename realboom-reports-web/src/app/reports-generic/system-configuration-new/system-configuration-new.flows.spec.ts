import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Location } from '@angular/common';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { EMPTY, of, throwError } from 'rxjs';
import { APIPath } from '../../shared/api-enum';
import { FileStorageInfo, SystemConfig } from '../../shared/model';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { SystemConfigApplicationsService } from './system-configuration-new.applications.service';
import { STORAGE_PROVIDERS } from './system-configuration-new.constants';
import { SystemConfigurationNewComponent } from './system-configuration-new.component';

type Spy = ReturnType<typeof vi.fn>;

describe('SystemConfigurationNewComponent flows', () => {
  let post: Record<'doPostPreToken' | 'doPostInqWithEncryption' | 'doPostAutoSaveWithEncryption' | 'doPostMongoTest' | 'doPost', Spy>;
  let toaster: { success: Spy; error: Spy };
  let location: { back: Spy };
  let cdr: { detectChanges: Spy };
  let aes: AesAlgorithmService;

  function create(id: string | null = null): SystemConfigurationNewComponent {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
        { provide: SystemConfigApplicationsService, useValue: { load: vi.fn(() => of({ applications: [], usedCodes: [] })) } },
      ],
    });
    aes = TestBed.inject(AesAlgorithmService);
    aes.setContext(btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))), 'idx');
    return TestBed.runInInjectionContext(
      () =>
        new SystemConfigurationNewComponent(
          post as unknown as PostService,
          TestBed.inject(ActivatedRoute),
          location as unknown as Location,
          cdr as unknown as ChangeDetectorRef,
          toaster as unknown as ToastService,
          aes,
        ),
    );
  }

  beforeEach(() => {
    post = {
      doPostPreToken: vi.fn(() => EMPTY),
      doPostInqWithEncryption: vi.fn(),
      doPostAutoSaveWithEncryption: vi.fn(() => of({ success: true, message: 'saved' })),
      doPostMongoTest: vi.fn(),
      doPost: vi.fn(),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    cdr = { detectChanges: vi.fn() };
  });
  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  describe('AES context', () => {
    it('loads an existing configuration once the key arrived, and refreshes the view for a new one', () => {
      const c = create('cfg');
      post.doPostPreToken.mockReturnValue(of({ success: true, responseObject: { aesKey: 'k', key_index: 'i' }, message: 'm' }));
      c.modelkey = 'cfg';
      const inq = vi.spyOn(c, 'systemConfigInq').mockResolvedValue();
      c.getAesKey();
      expect(inq).toHaveBeenCalledWith('cfg');
      TestBed.resetTestingModule();
      const fresh = create(null);
      fresh.getAesKey();
      expect(cdr.detectChanges).toHaveBeenCalled();
    });

    it('reports a refused or failed key request', () => {
      const c = create();
      post.doPostPreToken.mockReturnValue(of({ success: false, message: 'refused' }));
      c.getAesKey();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
      post.doPostPreToken.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
      c.getAesKey();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
      expect(c.isLoading).toBe(false);
    });

    it('flags missing report format and type on init and refreshes the view after a tick', () => {
      vi.useFakeTimers();
      const c = create();
      c.ngOnInit();
      expect(c.isReportFormat).toBe(true);
      expect(c.isReportType).toBe(true);
      vi.advanceTimersByTime(1);
      expect(cdr.detectChanges).toHaveBeenCalled();
    });
  });

  describe('connection tests', () => {
    const reply = (active: boolean, success = true) => of({ success, message: 'm', responseObject: { connectionActive: active, failures: [] } });

    it('verifies the SFTP connection or reports it down or broken', () => {
      const c = create();
      post.doPost.mockReturnValueOnce(reply(false));
      c.SFTPTestConnection();
      expect(c.config.sftpConnectionVerified).toBeFalsy();
      post.doPost.mockReturnValueOnce(reply(true));
      c.SFTPTestConnection();
      expect(c.sftp.provider).toBe('SFTP');
      expect(c.config.sftpConnectionVerified).toBe(true);
      post.doPost.mockReturnValueOnce(throwError(() => ({ errorMessage: 'boom' })));
      c.SFTPTestConnection();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'boom');
      c.sftpConfigChange();
      expect(c.config.sftpConnectionVerified).toBe(false);
    });

    it('reports a broken cloud connection', () => {
      const c = create();
      post.doPost.mockReturnValueOnce(throwError(() => ({ errorMessage: 'cloud boom' })));
      c.CloudTestConnection();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'cloud boom');
    });

    it('tests the SMTP and Mailgun settings and resets the matching flag on edit', () => {
      const c = create();
      c.selectedMailProvider = 'SMTP';
      post.doPost.mockReturnValueOnce(reply(true));
      c.MailTestConnection();
      expect(c.config.mailConfig.provider).toBe('SMTP');
      expect(c.config.mailConfig.startTls).toBe(true);
      expect(c.config.smtpConnectionVerified).toBe(true);
      c.mailConfigChange();
      expect(c.config.smtpConnectionVerified).toBe(false);
      c.selectedMailProvider = 'MAILGUN';
      post.doPost.mockReturnValueOnce(reply(true));
      c.MailTestConnection();
      expect(c.config.mailConfig.provider).toBe('MAILGUN');
      expect(c.config.mailgunConnectionVerified).toBe(true);
      c.mailConfigChange();
      expect(c.config.mailgunConnectionVerified).toBe(false);
      post.doPost.mockReturnValueOnce(reply(false));
      c.MailTestConnection();
      expect(toaster.error).toHaveBeenCalled();
      post.doPost.mockReturnValueOnce(throwError(() => ({ errorMessage: 'mail boom' })));
      c.MailTestConnection();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'mail boom');
    });

    it('reports a failed database test and a failed metadata reload', () => {
      const c = create();
      post.doPostMongoTest.mockReturnValueOnce(reply(false));
      c.DatabaseTestConnection();
      expect(toaster.error).toHaveBeenCalledTimes(1);
      post.doPostMongoTest.mockReturnValueOnce(reply(true, false));
      c.ReloadCustomFieldCollections();
      expect(toaster.error).toHaveBeenCalledTimes(2);
      expect(c.config.collectionsFieldMetadataLoaded).toBeFalsy();
      post.doPostMongoTest.mockReturnValueOnce(throwError(() => ({ errorMessage: 'reload boom' })));
      c.ReloadCustomFieldCollections();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'reload boom');
      c.onDatabaseConfigChange();
      expect(c.config.databaseConnectionVerified).toBe(false);
    });

    it('posts the merchant endpoint and token when fetching merchant details', () => {
      const c = create();
      c.config.merchantConfigEndpoint = 'http://m';
      c.config.authToken = 'tok';
      post.doPost.mockReturnValue(of({}));
      c.fetchMerchantDetails();
      expect(post.doPost).toHaveBeenCalledWith(APIPath.FETCH_MERCHANT_DETAILS, { merchantConfigEndpoint: 'http://m', authToken: 'tok' });
      post.doPost.mockReturnValue(throwError(() => new Error('x')));
      expect(() => c.fetchMerchantDetails()).not.toThrow();
    });
  });

  describe('uploads and toggles', () => {
    it('keeps the uploaded files on the configuration and clears the verified flags on removal', () => {
      const c = create();
      c.onUploadPemKey({ filePath: 'k' } as never);
      c.onUploadPemCertificate({ filePath: 'c' } as never);
      c.onUploadCollectionFieldMetaData({ filePath: 'm' } as never);
      expect(c.config.databaseConfig.pemPrivateKey).toEqual({ filePath: 'k' });
      expect(c.config.databaseConfig.pemCertificate).toEqual({ filePath: 'c' });
      expect(c.config.databaseConfig.collectionFieldMetadata).toEqual({ filePath: 'm' });
      c.config.databaseConnectionVerified = true;
      c.onRemovedPemKey();
      expect(c.config.databaseConnectionVerified).toBe(false);
      c.config.databaseConnectionVerified = true;
      c.onRemovedPemCertificate();
      expect(c.config.databaseConnectionVerified).toBe(false);
      c.config.collectionsFieldMetadataLoaded = true;
      c.onRemovedCollectionFieldMetaData();
      expect(c.config.databaseConfig.collectionFieldMetadata.filePath).toBe('');
      expect(c.config.collectionsFieldMetadataLoaded).toBe(false);
    });

    it('shows the rejection reason of a refused upload', () => {
      const c = create();
      c.config.databaseConnectionVerified = true;
      c.onRejectedPemKey('too big');
      expect(c.config.databaseConnectionVerified).toBe(false);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'too big');
      c.onRejectedPemCertificate('bad type');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'bad type');
      c.onRejectedCollectionFieldMetaData('empty');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'empty');
    });

    it('toggles password and secret visibility, cancel and storage choice', () => {
      const c = create();
      c.togglePasswordVisibility('a');
      expect(c.showPassword['a']).toBe(true);
      c.togglePasswordVisibility('a');
      expect(c.showPassword['a']).toBe(false);
      c.toggleSecret('pemKey');
      expect(c.showSecret['pemKey']).toBe(true);
      c.onCancel();
      c.cancel();
      expect(location.back).toHaveBeenCalledTimes(2);
      c.selectStorage('CLOUD');
      expect(c.selectedStorage).toBe('CLOUD');
    });

    it('selects a mail provider and report types, with their classes', () => {
      const c = create();
      c.selectMailProvider('SMTP');
      expect(c.isMailProvider).toBe(true);
      expect(c.selectedMailProvider).toBe('SMTP');
      c.selectMailProvider('');
      expect(c.isMailProvider).toBe(false);
      expect(c.config.smtpConnectionVerified).toBe(true);
      c.selectReportTypes({ key: 'GENERAL' });
      expect(c.selectedReportType).toEqual(['GENERAL']);
      expect(c.getReportTypeClasses({ key: 'GENERAL', colorClass: 'x' })).toEqual({ active: true, x: true });
      c.selectReportTypes({ key: 'GENERAL' });
      expect(c.isReportType).toBe(true);
      c.selectedReportType = undefined as never;
      c.selectReportTypes({ key: 'SUMMARY' });
      expect(c.selectedReportType).toEqual(['SUMMARY']);
      expect(c.getReportTypeClasses({ key: 'GENERAL' })).toEqual({ active: false, '': false });
      c.selectedReportFormat = undefined as never;
      c.selectReportFormats('PDF');
      expect(c.getReportFormatClasses({ key: 'PDF' })).toEqual({ active: true });
      c.selectReportFormats('PDF');
      expect(c.isReportFormat).toBe(true);
    });

    it('describes the selected providers and their classes', () => {
      const c = create();
      const cloud = STORAGE_PROVIDERS[0];
      expect(c.providerTitle(cloud)).toBe(cloud.titleKey);
      expect(c.providerTitle({ ...cloud, key: 'OTHER', title: 'Fallback' })).toBe('Fallback');
      c.toggleFileStorageProvider(cloud);
      expect(c.getProviderClasses(cloud)).toEqual({ active: true, [cloud.colorClass]: true });
      c.toggleFileStorageProvider({ ...cloud, key: 'SFTP' });
      expect(c.config.sftpConnectionVerified).toBe(true);
      c.config.storageProvider = ['CLOUD'] as never;
      expect(c.includesProvider('CLOUD')).toBe(true);
      expect(c.includesProvider('SFTP')).toBe(false);
      c.handleStepFlags(2);
      expect(c.isStorageProvider).toBe(true);
      c.handleStepFlags(0);
      expect(c.hasProvider('CLOUD')).toBe(true);
    });

    it('derives the minimum-field checks and the provider list', () => {
      const c = create();
      const cloud = Object.assign(new FileStorageInfo(), { provider: 'CLOUD', accessKeyId: 'a', secretKey: 's', region: 'r', bucketName: 'b' });
      const sftp = Object.assign(new FileStorageInfo(), { provider: 'SFTP', sftpHost: 'h', sftpPort: 22, sftpUser: 'u', sftpPassword: 'p' });
      const mount = Object.assign(new FileStorageInfo(), { provider: 'MOUNT', mountPath: '/m' });
      expect(c.hasCloudMin(cloud)).toBe(true);
      expect(c.hasSftpMin(sftp)).toBe(true);
      expect(c.hasMountMin(mount)).toBe(true);
      expect(c.hasCloudMin(null)).toBe(false);
      expect(c.buildFileStorageArray(sftp, cloud, mount).length).toBe(3);
      expect(c.deriveProviders([{ storageProvider: 'CLOUD' }, { storageProvider: 'CLOUD' }, { storageProvider: 'SFTP' }] as never)).toEqual(['CLOUD', 'SFTP']);
      expect(c.deriveProviders(undefined as never)).toEqual([]);
    });
  });

  describe('wizard state', () => {
    it('reports review step, progress and gradient', () => {
      const c = create();
      c.step = 4;
      expect(c.isReviewStep).toBe(true);
      expect(c.progressPercentage).toBeGreaterThan(0);
      expect(c.getGradient()).toContain('linear-gradient');
      c.step = 0;
      expect(c.isReviewStep).toBe(false);
    });

    it('next is not blocked on the plain steps and respects an invalid form', () => {
      const c = create();
      c.step = 0;
      expect(c.isNextDisabled()).toBe(false);
      c.configForm = { form: { invalid: true } } as never;
      expect(c.isNextDisabled()).toBe(true);
    });

    it('nextStep moves from the report step to the review step and prevStep never goes below the first', () => {
      const c = create();
      [0, 1, 2, 3, 4].forEach((n) => c.markStepCompleted(n));
      c.step = 3;
      c.nextStep();
      expect(c.step).toBe(4);
      c.step = 1;
      c.prevStep();
      c.prevStep();
      expect(c.step).toBe(0);
    });
  });

  describe('loading a stored configuration', () => {
    it('shows an error for a refused or failed inquiry', async () => {
      const c = create('cfg');
      post.doPostInqWithEncryption.mockReturnValue(of({ success: false, message: 'gone' }));
      await c.systemConfigInq('cfg');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
      post.doPostInqWithEncryption.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
      await c.systemConfigInq('cfg');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
      expect(c.isLoading).toBe(false);
    });

    it('fills in missing sections of a sparse configuration and restores the mail provider and flags', async () => {
      const c = create('cfg');
      const sparse = new SystemConfig();
      sparse.databaseConfig = undefined as never;
      sparse.mailConfig = undefined as never;
      sparse.fileStorageInfo = undefined as never;
      sparse.mailProvider = 'SMTP' as never;
      sparse.stepsCompleted = 1;
      post.doPostInqWithEncryption.mockReturnValue(of({ success: true, responseObject: sparse, message: 'ok' }));
      await c.systemConfigInq('cfg');
      await vi.waitFor(() => expect(toaster.success).toHaveBeenCalled());
      expect(c.config.databaseConfig).toBeDefined();
      expect(c.config.mailConfig).toBeDefined();
      expect(c.selectedMailProvider).toBe('SMTP');
      expect(c.isReportFormat).toBe(true);
      expect(c.config.cloudConnectionVerified).toBe(false);
      expect(c.stepCompletion.dataSource).toBe(true);
    });

    it('skips decryption when there is no key', async () => {
      const c = create('cfg');
      const stored = new SystemConfig();
      stored.aesKey = 'plain';
      post.doPostInqWithEncryption.mockReturnValue(of({ success: true, responseObject: stored, message: 'ok' }));
      aes.setContext('', 'idx');
      await c.systemConfigInq('cfg');
      await vi.waitFor(() => expect(toaster.success).toHaveBeenCalled());
      expect(c.config.aesKey).toBe('plain');
    });
  });

  describe('save failures', () => {
    it('shows an error when the backend call fails', async () => {
      const c = create();
      post.doPostAutoSaveWithEncryption.mockReturnValue(throwError(() => ({ errorMessage: 'save boom' })));
      await c.save(false);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'save boom');
      post.doPostAutoSaveWithEncryption.mockReturnValue(throwError(() => ({})));
      await c.save(false);
      expect(toaster.error).toHaveBeenCalledTimes(2);
      expect(c.isLoading).toBe(false);
    });

    it('shows the draft message for an intermediate save and mounts the mount block only when complete', async () => {
      const c = create();
      c.mount = Object.assign(new FileStorageInfo(), { mountPath: '/data' });
      await c.save(false);
      const payload = post.doPostAutoSaveWithEncryption.mock.calls[0][1];
      expect(payload.fileStorageInfo.map((f: FileStorageInfo) => f.provider)).toEqual(['MOUNT']);
      expect(toaster.success).toHaveBeenCalled();
    });
  });
});
