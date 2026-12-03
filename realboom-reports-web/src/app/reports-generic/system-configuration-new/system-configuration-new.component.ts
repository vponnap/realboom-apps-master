import { Component, ViewChild, ChangeDetectorRef, OnDestroy, OnInit, inject } from '@angular/core';
import { NgForm } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { RouApplication } from 'rou-shared-lib';
import { Subject, takeUntil } from 'rxjs';
import { Location } from '@angular/common';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../../shared/service/post.service';
import { CloudVendorEnum, DatabaseConfig, FileStorageInfo, MailConfig, MailProvidersEnum, ReportConfiguration, ReportsMetadata, StorageCategoryEnum, StorageProvider, SystemConfig } from '../../shared/model';
import { APIPath } from '../../shared/api-enum';
import { ToastService } from '../../shared/service/toast.service';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import {
  DATABASE_PROVIDERS,
  REPORT_FORMATS,
  REPORT_LIMITS,
  REPORT_LIMIT_LABELS,
  REPORT_SCOPES,
  REPORT_SCOPE_LABEL_KEYS,
  REPORT_TEMPLATE_OPTIONS,
  REPORT_TYPES,
  REVIEW_STEP,
  STORAGE_PROVIDERS,
  SYSTEM_CONFIG_PATTERNS,
  SYSTEM_CONFIG_STEP_COUNT,
  SYSTEM_CONFIG_I18N,
  SYSTEM_CONFIG_STEPS,
  SYSTEM_CONFIG_CONTROL_LABEL_KEYS,
  STEP_DONE_FLAGS,
  NEXT_BLOCKED_KEYS,
  NEXT_BLOCKED_REASON_SEPARATOR,
  SAVED_AT_TIME_FORMAT,
  EMPTY_VALUE,
  SystemConfigStep,
  APPLICATIONS_ADMIN_ROUTE,
  SYSTEM_CONFIG_APP_PICKER_KEYS,
} from './system-configuration-new.constants';
import { SystemConfigApplicationsService } from './system-configuration-new.applications.service';
import {
  ApplicationPickerStatus,
  applicationDisplayName,
  availableApplications,
  isLegacyProductName,
} from './system-configuration-new.applications';
import {
  buildFileStorageList,
  collectControlIssues,
  completedStepKeysOf,
  displayValue,
  emptyStepCompletion,
  hasCloudMin,
  hasMountMin,
  hasSftpMin,
  isStepEnabledFor,
  isStorageStepBlocked,
  lockedStepKeysOf,
  markStepCompletedOn,
  stableList,
  transformSecretFields,
} from './system-configuration-new.helpers';
import { RptStepSelectEvent } from '../../shared/stepper/rpt-stepper.models';

@Component({
  selector: 'app-system-configuration-new',
  templateUrl: './system-configuration-new.component.html',
  styleUrl: './system-configuration-new.component.scss',
  standalone: false,
})
export class SystemConfigurationNewComponent implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly applicationsService = inject(SystemConfigApplicationsService);
  private readonly router = inject(Router);
  private readonly destroy$ = new Subject<void>();

  readonly appKeys = SYSTEM_CONFIG_APP_PICKER_KEYS;
  /** The application picker on step 1: waiting for the UAM lookup, failed (retry), or ready. */
  appStatus: ApplicationPickerStatus = 'loading';
  applications: RouApplication[] = [];
  /** Codes that already have a system configuration (hidden from the picker when creating). */
  usedCodes: string[] = [];

  readonly privileges = REPORTS_PRIVILEGES;
  readonly patterns = SYSTEM_CONFIG_PATTERNS;
  readonly limits = REPORT_LIMITS;
  readonly limitLabels = REPORT_LIMIT_LABELS;
  readonly scopeLabelKeys = REPORT_SCOPE_LABEL_KEYS;
  readonly databaseProviders = DATABASE_PROVIDERS;
  readonly i18n = SYSTEM_CONFIG_I18N;
  readonly steps = SYSTEM_CONFIG_STEPS;
  readonly stepKeys: readonly string[] = SYSTEM_CONFIG_STEPS.map((s) => s.key);
  readonly savedAtFormat = SAVED_AT_TIME_FORMAT;
  readonly emptyValue = EMPTY_VALUE;
  /** When the last draft save (the auto-save on "Next") succeeded; shown at the bottom of the step rail. */
  lastSavedAt: Date | null = null;
  private completedKeysCache: string[] = [];
  private lockedKeysCache: string[] = [];

  config = new SystemConfig();
  isLoading: boolean = false;
  modelkey: string | null = null;
  showPassword: { [key: string]: boolean } = {};
  isCreateTrue: boolean = true;
  isEditMode: boolean = false;
  @ViewChild('configForm') configForm!: NgForm;
  showDynamicFields: boolean = true;
  reportTemplateInput: string[] = [];
  reportTemplateOptions: string[] = REPORT_TEMPLATE_OPTIONS;
  connectionStatus!: boolean;
  hideAES = true;
  hideKeyPwd = true;
  hideDrmioUri = true;
  hideDbUri = true;
  hideAccessKey = true;
  hideSecretKey = true;
  hideSftpPwd = true;
  hideDremioPwd = true;
  hidSmtpPwd = true;
  hidMailgunPwd = true;
  // Track completion of each step
  stepCompletion = emptyStepCompletion();
  showSecret: Record<string, boolean> = { pemKey: false };
  pemCertName: string | null = null;
  sftp = new FileStorageInfo();
  cloud = new FileStorageInfo();
  mount = new FileStorageInfo();
  step = 0;
  selectedStorage = '';
  emailProvider = 'SMTP';
  selectedMailProvider: string | null = null;
  isMailProvider!: boolean;
  selectedFileStorageProviders: StorageProvider[] = [];
  providers = STORAGE_PROVIDERS;
  reportFormats = REPORT_FORMATS;
  reportTypes = REPORT_TYPES;
  isStorageProvider!: boolean;
  isReportType!: boolean;
  selectedReportType: string[] = [];
  isReportFormat!: boolean;
  selectedReportFormat: string[] = [];
  reportScope = REPORT_SCOPES;
  /** Fields the last metadata reload could not map, shown in the failure table. */
  failures: FailureConfig[] = [];
  constructor(
    private postService: PostService,
    private route: ActivatedRoute,
    private location: Location,
    private cdr: ChangeDetectorRef,
    private toaster: ToastService,
    private aesService: AesAlgorithmService
  ) {
    this.sftp = new FileStorageInfo();
    this.cloud = new FileStorageInfo();
    this.mount = new FileStorageInfo();
  }

  /** Translated text of a key below `reports.systemConfig`. */
  private t(key: string): string {
    return this.translate.instant(`${SYSTEM_CONFIG_I18N}.${key}`);
  }

  /** "<field> is required" / "Enter Valid <field>" with the field name translated (`fields.<field>`). */
  fieldError(kind: 'required' | 'invalid', field: string): string {
    return this.translate.instant(`${SYSTEM_CONFIG_I18N}.errors.${kind}`, { field: this.t(`fields.${field}`) });
  }

  /** Translated title of a selected storage provider; falls back to its raw title. */
  providerTitle(provider: StorageProvider): string {
    const option = this.providers.find(p => p.key === provider.key);
    return option ? this.translate.instant(option.titleKey) : provider.title;
  }

  /** The privilege that unlocks "Next"/"Save" (the screen saves a draft on every step): create or update. */
  get savePrivilege(): string {
    return this.modelkey ? REPORTS_PRIVILEGES.systemConfigSave : REPORTS_PRIVILEGES.systemConfigCreate;
  }

  ngOnInit(): void {
    this.modelkey = this.route.snapshot.paramMap.get('id');
    this.isCreateTrue = !this.modelkey;
    this.isEditMode = !!this.modelkey;
    if (!this.config.reportFormat) {
      this.isReportFormat = true;
    }
    if (!this.config.reportType) {
      this.isReportType = true;
    }
    this.loadApplications();
    this.getAesKey();
    setTimeout(() => this.cdr.detectChanges(), 0);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Loads the applications of the session organization (and, when creating, the ones already configured). */
  loadApplications(forceRefresh = false): void {
    this.appStatus = 'loading';
    this.applicationsService
      .load(this.isCreateTrue, forceRefresh)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (data) => {
          this.applications = data.applications;
          this.usedCodes = data.usedCodes;
          this.appStatus = 'ready';
        },
        error: () => {
          this.appStatus = 'error';
        },
      });
  }

  /** True when creating and every application of the organization already has a configuration (or it has none). */
  get noApplicationAvailable(): boolean {
    return this.isCreateTrue && this.appStatus === 'ready' && availableApplications(this.applications, this.usedCodes).length === 0;
  }

  /** Editing a configuration whose product name is not a UAM application code (free text from before the picker). */
  get isLegacyApplication(): boolean {
    return this.isEditMode && this.appStatus === 'ready' && isLegacyProductName(this.config.productName, this.applications);
  }

  /** The application as the read-only field shows it: "Name (CODE)", or the stored text when it is not a known code. */
  get applicationDisplay(): string {
    return applicationDisplayName(this.config.productName, this.applications);
  }

  /** Opens Access management > Applications (the empty state's link) inside the host app. */
  openApplicationsAdmin(event: Event): void {
    event.preventDefault();
    void this.router.navigateByUrl(APPLICATIONS_ADMIN_ROUTE);
  }
  getAesKey() {
    this.isLoading = true;
    this.postService.doPostPreToken(APIPath.PRETOKENIZE_AES, { id: '' }).subscribe((res: any) => {
      this.isLoading = false;
      if (res.success) {
        const { aesKey, key_index } = res.responseObject;
        // STORE AES CONTEXT
        this.aesService.setContext(aesKey, key_index);
        this.toaster.success(this.t('toasts.retrieve'), res?.message?.toString());
        if (this.modelkey) {
          this.systemConfigInq(this.modelkey);
        } else {
          this.cdr.detectChanges();
        }
      } else {
        this.toaster.error(this.t('toasts.apiOperationFailed'), res.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.apiOperationFailed'), err.errorMessage?.toString());
    })
  }
  onCancel() {
    this.location.back();
  }
  togglePasswordVisibility(field: string): void {
    this.showPassword[field] = !this.showPassword[field];
    this.cdr.detectChanges();
  }
  toggleSecret(key: keyof ReportConfiguration | 'pemKey') {
    this.showSecret[key] = !this.showSecret[key];
  }
  ReloadCustomFieldCollections() {
    this.isLoading = true;
    this.config.databaseConfig.databaseProvider = this.config.databaseProvider;
    this.postService.doPostMongoTest(APIPath.RELOAD_CUSTOMIZEDCOLLECTIONDATA, this.config.databaseConfig, "", "TEST").subscribe((response: any) => {
      this.connectionStatus = response.responseObject.connectionActive;
      this.isLoading = false;
      if (response.success) {
        this.config.collectionsFieldMetadataLoaded = true;
        this.failures = response.responseObject.failures ?? [];
        this.toaster.success(this.t('toasts.reloadCollectionsData'), response.message?.toString());
      } else {
        this.toaster.error(this.t('toasts.reloadCollectionsData'), response.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.connectivityCollectionsData'), err.errorMessage?.toString());
    })
  }
  DatabaseTestConnection() {
    this.isLoading = true;
    this.config.databaseConfig.databaseProvider = this.config.databaseProvider;
    this.postService.doPostMongoTest(APIPath.MONGO_TESTCONNECTION, this.config.databaseConfig, "", "TEST").subscribe((response: any) => {
      this.connectionStatus = response.responseObject.connectionActive;
      this.isLoading = false;
      if (response.responseObject.connectionActive && response.success) {
        this.config.databaseConnectionVerified = true;
        this.toaster.success(this.t('toasts.connectivityVerification'), response.message?.toString());
      } else {
        this.toaster.error(this.t('toasts.connectivityVerification'), response.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.connectivityVerification'), err.errorMessage?.toString());
    })
  }
  CloudTestConnection() {
    this.cloud.provider = StorageCategoryEnum.CLOUD;
    this.cloud.cloudVendorProvider = CloudVendorEnum.AWS_S3;
    this.isLoading = true;
    this.postService.doPost(APIPath.SYSTEM_CONFIG_TESTCONNECTION, this.cloud).subscribe((response) => {
      this.connectionStatus = response.responseObject.connectionActive;
      this.isLoading = false;
      if (response.responseObject.connectionActive) {
        this.config.cloudConnectionVerified = true;
        this.toaster.success(this.t('toasts.connectivityVerification'), response.message?.toString());
      } else {
        this.toaster.error(this.t('toasts.connectivityVerification'), response.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.connectivityVerification'), err.errorMessage?.toString());
    })
  }
  SFTPTestConnection() {
    this.sftp.provider = StorageCategoryEnum.SFTP;
    this.isLoading = true;
    this.postService.doPost(APIPath.SYSTEM_CONFIG_TESTCONNECTION, this.sftp).subscribe((response) => {
      this.connectionStatus = response.responseObject.connectionActive;
      this.isLoading = false;
      if (response.responseObject.connectionActive) {
        this.config.sftpConnectionVerified = true;
        this.toaster.success(this.t('toasts.connectivityVerification'), response.message?.toString());
      } else {
        this.toaster.error(this.t('toasts.connectivityVerification'), response.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.connectivityVerification'), err.errorMessage?.toString());
    })
  }
  MailTestConnection() {
    if (this.selectedMailProvider === 'SMTP') {
      this.config.mailConfig.provider = 'SMTP';
      this.config.mailConfig.auth = true;
      this.config.mailConfig.startTls = true;
      this.config.mailConfig.ssl = false;
    } else {
      this.config.mailConfig.provider = 'MAILGUN';
    }
    this.isLoading = true;
    this.postService.doPost(APIPath.SYSTEM_CONFIG_TESTCONNECTION, this.config.mailConfig).subscribe((response) => {
      this.connectionStatus = response.responseObject.connectionActive;
      this.isLoading = false;
      if (response.responseObject.connectionActive) {
        if (this.selectedMailProvider === 'SMTP') {
          this.config.smtpConnectionVerified = true;
        } if (this.selectedMailProvider === 'MAILGUN') {
          this.config.mailgunConnectionVerified = true;
        }
        this.toaster.success(this.t('toasts.connectivityVerification'), response.message?.toString());
      } else {
        this.toaster.error(this.t('toasts.connectivityVerification'), response.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.connectivityVerification'), err.errorMessage?.toString());
    })
  }
  onUploadPemKey(meta: ReportsMetadata) {
    this.config.databaseConfig.pemPrivateKey = meta;
  }
  onRemovedPemKey() {
    this.config.databaseConnectionVerified = false;
  }
  onRejectedPemKey(reason: string) {
    this.config.databaseConnectionVerified = false;
    this.toaster.error(this.t('toasts.rejected'), reason);
  }
  onUploadCollectionFieldMetaData(meta: ReportsMetadata) {
    this.config.databaseConfig.collectionFieldMetadata = meta;
  }
  onRemovedCollectionFieldMetaData() {
    this.config.databaseConfig.collectionFieldMetadata.filePath = '';
    this.config.collectionsFieldMetadataLoaded = false;
  }
  onRejectedCollectionFieldMetaData(reason: string) {
    this.toaster.error(this.t('toasts.rejected'), reason);
  }
  onUploadPemCertificate(meta: ReportsMetadata) {
    this.config.databaseConfig.pemCertificate = meta;
  }
  async systemConfigInq(id: string): Promise<void> {
    this.isLoading = true;
    const keyIndex = this.aesService.getKeyIndex();
    if (!keyIndex) {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.securityError'), this.t('toasts.encryptionKeyUnavailable'));
      return;
    }
    this.postService
      .doPostInqWithEncryption(APIPath.SYSTEM_CONFIGURATION_INQ, id, keyIndex)
      .subscribe({
        next: async (res: any) => {
          this.isLoading = false;
          if (!res?.success || !res.responseObject) {
            this.toaster.error(
              this.t('toasts.apiOperationFailed'),
              res?.message ?? this.t('toasts.unableToFetch')
            );
            return;
          }
          this.config = res.responseObject;
          // Decrypt after validation
          await this.decryptSensitiveFields();
          // Safe post-processing
          this.initializeProviders();
          this.initializeSteps();
          this.toaster.success(this.t('toasts.retrieveSuccessful'), res.message);
        },
        error: (err) => {
          this.isLoading = false;
          this.toaster.error(
            this.t('toasts.apiOperationFailed'),
            err?.errorMessage ?? this.t('toasts.unexpectedError')
          );
        }
      });
  }

  private async decryptSensitiveFields() {
    const aesKey = this.aesService.getAesKey();
    if (!aesKey) {
      return;
    }
    await transformSecretFields(this.config, (value) => this.aesService.decryptAESGCM(value, aesKey));
  }

  private initializeProviders() {
    if (!this.config.databaseConfig) {
      this.config.databaseConfig = new DatabaseConfig();
    }
    if (!this.config.mailConfig) {
      this.config.mailConfig = new MailConfig();
    }
    if (!this.config?.fileStorageInfo?.length) {
      this.config.fileStorageInfo = [];
    }
    this.sftp =
      this.config.fileStorageInfo.find(f => f.provider === 'SFTP')
      ?? new FileStorageInfo();
    this.cloud =
      this.config.fileStorageInfo.find(f => f.provider === 'CLOUD')
      ?? new FileStorageInfo();
    this.mount =
      this.config.fileStorageInfo.find(f => f.provider === 'MOUNT')
      ?? new FileStorageInfo();
    this.config.fileStorageInfo.forEach((ele) => {
      if (!ele?.provider) return;
      const provider = this.providers.find(p => p.key === ele.provider);
      if (provider) {
        this.toggleFileStorageProvider(provider);
        this.isSelected(ele.provider);
      }
    });
    this.selectedReportFormat = this.config.reportFormat;
    this.selectedReportType = this.config.reportType;
    if (this.config?.mailProvider) {
      this.selectMailProvider(this.config.mailProvider);
    }
    if (!this.config.reportFormat) {
      this.isReportFormat = true;
    }
    if (!this.config.reportType) {
      this.isReportType = true;
    }
  }


  private initializeSteps() {
    for (let i = 0; i <= (this.config.stepsCompleted ?? 0); i++) {
      this.markStepCompleted(i);
    }
    if (!this.config.cloudConnectionVerified) {
      this.config.cloudConnectionVerified = false;
    }
    if (!this.config.sftpConnectionVerified) {
      this.config.sftpConnectionVerified = false;
    }
    if (!this.config.smtpConnectionVerified) {
      this.config.smtpConnectionVerified = false;
    }
    if (!this.config.mailgunConnectionVerified) {
      this.config.mailgunConnectionVerified = false;
    }
    if (!this.config.mailProvider) {
      this.isMailProvider = false;
    }
  }
  hasCloudMin(v: Partial<FileStorageInfo> | null | undefined) {
    return hasCloudMin(v);
  }
  hasSftpMin(v: Partial<FileStorageInfo> | null | undefined) {
    return hasSftpMin(v);
  }
  hasMountMin(v: Partial<FileStorageInfo> | null | undefined) {
    return hasMountMin(v);
  }
  buildFileStorageArray(sftpInfo: FileStorageInfo, cloudInfo: FileStorageInfo, mountInfo: FileStorageInfo | null) {
    return buildFileStorageList(sftpInfo, cloudInfo, mountInfo);
  }
  /** Derive storageProvider[] from fileStorageInfo[] */
  deriveProviders(fileStorageInfo: FileStorageInfo[]): StorageCategoryEnum[] {
    return Array.from(new Set((fileStorageInfo || []).map(f => f.storageProvider))) as StorageCategoryEnum[];
  }
  async save(finalSubmit: boolean): Promise<void> {
    try {
      this.isLoading = true;
      const payload = await this.preparePayload(finalSubmit);
      if (!payload) return;
      const endpoint = this.modelkey
        ? APIPath.SYSTEM_CONFIGURATION_UPD
        : APIPath.SYSTEM_CONFIGURATION_CRE;
      this.submitConfiguration(endpoint, payload, finalSubmit);
    } catch (e) {
      this.toaster.error(this.t('toasts.saveFailed'), this.t('toasts.unexpectedError'));
    } finally {
      this.isLoading = false;
    }
  }
  private async preparePayload(finalSubmit: boolean): Promise<SystemConfig | null> {
    this.config.databaseConfig.useEncryption = true;
    await this.encryptSensitiveFields();
    this.config.mailProvider = this.selectedMailProvider as MailProvidersEnum;
    this.config.storageProvider = this.selectedFileStorageProviders.map(
      p => p.key as StorageCategoryEnum
    );
    this.config.fileStorageInfo = this.buildFileStorageArray(
      this.sftp,
      this.cloud,
      this.mount ? { ...this.mount, provider: 'MOUNT' } : null
    );
    this.config.reportFormat = this.selectedReportFormat;
    this.config.reportType = ["GENERAL"];
    this.config.stepsCompleted = this.step;
    this.config.businessTimeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    return this.config;
  }
  private submitConfiguration(
    endpoint: APIPath,
    payload: SystemConfig,
    finalSubmit: boolean
  ) {
    const keyIndex = this.aesService.getKeyIndex()!;
    if (!keyIndex) {
      this.toaster.error(this.t('toasts.securityError'), this.t('toasts.encryptionKeyUnavailable'));
      return;
    }
    const action = 'FINAL_SUBMIT'
    this.postService
      .doPostAutoSaveWithEncryption(endpoint, payload, action, keyIndex)
      .subscribe({
        next: res => this.handleSaveSuccess(res, finalSubmit),
        error: err => this.handleSaveError(err)
      });
  }
  private handleSaveSuccess(res: any, finalSubmit: boolean): void {
    if (!res?.success) {
      this.toaster.error(this.t('toasts.operationFailed'), res?.message);
      return;
    }
    this.toaster.success(
      finalSubmit ? this.t('toasts.savedSuccessfully') : this.t('toasts.draftSaved'),
      res.message
    );
    if (!finalSubmit) {
      this.lastSavedAt = new Date();
    }
    if (finalSubmit) {
      this.location.back();
    }
  }
  private handleSaveError(err: any): void {
    this.toaster.error(
      this.t('toasts.apiError'),
      err?.errorMessage || this.t('toasts.unableToSave')
    );
  }
  private async encryptSensitiveFields(): Promise<void> {
    const aesKey = this.aesService.getAesKey();
    if (!aesKey) {
      throw new Error('AES key not available. Encryption aborted.');
    }
    await transformSecretFields(this.config, (value) => this.aesService.encryptAESGCM(value, aesKey));
  }
  includesProvider = (p: StorageCategoryEnum | 'CLOUD' | 'SFTP' | 'MOUNT') =>
    (this.config?.storageProvider ?? []).some(v => v === p || v?.toString() === p);
  cancel() {
    this.location.back();
  }
  selectStorage(type: string) {
    this.selectedStorage = type;
  }
  selectMailProvider(provider: string) {
    this.isMailProvider = true
    this.selectedMailProvider = provider;
    if (!this.selectedMailProvider) {
      this.isMailProvider = false;
      this.config.smtpConnectionVerified = true;
      this.config.mailgunConnectionVerified = true;
    }
  }
  toggleFileStorageProvider(provider: StorageProvider) {
    this.isStorageProvider = true;
    const existing = this.selectedFileStorageProviders.find(p => p.key === provider.key);
    if (existing)
      this.selectedFileStorageProviders = this.selectedFileStorageProviders.filter(p => p.key !== provider.key);
    else
      this.selectedFileStorageProviders.push(provider);
    if (this.selectedFileStorageProviders.length === 0) {
      this.isStorageProvider = false;
    }
    if (provider.key === 'CLOUD') {
      this.config.cloudConnectionVerified = this.hasProvider(provider.key);
    }
    if (provider.key === 'SFTP') {
      this.config.sftpConnectionVerified = this.hasProvider(provider.key);
    }
  }
  isSelected(key: string) {
    return this.selectedFileStorageProviders.some(p => p.key === key);
  }
  getProviderClasses(provider: StorageProvider) {
    return {
      active: this.isSelected(provider.key),
      [provider.colorClass]: this.isSelected(provider.key)
    };
  }
  onRemovedPemCertificate() {
    this.config.databaseConnectionVerified = false;
  }
  onRejectedPemCertificate(reason: string) {
    this.config.databaseConnectionVerified = false;
    this.toaster.error(this.t('toasts.rejected'), reason);
  }
  isStepEnabled(stepNumber: number): boolean {
    return isStepEnabledFor(this.stepCompletion, stepNumber);
  }

  nextStep() {
    this.save(false);
    this.markStepCompleted(this.step);
    if (this.step < SYSTEM_CONFIG_STEP_COUNT && this.isStepEnabled(this.step)) {
      this.step++;
    }
    this.handleStepFlags(this.step);
  }
  prevStep() {
    if (this.step > 0) this.step--;
    this.handleStepFlags(this.step);
  }
  /** A non-secret value as the review summary shows it (a dash when not set). */
  display(value: unknown): string {
    return displayValue(value, EMPTY_VALUE);
  }

  /** Whether a report format is selected (the list may be missing on a stored configuration). */
  isFormatSelected(key: string): boolean {
    return !!this.selectedReportFormat?.includes(key);
  }

  /** Number of selected report formats. */
  selectedFormatCount(): number {
    return this.selectedReportFormat?.length ?? 0;
  }

  /** File name of an uploaded attachment (empty when nothing is attached). */
  fileNameOf(meta: ReportsMetadata | null | undefined): string {
    return meta?.fileName ?? '';
  }

  /** The step rail asked for another step; the same rules as the review's "Edit" links apply. */
  onStepSelect(event: RptStepSelectEvent): void {
    this.goToStep(event.index);
  }

  /** The step being shown (title and description of the card). */
  get currentStep(): SystemConfigStep {
    return SYSTEM_CONFIG_STEPS[this.step] ?? SYSTEM_CONFIG_STEPS[0];
  }

  /** Keys of the finished steps, for the step rail (same array instance while nothing changes). */
  get completedStepKeys(): string[] {
    this.completedKeysCache = stableList(this.completedKeysCache, completedStepKeysOf(this.stepCompletion, this.stepKeys, STEP_DONE_FLAGS));
    return this.completedKeysCache;
  }

  /** Keys of the steps `goToStep` would refuse, so the rail never offers them. */
  get lockedStepKeys(): string[] {
    this.lockedKeysCache = stableList(this.lockedKeysCache, lockedStepKeysOf(this.stepKeys, this.step, (i) => this.isStepEnabled(i)));
    return this.lockedKeysCache;
  }

  /**
   * Why "Next" is disabled, as one translated line (empty when it is enabled): the required fields still empty, the
   * fields with an invalid value, and the step's own condition (connection test, metadata, provider, format).
   */
  nextBlockedReason(): string {
    if (!this.isNextDisabled()) {
      return '';
    }
    const reasons: string[] = [];
    const separator: string = this.translate.instant(NEXT_BLOCKED_KEYS.listSeparator);
    const names = (keys: string[]): string => keys.map((k) => this.translate.instant(k)).join(separator);
    const issues = collectControlIssues(this.configForm?.form?.controls ?? {}, SYSTEM_CONFIG_CONTROL_LABEL_KEYS);
    if (issues.missing.length) {
      reasons.push(this.translate.instant(NEXT_BLOCKED_KEYS.fillIn, { fields: names(issues.missing) }));
    }
    if (issues.invalid.length) {
      reasons.push(this.translate.instant(NEXT_BLOCKED_KEYS.fix, { fields: names(issues.invalid) }));
    }
    const stepReason = this.stepBlockedReasonKey();
    if (stepReason) {
      reasons.push(this.translate.instant(stepReason));
    }
    if (!reasons.length) {
      reasons.push(this.translate.instant(NEXT_BLOCKED_KEYS.generic));
    }
    return reasons.join(NEXT_BLOCKED_REASON_SEPARATOR);
  }

  /** The step-specific condition (not a form field) that blocks "Next", as a translation key. */
  private stepBlockedReasonKey(): string | null {
    switch (this.step) {
      case 1:
        if (!this.config?.databaseConnectionVerified) return NEXT_BLOCKED_KEYS.testDatabase;
        if (!this.config?.databaseConfig?.collectionFieldMetadata) return NEXT_BLOCKED_KEYS.uploadMetadata;
        if (!this.config?.collectionsFieldMetadataLoaded) return NEXT_BLOCKED_KEYS.reloadMetadata;
        return null;
      case 2:
        if (!this.selectedFileStorageProviders.length) return NEXT_BLOCKED_KEYS.selectStorage;
        return isStorageStepBlocked(
          this.isStorageProvider,
          this.isSelected('CLOUD'),
          this.isSelected('SFTP'),
          this.config?.cloudConnectionVerified,
          this.config?.sftpConnectionVerified,
        ) ? NEXT_BLOCKED_KEYS.testStorage : null;
      case 3:
        return this.selectedReportFormat?.length ? null : NEXT_BLOCKED_KEYS.selectFormat;
      default:
        return null;
    }
  }

  goToStep(num: number): void {
    if (!this.isStepEnabled(num)) return;
    this.step = num;
    this.handleStepFlags(num);
  }
  handleStepFlags(step: number): void {
    switch (step) {
      case 2:
        this.isStorageProvider = this.selectedFileStorageProviders.length > 0 ? true : false;
        break;
      default:
        break;
    }
  }
  markStepCompleted(stepNumber: number): void {
    markStepCompletedOn(this.stepCompletion, stepNumber);
  }
  /** True on the last (review) step. */
  get isReviewStep(): boolean {
    return this.step === REVIEW_STEP;
  }
  // Get current progress percentage
  get progressPercentage(): number {
    return (this.step / SYSTEM_CONFIG_STEP_COUNT) * 100;
  }
  getGradient(): string {
    return 'linear-gradient(90deg, #16a34a 0%, #22c55e 50%, #4ade80 100%)';
  }
  hasProvider(key: string): boolean {
    return this.selectedFileStorageProviders.some(
      (provider: StorageProvider) => provider.key === key
    );
  }
  onDatabaseConfigChange() {
    this.config.databaseConnectionVerified = false;
  }
  CloudConfigChange() {
    this.config.cloudConnectionVerified = false;
  }
  sftpConfigChange() {
    this.config.sftpConnectionVerified = false;
  }
  mailConfigChange() {
    if (this.selectedMailProvider === 'MAILGUN') {
      this.config.mailgunConnectionVerified = false;
    }
    if (this.selectedMailProvider === 'SMTP') {
      this.config.smtpConnectionVerified = false;
    }
  }
  isNextDisabled(): boolean {
    if (this.configForm?.form?.invalid) {
      return true;
    }
    switch (this.step) {
      case 1: {
        return (
          !this.config?.databaseConnectionVerified ||
          !this.config?.databaseConfig?.collectionFieldMetadata ||
          !this.config?.collectionsFieldMetadataLoaded
        );
      }
      case 2:
        return isStorageStepBlocked(
          this.isStorageProvider,
          this.isSelected('CLOUD'),
          this.isSelected('SFTP'),
          this.config?.cloudConnectionVerified,
          this.config?.sftpConnectionVerified,
        );
      case 3: {
        const hasReportFormat =
          Array.isArray(this.selectedReportFormat) &&
          this.selectedReportFormat.length > 0;
        this.isReportFormat = !hasReportFormat;
        return !(hasReportFormat);
      }
      default:
        return false;
    }
  }
  selectReportTypes(reportType: { key: string }): void {
    this.isReportType = false;
    const key = reportType.key;
    if (!Array.isArray(this.selectedReportType)) {
      this.selectedReportType = [];
    }
    const index = this.selectedReportType.indexOf(key);
    if (index > -1) {
      this.selectedReportType.splice(index, 1);
    } else {
      this.selectedReportType.push(key);
    }
    if (this.selectedReportType.length === 0) {
      this.isReportType = true;
    }
  }

  getReportTypeClasses(reportType: { key: string; colorClass?: string }) {
    const isSelected = this.selectedReportType?.includes(reportType.key);
    return {
      active: isSelected,
      [reportType.colorClass ?? '']: isSelected
    };
  }
  selectReportFormats(formatKey: string): void {
    this.isReportFormat = false;
    if (!Array.isArray(this.selectedReportFormat)) {
      this.selectedReportFormat = [];
    }
    const index = this.selectedReportFormat.indexOf(formatKey);
    if (index > -1) {
      this.selectedReportFormat.splice(index, 1);
    } else {
      this.selectedReportFormat.push(formatKey);
    }
    if (this.selectedReportFormat.length === 0) {
      this.isReportFormat = true;
    }
  }
  getReportFormatClasses(reportFormat: { key: string }) {
    const isSelected = this.selectedReportFormat?.includes(reportFormat.key);
    return {
      active: isSelected
    };
  }
  fetchMerchantDetails() {
    const obj = {
      "merchantConfigEndpoint": this.config.merchantConfigEndpoint,
      "authToken": this.config.authToken
    }
    this.postService.doPost(APIPath.FETCH_MERCHANT_DETAILS, obj).subscribe(() => {
    }, () => {
    })
  }
}

export interface FailureConfig {
  collection: string;
  field: string;
  reason: string;
}
