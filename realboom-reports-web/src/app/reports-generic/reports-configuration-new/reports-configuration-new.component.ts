import { Component, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { NgForm } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Subscription } from 'rxjs';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Location } from '@angular/common';
import { PostService } from '../../shared/service/post.service';
import { CommonReqObjectVo, deliveryChannelEnum, HeaderOption, JoinConfig, MultiCollectionHeaderColumns, ReportConfiguration, reportFormatEnum, ReportGenType, ReportSpecifications, ReportTemplate, SearchFilterRequest } from '../../shared/model';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import {
  RC_ACQUIRING_TYPES, RC_ALL_TXN_TYPES, RC_CARD_NETWORKS, RC_CRON_SCHEDULES, RC_CRON_EXAMPLE, RC_DAY_OF_MONTH_OPTIONS, RC_DAY_OF_WEEK_OPTIONS,
  RC_DEFAULT_AVAILABLE_COLUMNS, RC_DEFAULT_FILE_EXTENSION, RC_DELIVERY_CHANNEL, RC_DETAILED_TXN_TYPES, RC_DEVICE_CHANNELS,
  RC_EXECUTION_MODES, RC_FIELD_TYPE_OPTIONS, RC_FILE_EXTENSIONS, RC_FREQUENCY_OPTIONS, RC_LAST_STEP, RC_LUCKYSHEET_POLL,
  RC_MERCHANT_SELECTION_TYPES, RC_NETWORKS, RC_OPERATORS_BY_FIELD_TYPE, RC_PAYMENT_NETWORKS, RC_PREVIEW_KEYS, RC_REPORT_FORMATS,
  RC_REPORT_TYPES, RC_RULE_STATUSES, RC_RULE_TYPES, RC_SETTLEMENT_TYPES, RC_STORAGE_OPTIONS, RC_SUMMARY_TXN_TYPES,
  RC_TEMPLATE_SEARCH, RC_TOAST_KEYS as T, RC_TRANSACTION_TYPES, RcOperatorOption, RcOptionCard,
  RC_CONTROL_LABEL_KEYS, RC_EMPTY_VALUE, RC_FORMATS_STATE_KEYS, RC_MERCHANT_SELECTION_LABEL_KEYS, RC_NEXT_BLOCKED_KEYS,
  RC_NEXT_BLOCKED_SEPARATOR, RC_REPORT_TYPE_LABEL_KEYS, RC_REVIEW_KEYS, RC_REVIEW_STEP, RC_SAVED_AT_TIME_FORMAT,
  RC_SCHEDULE_LABEL_KEYS, RC_SCHEDULE_SUMMARY_KEYS, RC_SCOPE_KEYS, RC_SCOPE_OPTIONS, RC_SYSTEM_CONFIG_ROUTE,
  RC_WIZARD_STEPS, RC_WIZARD_TEXT_KEYS, RcFormatsStatus, RcReportScope, RcWizardStep,
} from './reports-configuration-new.constants';
import {
  areTransactionRulesInvalidFor, convertTimeStringToDate as toTimeDate, filterFieldMap, formatTime24FromDate as toTime24,
  groupColumnsByCollection, isValidCronExpression, normalizeCronInput, pickFlaggedFieldLabels,
  resolveDateFieldType as resolveDateType, safeSplitCsvLine as splitCsvLine, transformFilter as transformFilterValue,
  fromDateInputValue, fromDateTimeInputValue, fromTimeInputValue, toDateInputValue, toDateTimeInputValue, toTimeInputValue,
  toggleSelection, collectControlIssues, completedStepKeysOf, displayValue, lockedStepKeysOf, scheduleTimeText, scopeOf,
  stableList,
} from './reports-configuration-new.helpers';
import { RptStepSelectEvent } from '../../shared/stepper/rpt-stepper.models';
import { CdkDragDrop, moveItemInArray } from '@angular/cdk/drag-drop';
import { APIPath } from '../../shared/api-enum';
import { forkJoin, map, } from 'rxjs';
import { ToastService } from '../../shared/service/toast.service';
import saveAs from 'file-saver';
import { LoaderService } from '../../shared/service/loader.service';
import { HttpClient } from '@angular/common/http';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import LuckyExcel from 'luckyexcel';
import { LuckysheetLoaderService } from '../report-preview/luckysheet-loader.service';
@Component({
  selector: 'app-reports-configuration-new',
  templateUrl: './reports-configuration-new.component.html',
  styleUrl: './reports-configuration-new.component.scss',
  standalone: false
})
export class ReportsConfigurationNewComponent implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly subscriptions = new Subscription();
  /** Privilege codes the template wraps its actions with. */
  readonly privileges = REPORTS_PRIVILEGES;
  private readonly router = inject(Router);
  /** The template-driven form (validity of the current step, field names for the "why is Next disabled" line). */
  @ViewChild('configForm') configForm?: NgForm;

  /* ---- Wizard (vertical stepper) ---- */
  readonly steps: readonly RcWizardStep[] = RC_WIZARD_STEPS;
  readonly stepKeys: readonly string[] = RC_WIZARD_STEPS.map((s) => s.key);
  readonly reviewStep = RC_REVIEW_STEP;
  readonly wizardText = RC_WIZARD_TEXT_KEYS;
  readonly formatsStateKeys = RC_FORMATS_STATE_KEYS;
  readonly scopeOptions = RC_SCOPE_OPTIONS;
  readonly scopeKeys = RC_SCOPE_KEYS;
  readonly merchantSelectionLabelKeys = RC_MERCHANT_SELECTION_LABEL_KEYS;
  readonly reportTypeLabelKeys = RC_REPORT_TYPE_LABEL_KEYS;
  readonly scheduleLabelKeys = RC_SCHEDULE_LABEL_KEYS;
  readonly reviewKeys = RC_REVIEW_KEYS;
  readonly emptyValue = RC_EMPTY_VALUE;
  readonly savedAtFormat = RC_SAVED_AT_TIME_FORMAT;
  /** Report formats of the application (from its System configuration): drives the empty state of step 1. */
  formatsStatus: RcFormatsStatus = 'idle';
  /** Steps on which the user pressed "Next" (or "Save") while it was blocked: every error of that step is shown. */
  attemptedSteps: boolean[] = [];
  /** When the last draft save (the auto-save on "Next") succeeded; shown at the bottom of the step rail. */
  lastSavedAt: Date | null = null;
  private completedKeysCache: string[] = [];
  private lockedKeysCache: string[] = [];
  /** Sample cron expression shown in the cron help text. */
  readonly cronExample = RC_CRON_EXAMPLE;
  removable = true;
  selectable = true;
  ccEmail!: string;
  toEmail!: string;
  modelkey: string | null = null;
  productInfo!: Array<any>;
  sourceCollections: string[][] = [];
  fieldNames: string[][] = [];
  customizedFieldNames: Array<Record<string, string>> = [];
  customizedColumnsWithDate: Array<Record<string, string>> = [];
  customizedColumnsWithDecimal: Array<Record<string, string>> = [];
  reportTemplates: ReportTemplate[][] = [];
  isLoading = false;
  isEditMode = false;
  useTls = false;
  cronInvalid: boolean[] = [];
  cronHumanized = '';
  showSecret: Record<string, boolean> = { pemKey: false };
  pemCertName: string | null = null;
  transactionRules: any[] = [];
  reportFrequencyOptions = RC_FREQUENCY_OPTIONS;
  reportFormatEnum = reportFormatEnum;
  deliveryChannelEnum = deliveryChannelEnum;
  ReportGenType = ReportGenType;
  config = new ReportConfiguration();
  enableCollection!: boolean;
  enableFields!: boolean;
  Networks = RC_CARD_NETWORKS;
  transactionTypes = RC_TRANSACTION_TYPES;
  types = RC_RULE_TYPES;
  detailedtxntypes = RC_DETAILED_TXN_TYPES;
  summaryTxnTypes = RC_SUMMARY_TXN_TYPES;
  status = RC_RULE_STATUSES;
  merchantSelectionType = RC_MERCHANT_SELECTION_TYPES;
  availableColumns: string[][] = [];
  selectedReportFormat: string[] = [];
  isReportFormat: boolean[] = [];
  selectedSchedulesCron: string[] = [];
  isScheduleCron: boolean[] = [];
  isDeliveryOptions: boolean[] = [];
  isStorageOptions: boolean[] = [];
  selectedDeliveryOption: string[] = [];
  selectedStorageOption: string[] = [];
  selectedReportType: string[] = [];
  isReportType: boolean[] = [];
  isliveReport: boolean[] = [];
  step = 0;
  stepCompletion: {
    systemConfig: boolean[],
    dataSource: boolean[],
    storage: boolean[],
    email: boolean[],
    reviewandsave: boolean[],
  } = {
      systemConfig: [],
      dataSource: [],
      storage: [],
      email: [],
      reviewandsave: [],
    };

  ruleAdded: boolean[] = [];
  rules: any[] = [];
  storageOptions = RC_STORAGE_OPTIONS;
  reportCronSChedule = RC_CRON_SCHEDULES;
  reportFormats = RC_REPORT_FORMATS;
  reportTypes = RC_REPORT_TYPES;
  activeReportSpec: any = null;
  activeReportIndex: number = 0;
  dayofweekOptions = RC_DAY_OF_WEEK_OPTIONS;
  dayofmonthOptions = RC_DAY_OF_MONTH_OPTIONS;
  paymentNetworksOptions = RC_PAYMENT_NETWORKS;
  pdfPreviewUrl: Array<SafeResourceUrl | null> = [];
  excelPreviewHtml!: any;
  filteredFieldNames: string[][] = [];
  filteredDateFields: string[][] = [];
  filteredCollections: string[][] = [];
  FiltersDataSource!: SearchFilterRequest[][];
  MapFilterDataSource = new Array<any>();
  fieldTypeOptions = RC_FIELD_TYPE_OPTIONS;
  searchText: string[] = [];
  filteredCustomFields: any[] = [];
  baseFieldNames: Record<number, Record<string, string>> = {};          // base fields per spec index
  joinFieldNames: Record<number, Record<number, Record<string, string>>> = {}; // join fields per spec index + join row
  operatorOptionsByFieldType = RC_OPERATORS_BY_FIELD_TYPE;
  filteredFilterFieldNames: HeaderOption[][] = [];
  deliveryChannel!: any;
  filteredDeliveryOptions: RcOptionCard[] = [];
  filteredStorageOptions: RcOptionCard[] = [];
  filteredreportFomats: RcOptionCard[] = [];
  filteredreportTypes: RcOptionCard[] = [];
  networks = RC_NETWORKS;
  deviceChannels = RC_DEVICE_CHANNELS;
  acquiringTypes = RC_ACQUIRING_TYPES;
  settlementTypes = RC_SETTLEMENT_TYPES;
  txnTypes = RC_ALL_TXN_TYPES;
  multiSourceCollection: string[] = [];
  unfilteredFieldMetaByIndex: { [index: number]: any[] } = {};
  customizedSensitiveColumns: string[] = [];
  maxAllowedHeaderCountForPdf!: number;
  maxAllowedHeaderCountForXLSX!: number;
  filteredBaseFields: Record<number, Record<string, string>> = {};
  searchTextBase: Record<number, string> = {};
  filteredJoinFields: Record<number, Record<number, Record<string, string>>> = {};
  searchTextJoin: Record<number, Record<number, string>> = {};
  /** Luckysheet is a global script that a federated remote cannot take from angular.json: it is loaded on first use. */
  private readonly luckysheetLoader = inject(LuckysheetLoaderService);
  /** Short, non-blocking notices (a duplicate e-mail recipient). */
  private readonly notifier = inject(RouNotificationService);
  constructor(private postService: PostService, public route: ActivatedRoute, private location: Location, private sanitizer: DomSanitizer,
    private toaster: ToastService, private loader: LoaderService, private http: HttpClient) {
  }
  ngOnInit(): void {
    this.modelkey = this.route.snapshot.paramMap.get('id');
    this.isEditMode = !!this.modelkey;
    this.subscriptions.add(this.route.queryParams.subscribe((params: any) => {
      const productName = params['productName'];
      this.config.productName = productName;
      if (productName) {
        this.getReportFormats();
        this.getProductNames();
        // this.getDeliveryChannels(this.config.productName);
        this.getStorageChannels(this.config.productName);
      }
    }));
    if (!this.modelkey && this.config.productName) {
      this.addReports();
      this.selectReportTypes('GENERAL', 0);
    }
    if (this.modelkey) {
      this.reportConfigInq(this.modelkey);
      this.enableFields = true;
    }
  }
  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
    this.luckysheetLoader.release();
  }
  /** Translates a key at call time (toast titles / messages). */
  private tr(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }
  /** Privilege that unlocks saving: create for a new configuration, update when editing one. */
  get savePrivilege(): string {
    return this.isEditMode ? REPORTS_PRIVILEGES.configSave : REPORTS_PRIVILEGES.configCreate;
  }
  /** True when the user may save (template buttons use the directive; this is for the TS paths). */
  get canSave(): boolean {
    return this.access.can(this.savePrivilege);
  }
  isSelected(key: string) {
    return this.reportFormats.some(p => p.key === key);
  }
  getProductNames(): void {
    this.startLoading();
    this.fetchProductNames().subscribe({
      next: (products) => this.handleProductNamesSuccess(products),
      error: (err) => this.handleProductNamesError(err)
    });
  }
  private fetchProductNames() {
    return this.postService.getAllData(APIPath.SYSTEM_FILTERED_PRODUCTNAMES).pipe(
      map((res: any) => {
        if (!res?.success) {
          throw new Error(res?.message ?? this.tr(T.productNamesFetchFailed));
        }
        return res.responseObject;
      })
    );
  }
  private handleProductNamesSuccess(productNames: any[]): void {
    this.stopLoading();
    this.productInfo = productNames ?? [];
    this.toaster.success(this.tr(T.retrieve), this.tr(T.productNamesLoaded));
  }
  private handleProductNamesError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.message ?? err?.errorMessage ?? this.tr(T.productNamesUnable)
    );
  }
  getReportFormats(): void {
    this.formatsStatus = 'loading';
    this.startLoading();
    this.fetchReportFormats(this.config.productName)
      .subscribe({
        next: (formatsInfo) => this.handleReportFormats(formatsInfo),
        error: (err) => this.handleReportFormatsError(err)
      });
  }
  private fetchReportFormats(productName: string) {
    return this.postService.doPost(
      APIPath.REPORTS_CONFIGURATION_REPORTFORMATS,
      { productName }
    ).pipe(
      map((res: any) => {
        if (!res?.success) {
          throw new Error(res?.message ?? this.tr(T.invalidResponse));
        }
        // An application without a System configuration answers with no formats: that is the empty state, not an error.
        return Array.isArray(res.responseObject) ? res.responseObject : [];
      })
    );
  }
  private handleReportFormats(formatsInfo: any[]): void {
    this.stopLoading();
    const config = formatsInfo?.[0] ?? {};
    this.filteredreportFomats = this.filterByKeys(
      this.reportFormats,
      config.reportFormat
    );
    this.filteredreportTypes = this.filterByKeys(
      this.reportTypes,
      config.reportType
    );
    this.maxAllowedHeaderCountForPdf = config.maxAllowedHeaderCountForPdf;
    this.maxAllowedHeaderCountForXLSX = config.maxAllowedHeaderCountForXlsx;
    this.formatsStatus = this.filteredreportFomats.length ? 'ready' : 'empty';
    if (this.formatsStatus === 'ready') {
      this.toaster.success(this.tr(T.retrieve), this.tr(T.reportFormatsLoaded));
    }
  }
  private filterByKeys(options: ReadonlyArray<RcOptionCard>, allowedKeys: string[] | null | undefined): RcOptionCard[] {
    const allowed = Array.isArray(allowedKeys) ? allowedKeys : [];
    return options.filter(opt => allowed.includes(opt.key));
  }
  private handleReportFormatsError(err: any): void {
    this.formatsStatus = 'error';
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.message ?? err?.errorMessage ?? this.tr(T.reportFormatsFailed)
    );
  }
  getReportTemplates(reportFormat: any, index: number): void {
    this.startLoading();
    this.loader.show();
    const requestBody = this.buildTemplateSearchRequest(reportFormat);
    this.postService
      .doPostGetAllWithSearch(
        APIPath.REPORTS_TEMPLATE_CONFIGURATION_SEARCH,
        RC_TEMPLATE_SEARCH.page,
        RC_TEMPLATE_SEARCH.size,
        requestBody
      )
      .subscribe({
        next: (res) => this.handleReportTemplateResponse(res, index),
        error: (err) => this.handleReportTemplateError(err)
      });
  }
  private buildTemplateSearchRequest(reportFormat: any): any {
    const formatValue =
      typeof reportFormat === 'object'
        ? reportFormat?.key ?? ''
        : reportFormat ?? '';
    return {
      page: RC_TEMPLATE_SEARCH.page,
      size: RC_TEMPLATE_SEARCH.requestSize,
      sortField: RC_TEMPLATE_SEARCH.sortField,
      sortOrder: RC_TEMPLATE_SEARCH.sortOrder,
      searchAfter: null,
      requestObject: {
        group: {
          criteria1: 0,
          group: [
            {
              criteria1: 0,
              group: [
                {
                  field: 'productName',
                  operator: 'EQUAL',
                  value: this.config.productName
                },
                {
                  field: 'reportFormat',
                  operator: 'EQUAL',
                  value: formatValue
                }
              ]
            }
          ]
        }
      }
    };
  }
  private handleReportTemplateResponse(res: any, index: number): void {
    this.stopLoading();
    this.loader.hide();
    if (!res?.success || !res?.responseObject?.records?.length) {
      this.toaster.error(
        this.tr(T.apiFailed),
        res?.message ?? this.tr(T.noTemplates)
      );
      return;
    }
    const records = res.responseObject.records;
    this.reportTemplates[index] = records;
    this.config.reportSpecifications[index].templateCode =
      records[0].templateCode;
    this.toaster.success(this.tr(T.retrieve), res.message?.toString());
  }
  private handleReportTemplateError(err: any): void {
    this.stopLoading();
    this.loader.hide();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.templatesFailed)
    );
  }
  getSourceCollections(productName: string, index: number): void {
    this.startLoading();
    this.fetchSourceCollectionsforProduct(productName).subscribe({
      next: (res) => this.handleSourceCollectionsResponse(res, index),
      error: (err) => this.handleSourceCollectionsError(err)
    });
  }
  private fetchSourceCollectionsforProduct(productName: string) {
    return this.postService.doPostTestConnection(
      APIPath.MONGO_TESTCONNECTION,
      productName,
      '',
      'COLLECTIONS'
    );
  }
  private handleSourceCollectionsResponse(res: any, index: number): void {
    this.stopLoading();
    if (!res?.success || !res?.responseObject?.collections) {
      this.toaster.error(
        this.tr(T.apiFailed),
        res?.message ?? this.tr(T.collectionsFailed)
      );
      return;
    }
    this.sourceCollections[index] = res.responseObject.collections;
    this.enableCollection = true;
    this.toaster.success(this.tr(T.retrieve), res.message?.toString());
  }
  private handleSourceCollectionsError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.collectionsFailed)
    );
  }
  getFieldNames(sourceCollection: string | string[], index: number): void {
    if (!this.config?.reportSpecifications?.[index]) return;
    const spec = this.config.reportSpecifications[index];
    spec.customizedColumns = true;
    if (spec.customizedColumns || spec.isMultiCollection) {
      this.customFields(sourceCollection, index);
      return;
    }
    const collections = Array.isArray(sourceCollection)
      ? sourceCollection
      : [sourceCollection];
    this.prepareFieldState(index);
    this.startLoading();
    forkJoin(
      collections.map(col => this.fetchFieldNames(col))
    ).subscribe({
      next: (responses) => this.handleFieldResponses(responses, index),
      error: (err) => this.handleFieldError(err)
    });
  }
  private prepareFieldState(index: number): void {
    this.fieldNames[index] = [];
    this.enableFields = false;
  }
  private fetchFieldNames(collection: string) {
    return this.postService.doPostTestConnection(
      APIPath.MONGO_TESTCONNECTION,
      this.config.productName,
      collection,
      'FIELDS'
    );
  }
  private handleFieldResponses(responses: any[], index: number): void {
    this.stopLoading();
    const fields = responses
      .filter(r => r?.success && r?.responseObject?.fields)
      .flatMap(r => r.responseObject.fields);
    if (!fields.length) {
      this.toaster.error(
        this.tr(T.apiFailed),
        this.tr(T.fieldsFailed)
      );
      return;
    }
    this.fieldNames[index] = Array.from(new Set(fields));
    this.enableFields = true;
    this.toaster.success(this.tr(T.retrieve), this.tr(T.fieldsLoaded));
  }
  private handleFieldError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.connectionFailed)
    );
  }
  validateAndFormatCron(rc: any, index: number) {
    if (!rc?.cronExpression) {
      this.cronInvalid[index] = true;
      return;
    }
    const normalized = normalizeCronInput(rc.cronExpression);
    if (normalized === null) {
      this.cronInvalid[index] = true;
      return;
    }
    rc.cronExpression = normalized;
    this.cronInvalid[index] = !isValidCronExpression(normalized);
  }
  onCancel() {
    this.location.back();
  }
  removeReports(i: number) {
    this.config.reportSpecifications.splice(i, 1);
  }
  addReports() {
    const rc = new ReportSpecifications();
    this.config.reportSpecifications.push(rc);
    this.isReportFormat.push(true);
    this.isReportType.push(true);
    this.isScheduleCron.push(true);
    // this.isDeliveryOptions.push(true);
    this.initializeStepsForIndex(this.activeReportIndex);
    this.goToStep(0, this.activeReportIndex);
    this.activeReportIndex = this.config.reportSpecifications.length - 1;
    // this.getSourceCollections(this.config.productName, this.activeReportIndex);
  }
  deleteReports(i: number) {
    this.config.reportSpecifications.splice(i, 1);
    const len = this.config.reportSpecifications.length;
    if (len === 0) {
      this.activeReportIndex = 0;
      this.activeReportSpec = null;
      return;
    }
    if (this.activeReportIndex === i) {
      this.activeReportIndex = i === 0 ? 0 : i - 1;
    } else if (this.activeReportIndex > i) {
      this.activeReportIndex--;
    }
    this.activeReportSpec = this.config.reportSpecifications[this.activeReportIndex];
  }
  initializeStepsForIndex(index: number) {
    this.stepCompletion.systemConfig[index] = false;
    this.stepCompletion.dataSource[index] = false;
    this.stepCompletion.storage[index] = false;
    this.stepCompletion.email[index] = false;
    this.stepCompletion.reviewandsave[index] = false;
  }
  reorderFields(event: CdkDragDrop<any[]>) {
    moveItemInArray(this.config.reportSpecifications, event.previousIndex, event.currentIndex);
  }

  fetchColumns(i: number) {
    this.availableColumns[i] = [...RC_DEFAULT_AVAILABLE_COLUMNS];
  }

  reorderColumns(event: CdkDragDrop<string[]>, rc: any) {
    moveItemInArray(
      rc.customizedHeaderColumns,
      event.previousIndex,
      event.currentIndex
    );
  }
  reorderHeaderColumns(event: CdkDragDrop<string[]>, rc: any) {
    moveItemInArray(
      rc.headerColumns,
      event.previousIndex,
      event.currentIndex
    );
  }

  reorderGroupedColumns(event: CdkDragDrop<string[]>, rc: any): void {
    moveItemInArray(
      rc.customizedHeaderColumnsMulti,
      event.previousIndex,
      event.currentIndex
    );
  }

  getGroupedColumnLabel(value: string, index: number): string {
    if (!value) return value;
    const [collection, fieldKey] = value.split('.');
    const fields = this.collectionFieldOptions[index]?.[collection] || [];
    const match = fields.find(f => f.key === fieldKey);
    return match ? `${collection} · ${match.value}` : value;
  }
  formatTime24FromDate(date: Date): string {
    return toTime24(date);
  }
  convertTimeStringToDate(time: string): Date {
    return toTimeDate(time);
  }
  save(finalSubmit: boolean): void {
    const endpoint = this.resolveSaveEndpoint();
    const payload = this.buildSavePayload();
    this.startLoading();
    this.postService
      .doPostAutoSave(endpoint, payload, !this.modelkey)
      .subscribe({
        next: (res) => this.handleSaveResponse(res, finalSubmit),
        error: (err) => this.handleSaveError(err)
      });
  }
  private resolveSaveEndpoint(): APIPath {
    return this.modelkey
      ? APIPath.REPORTS_CONFIGURATION_UPD
      : APIPath.REPORTS_CONFIGURATION_CRE;
  }
  private buildSavePayload(): any {
    const configClone = structuredClone(this.config);
    configClone.reportSpecifications.forEach((spec, index) => {
      this.normalizeReportSpecForSave(spec, index);
    });
    configClone.productName = this.config.productName;
    return configClone;
  }
  private normalizeReportSpecForSave(spec: any, index: number): void {
    spec.reportFormat = this.selectedReportFormat[index];
    spec.reportType = this.selectedReportType[index];
    spec.deliveryChannel = RC_DELIVERY_CHANNEL;
    spec.fileStorageChannel = this.selectedStorageOption[index];
    spec.cronScheduleType = this.selectedSchedulesCron[index];
    spec.dateFieldName = spec.dateFieldName;
    if (spec.time) {
      spec.time = this.formatTime24FromDate(new Date(spec.time));
    }
    this.applySensitiveColumns(spec, index);
    this.applyDateFieldType(spec, index);
    this.applyTransactionRules(spec, index);
    this.applyCustomizedHeaders(spec, index);
    spec.filters = this.applyFilters(spec, index);
  }
  private applySensitiveColumns(spec: any, index: number): void {
    spec.sensitiveColumns =
      this.unfilteredFieldMetaByIndex?.[index]
        ?.filter((f: any) => f.sensitive === true)
        ?.map((f: any) => f.fieldName) || [];
  }
  private applyDateFieldType(spec: any, index: number): void {
    if (spec.dateFieldName) {
      spec.dateFieldType = this.resolveDateFieldType(
        spec.dateFieldName,
        this.unfilteredFieldMetaByIndex?.[index] || []
      );
    }
    if (spec.baseDateFieldName) {
      spec.baseDateFieldType = this.resolveDateFieldType(
        spec.dateFieldName,
        this.unfilteredFieldMetaByIndex?.[index] || []
      );
    }
  }
  private applyTransactionRules(spec: any, index: number): void {
    if (this.transactionRules[index]) {
      spec.transactionRules = [...this.transactionRules[index]];
    }
    this.FiltersDataSource ??= [];
    if (this.FiltersDataSource[index]) {
      spec.filters = this.FiltersDataSource[index];
    }
  }
  private applyCustomizedHeaders(spec: any, index: number): void {
    if (!this.customizedFieldNames) return;
    const fields = this.customizedFieldNames[index];
    const selectedCodesRaw = spec.customizedHeaderColumns;
    const selectedCodes = Array.isArray(selectedCodesRaw)
      ? selectedCodesRaw
      : Object.keys(selectedCodesRaw || {});
    const mapped: Record<string, string> = {};
    selectedCodes.forEach(code => {
      if (fields?.[code]) {
        mapped[code] = fields[code];
      }
    });
    spec.customizedHeaderColumns = mapped;
    spec.customizedHeaderColumnsMap = mapped;
  }
  private clearInactiveSelectionsForSave(spec: any, index: number): void {
    const schedulerSelected = this.isExecutionModeSelected(spec, RC_EXECUTION_MODES.scheduler);
    const customSelected = this.isExecutionModeSelected(spec, RC_EXECUTION_MODES.custom);
    const isSummary = spec.reportType === 'SUMMARY';

    spec.filtersRequired = customSelected && spec.reportType === 'GENERAL';
    if (!spec.filtersRequired) {
      spec.filters = [];
      this.FiltersDataSource[index] = [];
    }
    if (!isSummary) {
      spec.transactionRules = [];
      this.transactionRules[index] = [];
      this.ruleAdded[index] = false;
    }
    if (!schedulerSelected) {
      spec.schedules = [];
      spec.schedulerFrequency = null;
      spec.dayofWeek = null;
      spec.dayOfMonth = null;
      spec.time = null;
      spec.cronExpression = '';
    }
    // Enforce mutual exclusion before saving: merchantSpecific takes priority
    if (spec.productSpecific && spec.merchantSpecific) {
      spec.productSpecific = false;
    }
    if (!spec.merchantSpecific) {
      spec.merchantSelectionType = null;
      spec.merchantIds = [];
    } else if (spec.merchantSelectionType !== 'SPECIFIC') {
      spec.merchantIds = [];
    }
    if (!spec.isMultiCollection) {
      spec.sourceCollections = [];
      spec.customizedHeaderColumnsMulti = [];
      spec.multiCollectionHeaderColumns = {};
      spec.multiCollectionAmountFieldName = {};
      spec.multiCollectionDateFieldName = {};
      spec.multiCollectionSensitiveColumns = {};
    } else {
      spec.sourceCollection = null;
      spec.headerColumns = [];
      spec.customizedHeaderColumns = null;
      spec.customizedHeaderColumnsMap = null;
      spec.multiCollectionAmountFieldName = this.buildMultiCollectionAmountFieldName(index);
      spec.multiCollectionDateFieldName = this.buildMultiCollectionDateFieldName(index);
    }
    if (!spec.relationalJoin) {
      spec.baseCollection = null;
      spec.baseDateFieldName = null;
      spec.baseDateFieldType = null;
      spec.joins = [];
    } else {
      spec.sourceCollection = null;
      spec.sourceCollections = [];
      spec.headerColumns = [];
      spec.customizedHeaderColumnsMulti = [];
    }
    if (!spec.customizedColumns || spec.isMultiCollection || spec.relationalJoin) {
      spec.viewName = null;
      spec.isViewEnabled = false;
    }
  }
  private handleSaveResponse(res: any, finalSubmit: boolean): void {
    this.stopLoading();
    if (!res?.success || !res?.responseObject) {
      this.toaster.error(this.tr(T.apiFailed), res?.message ?? this.tr(T.saveFailed));
      return;
    }
    this.config = res.responseObject;
    this.rehydrateSavedConfig();
    if (!finalSubmit) {
      this.lastSavedAt = new Date();
    }
    if (finalSubmit) {
      this.location.back();
    }
    this.activeReportSpec = this.config.reportSpecifications[0];
    this.toaster.success(this.tr(T.success), res.message?.toString());
  }
  private rehydrateSavedConfig(): void {
    this.config.reportSpecifications.forEach((spec, index) => {
      // Enforce mutual exclusion after API overwrites config: merchantSpecific takes priority
      if (spec.productSpecific && spec.merchantSpecific) {
        spec.productSpecific = false;
      }
      if (spec.time) {
        spec.time = this.convertTimeStringToDate(spec.time);
      }
      if (spec.customizedHeaderColumns && typeof spec.customizedHeaderColumns === 'object') {
        spec.customizedHeaderColumnsMap = spec.customizedHeaderColumns;
        spec.customizedHeaderColumns = Object.keys(spec.customizedHeaderColumns);
      }
    });
  }
  private handleSaveError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.saveFailed)
    );
  }
  resolveDateFieldType(
    dateFieldName: string | undefined,
    metaList: any[] = []
  ): string {
    return resolveDateType(dateFieldName, metaList);
  }
  reportConfigInq(id: string): void {
    this.startLoading();
    this.postService
      .doPostInq(APIPath.REPORTS_CONFIGURATION_INQ, id)
      .subscribe({
        next: (res) => this.handleReportConfigResponse(res),
        error: (err) => this.handleReportConfigError(err)
      });
  }
  private handleReportConfigResponse(res: any): void {
    this.stopLoading();
    if (!res?.success || !res?.responseObject) {
      this.toaster.error(this.tr(T.apiFailed), res?.message ?? this.tr(T.failed));
      return;
    }
    this.config = res.responseObject;
    this.initializeReportConfig();
    this.toaster.success(this.tr(T.retrieve), res.message?.toString());
  }
  private initializeReportConfig(): void {
    this.getReportFormats();
    this.config.reportSpecifications.forEach((spec, index) => {
      this.initializeSingleReportSpec(spec, index);
    });
  }
  private initializeSingleReportSpec(spec: any, index: number): void {
    // Enforce mutual exclusion: if both flags are true (bad data from API),
    // merchantSpecific takes priority and productSpecific is cleared.
    if (spec.productSpecific && spec.merchantSpecific) {
      spec.productSpecific = false;
    }
    this.merchantData(spec.merchantSelectionType, index);
    this.normalizeTime(spec);
    this.initializeUIFlags(index);
    this.initializeSelections(spec, index);
    this.initializeDeliveryAndTemplates(spec, index);
    this.initializeCollections(spec, index);
    this.initializeFiltersAndRules(spec, index);
    this.restoreSteps(spec, index);
  }
  private normalizeTime(spec: any): void {
    if (spec.time) {
      spec.time = this.convertTimeStringToDate(spec.time);
    }
  }
  private initializeUIFlags(index: number): void {
    this.isReportFormat[index] = false;
    // this.isDeliveryOptions[index] = false;
    this.isStorageOptions[index] = false;
    this.isReportType[index] = false;
    this.isScheduleCron[index] = false;
  }
  private initializeSelections(spec: any, index: number): void {
    this.selectedReportType[index] = spec.reportType;
    this.selectedReportFormat[index] = spec.reportFormat;
    this.selectedSchedulesCron[index] = spec.cronScheduleType;
    this.selectedDeliveryOption[index] = RC_DELIVERY_CHANNEL;
    this.selectedStorageOption[index] = spec.fileStorageChannel;
    this.isSelected(spec.reportFormat);
  }
  private initializeDeliveryAndTemplates(spec: any, index: number): void {
    // this.getDeliveryChannels(this.config.productName);
    this.getStorageChannels(this.config.productName);
    if (spec.reportFormat !== 'CSV') {
      this.getReportTemplates(spec.reportFormat, index);
    }
    if (spec.reportType === 'SUMMARY' || spec.reportType === 'DETAILED_SUMMARY') {
      spec.filtersRequired = false;
    }
  }
  private initializeCollections(spec: any, index: number): void {
    if (spec.customizedColumns || spec.baseCollection) {
      this.customColumns(index);
    } else {
      // this.getSourceCollections(this.config.productName, index);
    }
    if (spec.sourceCollection || spec.baseCollection) {
      const collectionName = spec.sourceCollection || spec.baseCollection;
      this.getFieldNames(collectionName, index);
    }
    if (spec.relationalJoin && spec.baseCollection) {
      spec.joins.forEach((ele: any, i: number) => {
        this.getCustomFieldsForJoin(index, i, spec.baseCollection);
        this.getCustomFieldsForJoin(index, i, ele.fromCollection);
      })
      this.getCustomFieldsForBase(index, spec.baseCollection);
    }
  }
  private initializeFiltersAndRules(spec: any, index: number): void {
    this.FiltersDataSource ??= [];
    if (spec.filters) {
      this.FiltersDataSource[index] = spec.filters;
    }
    if (spec.transactionRules) {
      this.ruleAdded[index] = true;
      this.transactionRules[index] = spec.transactionRules;
    }
    if (spec.customizedHeaderColumns && typeof spec.customizedHeaderColumns === 'object') {
      spec.customizedHeaderColumnsMap = spec.customizedHeaderColumns;
      spec.customizedHeaderColumns = Object.keys(spec.customizedHeaderColumns);
    }
  }
  private restoreSteps(spec: any, index: number): void {
    spec.stepsCompleted?.forEach((step: any) =>
      this.applyStepToView(step, index)
    );
  }
  private handleReportConfigError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.configFetchFailed)
    );
  }
  addCcEmail(email: string, index: number) {
    if (!email?.includes('@')) return;
    let emailCcRecipients = email.split("@")[0].toLowerCase() + "@" + email.split("@")[1].toLowerCase();
    if (!this.config.reportSpecifications[index].emailCcRecipients) {
      this.config.reportSpecifications[index].emailCcRecipients = new Array<string>();
    }
    if (this.config.reportSpecifications[index].emailCcRecipients.find(x => x === emailCcRecipients)) {
      this.notifier.warning(this.tr(T.duplicateCcEmail));
    } else {
      this.config.reportSpecifications[index].emailCcRecipients.push(emailCcRecipients);
      this.config.reportSpecifications[index].emailCcRecipients = [...this.config.reportSpecifications[index].emailCcRecipients];
      this.ccEmail = '';
    }
  }
  deleteCcEmail(index: number, j: number) {
    for (let i = 0; i < this.config.reportSpecifications[index].emailCcRecipients?.length; i++) {
      if (index === +i) {
        this.config.reportSpecifications[j].emailCcRecipients.splice(index, 1);
      }
    }
    this.config.reportSpecifications[j].emailCcRecipients = [...this.config.reportSpecifications[j].emailCcRecipients];
  }
  addToEmail(email: string, index: number) {
    if (!email?.includes('@')) return;
    let toEmail = email.split("@")[0].toLowerCase() + "@" + email.split("@")[1].toLowerCase();
    if (!this.config.reportSpecifications[index].emailRecipients) {
      this.config.reportSpecifications[index].emailRecipients = new Array<string>();
    }
    if (this.config.reportSpecifications[index].emailRecipients.find(x => x === toEmail)) {
      this.notifier.warning(this.tr(T.duplicateToEmail));
    } else {
      this.config.reportSpecifications[index].emailRecipients.push(toEmail);
      this.config.reportSpecifications[index].emailRecipients = [...this.config.reportSpecifications[index].emailRecipients];
      this.toEmail = '';
    }
  }
  deleteToEmail(index: number, j: number) {
    for (let i = 0; i < this.config.reportSpecifications[index].emailRecipients?.length; i++) {
      if (index === +i) {
        this.config.reportSpecifications[j].emailCcRecipients.splice(index, 1);
      }
    }
    this.config.reportSpecifications[j].emailRecipients = [...this.config.reportSpecifications[j].emailRecipients];
  }
  trackByValue = (_: number, o: any) => o.value;
  trackById(index: number, item: ReportTemplate): any {
    return item.id;
  }
  selectHEX(value: string, index: number) {
    if (value.charAt(0) === '#') {
      value = value.slice(1);
    }
    this.config.reportSpecifications[index].headerColor = '#' + value;
  }
  addType(ruleListIndex: number, ruleIndex: number, value: string) {
    if (!value) return;
    const rule = this.transactionRules[ruleListIndex][ruleIndex];
    if (!rule.types) {
      rule.types = [];
    }
    if (!rule.types.includes(value)) {
      rule.types.push(value);
    }
  }
  removeType(ruleListIndex: number, ruleIndex: number, typeIndex: number) {
    this.transactionRules[ruleListIndex][ruleIndex].types.splice(typeIndex, 1);
  }
  addStatus(ruleListIndex: number, ruleIndex: number, value: string) {
    if (!value) return;
    const rule = this.transactionRules[ruleListIndex][ruleIndex];
    if (!rule.status) {
      rule.status = [];
    }
    if (!rule.status.includes(value)) {
      rule.status.push(value);
    }
  }

  removeStatus(ruleListIndex: number, ruleIndex: number, statusIndex: number) {
    this.transactionRules[ruleListIndex][ruleIndex].status.splice(statusIndex, 1);
  }

  removeRule(ruleListIndex: number, ruleIndex: number) {
    this.transactionRules[ruleListIndex].splice(ruleIndex, 1);
  }
  addRule(ruleListIndex: number) {
    this.ruleAdded[ruleListIndex] = true;
    if (!this.transactionRules[ruleListIndex]) {
      this.transactionRules[ruleListIndex] = [];
    }
    this.transactionRules[ruleListIndex].push({
      transactionType: '',
    });
  }
  customColumns(index: number): void {
    this.startLoading();
    this.fetchSourceCollections()
      .subscribe({
        next: (res) => this.handleCustomColumnsResponse(res, index),
        error: (err) => this.handleCustomColumnsError(err)
      });
  }
  private fetchSourceCollections() {
    return this.postService.doPostTestCustomFields(
      APIPath.CUSTOMIZED_COLLLECTIONS,
      this.config.productName,
      ''
    );
  }
  private handleCustomColumnsResponse(res: any, index: number): void {
    this.stopLoading();
    if (!res?.success || !res?.responseObject?.collections) {
      this.toaster.error(
        this.tr(T.apiFailed),
        res?.message ?? this.tr(T.collectionsFailed)
      );
      return;
    }
    this.sourceCollections[index] = res.responseObject.collections;
    this.enableCollection = true;
    this.toaster.success(this.tr(T.retrieve), res.message?.toString());
  }
  private handleCustomColumnsError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.collectionsFailed)
    );
  }
  customFields(collectionName: string | string[], index: number): void {
    const collections = Array.isArray(collectionName)
      ? collectionName
      : [collectionName];
    this.prepareCustomFieldState(index);
    this.startLoading();
    forkJoin(
      collections.map(collection =>
        this.fetchCustomFields(collection)
      )
    ).subscribe({
      next: (responses) =>
        this.handleCustomFieldResponses(responses, collections, index),
      error: (err) => this.handleCustomFieldError(err)
    });
  }
  private prepareCustomFieldState(index: number): void {
    this.customizedFieldNames ??= [];
    this.customizedFieldNames[index] = {};
    this.enableCollection = false;
  }
  private fetchCustomFields(collection: string) {
    return this.postService.doPostTestCustomFields(
      APIPath.CUSTOMIZED_FIELDS,
      this.config.productName,
      collection
    );
  }
  private handleCustomFieldResponses(
    responses: any[],
    collections: string[],
    index: number
  ): void {
    this.stopLoading();
    const isMulti = this.config.reportSpecifications[index].isMultiCollection;
    responses.forEach((res, i) => {
      if (!res?.success || !res?.responseObject) {
        this.toaster.error(
          this.tr(T.apiFailed),
          res?.message ?? this.tr(T.fieldsFailed)
        );
        return;
      }
      const collection = collections[i];
      this.processFieldResponse(res.responseObject, collection, index, isMulti);
    });
    this.enableCollection = true;
    if (isMulti) {
      this.buildCollectionFieldOptions(index);
    }
    this.toaster.success(this.tr(T.retrieve), this.tr(T.customFieldsLoaded));
  }
  private processFieldResponse(data: any, collection: string, index: number, isMulti: boolean): void {
    const spec = this.config.reportSpecifications[index];
    let alias = '';
    if (spec.relationalJoin && spec.joins?.length) {
      const join = spec.joins.find(j => j.fromCollection === collection);
      alias = join?.alias ?? '';
      Object.entries(data.fields).forEach(([fieldKey, label]) => {
        let key = fieldKey;
        if (alias) {
          key = `${alias}.${fieldKey}`;
        }
        this.customizedFieldNames[index][key] = label as string;
      });
    }
    if (data.fields) {
      Object.entries(data.fields).forEach(([fieldKey, label]) => {
        const key = isMulti
          ? `${collection}.${fieldKey}`
          : fieldKey;
        this.customizedFieldNames[index][key] = label as string;
      });
    }
    this.filterCustomFields(index);
    if (data.unfileteredFields) {
      this.processUnfilteredMeta(data.unfileteredFields, index);
    }
  }
  private processUnfilteredMeta(metaList: any[], index: number): void {
    this.unfilteredFieldMetaByIndex[index] = metaList;
    // this.customizedColumnsWithDate[index] =
    //   this.extractByType(metaList, ['DATE', 'DATETIME']);
    // this.customizedColumnsWithDecimal[index] =
    //   this.extractByType(metaList, ['DECIMAL']);
    this.customizedColumnsWithDate[index] =
      this.buildDateGroupFilteredFields(metaList);
    this.customizedColumnsWithDecimal[index] =
      this.buildAmountGroupFilteredFields(metaList);
  }
  buildAmountGroupFilteredFields(fieldConfigs: any) {
    return pickFlaggedFieldLabels(fieldConfigs, 'amountGroup');
  }
  buildDateGroupFilteredFields(fieldConfigs: any) {
    return pickFlaggedFieldLabels(fieldConfigs, 'dateGroup');
  }

  private extractByType(
    metaList: any[],
    types: string[]
  ): Record<string, string> {
    return metaList
      .filter(f => types.includes(f.dataType))
      .reduce((acc: Record<string, string>, f: any) => {
        acc[f.fieldName] = f.headerName.replace(/\s+/g, '');
        return acc;
      }, {});
  }
  private handleCustomFieldError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.errorMessage ?? this.tr(T.customFieldsFailed)
    );
  }

  cancel() {
    this.location.back();
  }
  goToStep(num: number, index: number): void {
    if (this.isStepEnabled(num, index)) {
      this.step = num;
    }
    this.changeTonextReportSpec(index);
  }
  isStepEnabled(stepNumber: number, index: number): boolean {
    switch (stepNumber) {
      case 0:
        return true;
      case 1:
        return this.stepCompletion.systemConfig[index];
      case 2:
        return this.stepCompletion.dataSource[index];
      case 3:
        return this.stepCompletion.storage[index];
      case 4:
        return this.stepCompletion.email[index];
      default:
        return false;
    }
  }
  nextStep(index: number) {
    this.markStepCompleted(this.step, index);
    this.save(false);
    if (this.step < RC_LAST_STEP) this.step++;
    if (this.step <= RC_LAST_STEP && this.isStepEnabled(this.step, index)) {
      this.step = this.step;
    }
    if (this.step === 1) {
      this.customColumns(index);
    }
    if (this.selectedReportType[index] === "SUMMARY" && !this.ruleAdded[index]) {
      this.addRule(this.activeReportIndex);
    }
  }
  prevStep() {
    if (this.step > 0) this.step--;
  }
  markStepCompleted(stepNumber: number, index: number): void {
    const spec = this.config.reportSpecifications[index];
    if (!spec.stepsCompleted) {
      spec.stepsCompleted = [];
    }
    if (!spec.stepsCompleted.includes(stepNumber)) {
      spec.stepsCompleted.push(stepNumber);
    }
    this.applyStepToView(stepNumber, index);
  }
  applyStepToView(stepNumber: number, index: number): void {
    switch (stepNumber) {
      case 0:
        this.stepCompletion.systemConfig[index] = true;
        break;
      case 1:
        this.stepCompletion.dataSource[index] = true;
        break;
      case 2:
        this.stepCompletion.storage[index] = true;
        break;
      case 3:
        this.stepCompletion.email[index] = true;
        break;
      case 4:
        this.stepCompletion.reviewandsave[index] = true;
        break;
    }
  }
  selectReportFormats(reportFormat: any, index: number) {
    if (reportFormat != "CSV") {
      this.getReportTemplates(reportFormat, index);
    }
    this.isReportFormat[index] = false;
    if (this.selectedReportFormat[index] === reportFormat) {
      this.selectedReportFormat[index] = '';
    } else {
      this.selectedReportFormat[index] = reportFormat;
    }
    if (!this.selectedReportFormat[index]) {
      this.isReportFormat[index] = true;
    }
    this.getMaxAllowedHeaders(index);
    this.config.reportSpecifications[index].customizedHeaderColumns = null;
  }
  getMaxAllowedHeaders(index: number): number {
    if (this.selectedReportFormat[index]?.includes('PDF')) {
      return this.maxAllowedHeaderCountForPdf;
    }
    if (this.selectedReportFormat[index]?.includes('XLSX')) {
      return this.maxAllowedHeaderCountForXLSX;
    }
    return Infinity;
  }
  getReportFormatClasses(reportFormat: any, index: number) {
    return {
      active: this.selectedReportFormat[index] === reportFormat.key
    };
  }

  selectCronSchedule(scheduleCron: any, index: number) {
    this.isScheduleCron[index] = false;
    if (this.selectedSchedulesCron === scheduleCron.key) {
      this.selectedSchedulesCron[index] = '';
    } else {
      this.selectedSchedulesCron[index] = scheduleCron.key;
    }
    if (!this.selectedSchedulesCron[index]) {
      this.isScheduleCron[index] = true;
    }
  }

  getCronScheduleClasses(schedule: any, index: number) {
    return {
      active: this.selectedSchedulesCron[index] === schedule.key
    };
  }

  selectReportTypes(reportFormat: any, index: number) {
    // ngOnInit passes the bare key ('GENERAL'); a type card would pass the option object
    const key: string = typeof reportFormat === 'string' ? reportFormat : reportFormat?.key;
    this.isReportType[index] = false;
    if (this.selectedReportType[index] === key) {
      this.selectedReportType[index] = '';
    } else {
      this.selectedReportType[index] = key;
    }
    if (!this.selectedReportType[index]) {
      this.isReportType[index] = true;
    }
    if (reportFormat === "SUMMARY" || reportFormat === "DETAILED_SUMMARY") {
      this.config.reportSpecifications[index].filtersRequired = false;
    }
  }
  getReportTypeClasses(reportFormat: any, index: number) {
    return {
      active: this.selectedReportType[index] === reportFormat.key,
      [reportFormat.colorClass]: this.selectedReportType[index] === reportFormat.key
    };
  }

  // selectDeliveryOptions(scheduleCron: any, index: number) {
  //   this.isDeliveryOptions[index] = false;
  //   if (this.selectedDeliveryOption[index] === scheduleCron.key) {
  //     this.selectedDeliveryOption[index] = '';
  //   } else {
  //     this.selectedDeliveryOption[index] = scheduleCron.key;
  //   }
  //   if (!this.selectedDeliveryOption[index]) {
  //     this.isDeliveryOptions[index] = true;
  //   }
  // }

  getDeliveryClasses(schedule: any, index: number) {
    return {
      active: this.selectedDeliveryOption[index] === schedule.key
    };
  }
  selectStorageOptions(scheduleCron: any, index: number) {
    this.isStorageOptions[index] = false;
    if (this.selectedStorageOption[index] === scheduleCron.key) {
      this.selectedStorageOption[index] = '';
    } else {
      this.selectedStorageOption[index] = scheduleCron.key;
    }
    if (!this.selectedStorageOption[index]) {
      this.isStorageOptions[index] = true;
    }
  }

  getStorageClasses(schedule: any, index: number) {
    return {
      active: this.selectedStorageOption[index] === schedule.key
    };
  }
  hasEmailRecipients(index: number): boolean {
    return !!this.config?.reportSpecifications?.[index]?.emailRecipients?.length;
  }
  removeEmailRecipient(specIndex: number, emailIndex: number): void {
    const recipients = this.config?.reportSpecifications?.[specIndex]?.emailRecipients;
    if (recipients && recipients.length > emailIndex) {
      recipients.splice(emailIndex, 1);
    }
  }
  hasEmailccRecipients(index: number): boolean {
    return !!this.config?.reportSpecifications?.[index]?.emailCcRecipients?.length;
  }
  removeEmailccRecipient(specIndex: number, emailIndex: number): void {
    const recipients = this.config?.reportSpecifications?.[specIndex]?.emailCcRecipients;
    if (recipients && recipients.length > emailIndex) {
      recipients.splice(emailIndex, 1);
    }
  }
  get progressPercentage(): number {
    return (this.step / RC_LAST_STEP) * 100;
  }
  getGradient(): string {
    return 'linear-gradient(90deg, #16a34a 0%, #22c55e 50%, #4ade80 100%)';
  }
  previewReport(spec: ReportSpecifications, index: number): void {
    const reportSpec = this.buildPreviewReportSpec(index);
    const reqData = new CommonReqObjectVo();
    reqData.requestObject = reportSpec;
    reqData.productName = this.config.productName;
    this.startLoading();
    this.postService.previewReport(APIPath.REPORT_PREVIEW, reqData).subscribe({
      next: (res) => this.handlePreviewResponse(res, reportSpec, index),
      error: () => this.handlePreviewError()
    });
  }
  private buildPreviewReportSpec(index: number): ReportSpecifications {
    const spec: ReportSpecifications = structuredClone(
      this.config.reportSpecifications[index]
    );
    // if (this.transactionRules[index]) {
    //   spec.transactionRules = this.transactionRules[index];
    // }
    this.applyCustomHeaders(spec, index);
    spec.reportFormat = this.selectedReportFormat[index];
    spec.reportType = this.selectedReportType[index];
    spec.dateFieldName = spec.dateFieldName;
    if (spec.isMultiCollection) {
      this.applyMultiCollectionConfig(spec, index);
    }
    return spec;
  }
  private applyMultiCollectionConfig(
    spec: ReportSpecifications,
    index: number
  ): void {
    this.normalizeCustomizedHeaderColumns(index);
    spec.multiCollectionHeaderColumns =
      this.buildMultiCollectionHeaderColumns(index);
    spec.multiCollectionAmountFieldName =
      this.buildMultiCollectionAmountFieldName(index);
    spec.multiCollectionDateFieldName =
      this.buildMultiCollectionDateFieldName(index);
    spec.multiCollectionSensitiveColumns =
      this.buildMultiCollectionSensitiveColumns(index);
  }
  private handlePreviewResponse(
    res: any,
    spec: ReportSpecifications,
    index: number
  ): void {
    this.stopLoading();
    const body = res?.body;
    if (!(body instanceof Blob) || body.size === 0) {
      this.toaster.success(this.tr(T.retrieve), this.tr(T.noDataToGenerate));
      return;
    }
    if (body.type?.includes('application/json')) {
      this.handleJsonBlobError(body);
      return;
    }
    this.isliveReport[index] = true;
    this.renderPreview(body, spec.reportFormat, index);
    this.toaster.success(this.tr(T.retrieve), this.tr(T.previewGenerated));
  }
  private renderPreview(
    blob: Blob,
    format: string,
    index: number
  ): void {
    switch (format) {
      case 'PDF':
        this.displayPdfBlob(blob, index);
        break;
      case 'XLSX':
        this.displayXlsxBlob(blob, index);
        break;
      default:
        this.displayCsvBlob(blob, index);
    }
  }
  private handleJsonBlobError(blob: Blob): void {
    const reader = new FileReader();

    reader.onload = () => {
      try {
        const json = JSON.parse(reader.result as string);
        this.toaster.error(
          this.tr(T.apiFailed),
          json?.message || this.tr(T.reportGenerationFailed)
        );
      } catch {
        this.toaster.error(
          this.tr(T.apiFailed),
          this.tr(T.unexpectedResponse)
        );
      }
    };
    reader.readAsText(blob);
  }
  displayPdfBlob(blob: Blob, index: number) {
    const file = new Blob([blob], { type: 'application/pdf' });
    const fileURL = URL.createObjectURL(file);
    if (!this.pdfPreviewUrl) {
      this.pdfPreviewUrl = [];
    }
    if (!this.pdfPreviewUrl[index]) {
      this.pdfPreviewUrl[index] = [];
    }
    this.pdfPreviewUrl[index] = this.sanitizer.bypassSecurityTrustResourceUrl(fileURL);
  }
  displayXlsxBlob(blob: Blob, index: number) {
    const file = new File([blob], 'FileGenerationPreview.xlsx');
    if (!this.pdfPreviewUrl) {
      this.pdfPreviewUrl = [];
    }
    this.pdfPreviewUrl[index] = null;
    this.luckysheetLoader.load().then(() => LuckyExcel.transformExcelToLucky(file, (exportJson: any) => {
      if (!exportJson?.sheets?.length) {
        alert(this.tr(T.sheetReadFailed));
        return;
      }
      const containerId = `excel-preview-${index}`;
      let attempts = 0;
      const checkInterval = setInterval(() => {
        attempts++;
        if (attempts > RC_LUCKYSHEET_POLL.maxAttempts) {
          clearInterval(checkInterval);
          this.toaster.error(this.tr(T.apiFailed), this.tr(T.previewUnavailable));
          return;
        }
        const container = document.getElementById(containerId);
        const luckysheet = (window as any).luckysheet;

        if (luckysheet && container) {
          clearInterval(checkInterval);
          /** STEP 1: Destroy existing Luckysheet */
          try {
            if (luckysheet.destroy) {
              luckysheet.destroy();
            }
          } catch (e) {
            console.warn('Luckysheet destroy failed (safe to ignore)', e);
          }
          /** STEP 2: Clear container */
          container.innerHTML = '';
          /**STEP 3: Recreate with new data */
          luckysheet.create({
            container: containerId,
            data: exportJson.sheets,
            title: exportJson.info?.name || this.tr(RC_PREVIEW_KEYS.excelTitle),
            lang: 'en',
            showtoolbar: true,
            showinfobar: false,
            allowEdit: false
          });
        }
      }, RC_LUCKYSHEET_POLL.intervalMs);
    })).catch(() => this.toaster.error(this.tr(T.apiFailed), this.tr(T.previewUnavailable)));
  }

  displayCsvBlob(blob: Blob, index: number) {
    const reader = new FileReader();
    reader.onload = () => {
      const csvText = reader.result as string;
      const lines = csvText
        .split(/\r?\n/)
        .filter(line => line.trim().length > 0);
      const parsedRows: string[][] = [];
      for (let line of lines) {
        const cols = this.safeSplitCsvLine(line);
        parsedRows.push(cols);
      }
      const maxCols = Math.max(...parsedRows.map(r => r.length));
      const normalized = parsedRows.map(row => {
        while (row.length < maxCols) row.push("");
        return row;
      });
      const containerId = `excel-preview-${index}`;
      const sheetJSON = [
        {
          name: this.tr(RC_PREVIEW_KEYS.csvSheetName),
          data: normalized.map(row =>
            row.map(cell => ({
              v: cell,
              m: cell
            }))
          )
        }
      ];
      this.luckysheetLoader.load().then((luckysheet) => luckysheet.create({
        container: containerId,
        data: sheetJSON
      })).catch(() => this.toaster.error(this.tr(T.apiFailed), this.tr(T.previewUnavailable)));
    };
    reader.readAsText(blob);
  }
  safeSplitCsvLine(line: string): string[] {
    return splitCsvLine(line);
  }
  InstantReport(spec: any, index: number): void {
    const reportSpec = this.buildInstantReportSpec(index);
    const reqData = new CommonReqObjectVo();
    reqData.requestObject = reportSpec;
    reqData.productName = this.config.productName;
    this.loader.show();
    this.isLoading = true;
    this.postService
      .previewReport(APIPath.REPORT_GEN_INSTANT, reqData)
      .subscribe({
        next: (res) => this.handleInstantReportResponse(res, reportSpec),
        error: () => this.handleInstantReportError()
      });
  }
  private buildInstantReportSpec(index: number): any {
    // Deep clone (never mutate UI-bound object)
    const spec = structuredClone(this.config.reportSpecifications[index]);
    // if (this.transactionRules[index]) {
    //   spec.transactionRules = this.transactionRules[index];
    // }
    this.applyCustomHeaders(spec, index);
    this.applyFilters(spec, index);
    spec.reportFormat = this.selectedReportFormat[index];
    spec.reportType = this.selectedReportType[index];
    return spec;
  }
  // private applyCustomHeaders(spec: any, index: number): void {
  //   if (!this.customizedFieldNames) return;
  //   const fields = this.customizedFieldNames[index];
  //   const selectedCodes = Object.keys(spec.customizedHeaderColumns || {});
  //   const mapped: Record<string, string> = {};
  //   selectedCodes.forEach(code => {
  //     if (fields?.[code]) {
  //       mapped[code] = fields[code];
  //     }
  //   });
  //   spec.customizedHeaderColumns = mapped;
  // }
  private applyCustomHeaders(spec: any, index: number): void {
    if (!this.customizedFieldNames?.[index]) {
      spec.customizedHeaderColumns = null;
      return;
    }
    // spec.customizedHeaderColumns = {
    //   ...this.customizedFieldNames[index]
    // };
    spec.customizedHeaderColumns = (spec.customizedHeaderColumns || [])
      .reduce((acc: any, key: string) => {
        const label = this.customizedFieldNames[index]?.[key];
        if (label) {
          acc[key] = label;
        }
        return acc;
      }, {});

  }


  private applyFilters(spec: any, index: number): void {
    if (!spec.filtersRequired) return;
    // if (spec.time) {
    // const t = spec.time instanceof Date
    //   ? spec.time
    //   : new Date(
    //     /Z$|[+-]\d{2}:\d{2}$/.test(spec.time)
    //       ? spec.time
    //       : `${spec.time}+05:30`   // assume IST
    //   );
    // spec.time = t.toISOString();
    // }
    spec.filters = Array.isArray(this.FiltersDataSource[index])
      ? this.FiltersDataSource[index].map(f =>
        this.normalizeFilter(this.transformFilter(f))
      )
      : [];
    return spec.filters;
  }
  private handleInstantReportResponse(res: any, spec: any): void {
    this.loader.hide();
    this.isLoading = false;
    const body = res?.body;
    if (!(body instanceof Blob) || body.size === 0) {
      this.toaster.error(this.tr(T.apiFailed), this.tr(T.noData));
      return;
    }
    if (body.type?.includes('application/json')) {
      this.handleJsonBlobError(body);
      return;
    }
    const extension = this.resolveFileExtension(spec.reportFormat);
    const filename = `${spec.outputFileName}.${extension}`;
    this.toaster.success(this.tr(T.retrieveSuccessful), this.tr(T.instantGenerated));
    try {
      saveAs(body, filename);
    } catch {
      this.anchorDownload(body, filename);
    }
  }
  private startLoading(): void {
    this.loader.show();
    this.isLoading = true;
  }
  private stopLoading(): void {
    this.loader.hide();
    this.isLoading = false;
  }
  private handlePreviewError(): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      this.tr(T.previewFailed)
    );
  }
  private handleInstantReportError(): void {
    this.loader.hide();
    this.isLoading = false;
    this.toaster.error(
      this.tr(T.apiFailed),
      this.tr(T.instantFailed)
    );
  }
  private resolveFileExtension(format: string): string {
    return RC_FILE_EXTENSIONS[format] ?? RC_DEFAULT_FILE_EXTENSION;
  }
  private anchorDownload(blob: Blob, filename: string) {
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    window.URL.revokeObjectURL(url);
  }
  normalizeFilter(filter: SearchFilterRequest): SearchFilterRequest {
    return {
      ...filter,
      operator: filter.operator,
      condition: filter.condition
    };
  }

  transformFilter(filter: SearchFilterRequest): SearchFilterRequest {
    return transformFilterValue(filter);
  }
  changeTonextReportSpec(index: number) {
    this.activeReportIndex = index;
    // this.activeReportSpec = this.config.reportSpecifications[index];
    const spec = this.config.reportSpecifications[index];
    spec.customizedHeaderColumns && typeof spec.customizedHeaderColumns === 'object'
      ? Object.keys(spec.customizedHeaderColumns)
      : [];
    spec.outputFileName = spec.outputFileName;
    spec.reportType = spec.reportType;
    this.activeReportSpec = spec;
  }
  filterAmountFields(value: string, index: number) {
    const filterValue = value.toLowerCase();
    this.filteredFieldNames[index] = this.fieldNames[index].filter(option =>
      option.toLowerCase().includes(filterValue)
    );
  }
  filterDateFields(value: string, index: number) {
    const filterValue = value.toLowerCase();
    this.filteredDateFields[index] = this.fieldNames[index].filter(opt =>
      opt.toLowerCase().includes(filterValue)
    );
  }
  filterCollections(value: string | undefined, index: number): void {
    if (!this.sourceCollections || !this.filteredCollections || index < 0 || index >= this.sourceCollections.length) {
      return;
    }
    const filterValue = (value ?? '').toLowerCase();
    this.filteredCollections[index] =
      this.sourceCollections[index]?.filter(o =>
        String(o).toLowerCase().includes(filterValue)
      ) ?? [];
  }
  validateSourceCollection(value: string | undefined, index: number, control: any): void {
    if (!value) return;
    const isValid =
      Array.isArray(this.sourceCollections[index]) &&
      this.sourceCollections[index].includes(value);
    if (!isValid) {
      control.control.setErrors({ invalidCollection: true });
    } else {
      control.control.setErrors(null);
    }
  }
  validateAmountField(value: string | undefined, index: number, control: any): void {
    if (!value) {
      control.control.setErrors(null);
      return;
    }
    const isValid =
      Array.isArray(this.fieldNames[index]) &&
      this.fieldNames[index].includes(value);
    if (!isValid) {
      control.control.setErrors({ invalidAmountField: true });
    } else {
      control.control.setErrors(null);
    }
  }
  validateDateField(value: string | undefined, index: number, control: any): void {
    if (!value) return;
    const isValid =
      Array.isArray(this.fieldNames[index]) &&
      this.fieldNames[index].includes(value);

    if (!isValid) {
      control.control.setErrors({ invalidDateField: true });
    } else {
      control.control.setErrors(null);
    }
  }
  getDeliveryChannels(productName: string): void {
    this.startLoading();

    this.fetchDeliveryChannels(productName).subscribe({
      next: (channels) => this.handleDeliveryChannelsSuccess(channels),
      error: (err) => this.handleDeliveryChannelsError(err)
    });
  }
  private fetchDeliveryChannels(productName: string) {
    return this.postService
      .doPostFetchByProductName(
        APIPath.FETCH_DELIVERY_CHANNELS,
        productName,
        '',
        ''
      )
      .pipe(
        map((res: any) => {
          if (!res?.success || !res.responseObject) {
            throw new Error(res?.message ?? this.tr(T.deliveryChannelsFailed));
          }
          return res.responseObject.deliveryChannel ?? [];
        })
      );
  }
  private handleDeliveryChannelsSuccess(allowedChannels: string[]): void {
    this.stopLoading();
    // this.filteredDeliveryOptions = this.deliveryOptions.filter(opt =>
    //   allowedChannels.includes(opt.key)
    // );
    this.toaster.success(this.tr(T.retrieve), this.tr(T.deliveryChannelsLoaded));
  }
  private handleDeliveryChannelsError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.message ?? err?.errorMessage ?? this.tr(T.deliveryChannelsUnable)
    );
  }
  getStorageChannels(productName: string): void {
    this.startLoading();
    this.fetchStorageChannels(productName).subscribe({
      next: (channels) => this.handleStorageChannelsSuccess(channels),
      error: (err) => this.handleStorageChannelsError(err)
    });
  }
  private fetchStorageChannels(productName: string) {
    return this.postService
      .doPostFetchByProductName(
        APIPath.FETCH_STORAGE_CHANNELS,
        productName,
        '',
        ''
      )
      .pipe(
        map((res: any) => {
          if (!res?.success || !res.responseObject) {
            throw new Error(res?.message ?? this.tr(T.deliveryChannelsFailed));
          }
          return res.responseObject.storageChannel ?? [];
        })
      );
  }
  private handleStorageChannelsSuccess(allowedChannels: string[]): void {
    this.stopLoading();
    this.filteredStorageOptions = this.storageOptions.filter(opt =>
      allowedChannels.includes(opt.key)
    );
    this.toaster.success(this.tr(T.retrieve), this.tr(T.deliveryChannelsLoaded));
  }
  private handleStorageChannelsError(err: any): void {
    this.stopLoading();
    this.toaster.error(
      this.tr(T.apiFailed),
      err?.message ?? err?.errorMessage ?? this.tr(T.deliveryChannelsUnable)
    );
  }
  isEmailDeliveryInvalid(index: number): boolean {
    // if (
    //   !this.selectedDeliveryOption[index] ||
    //   this.selectedDeliveryOption[index].length === 0
    // ) {
    //   return true;
    // }
    // if (
    //   !this.selectedStorageOption[index] ||
    //   this.selectedStorageOption[index].length === 0
    // ) {
    //   return true;
    // }
    // const delivery = this.selectedDeliveryOption[index];
    // const isEmailChannel =
    //   delivery === 'SMTP' || delivery === 'MAILGUN';
    // if (!isEmailChannel) {
    //   return false;
    // }
    // Validate email recipients for email channels
    const noRecipients =
      !this.hasEmailRecipients(index) &&
      !this.hasEmailccRecipients(index);
    return noRecipients;
  }

  AddFilters(index: number, isChecked?: boolean) {
    if (!this.FiltersDataSource) this.FiltersDataSource = [];
    if (isChecked !== undefined) {
      if (isChecked) {
        if (!this.FiltersDataSource[index] || this.FiltersDataSource[index].length === 0) {
          this.FiltersDataSource[index] = [{
            fieldName: '',
            fieldValue: '',
            fieldType: 'STRING',
            fieldEndValue: '',
            condition: '',
            operator: '',
            dateGroup: false,
          }];
        }
      } else {
        this.FiltersDataSource[index] = [];
      }
    } else {
      if (!this.FiltersDataSource[index]) {
        this.FiltersDataSource[index] = [];
      }
      this.FiltersDataSource[index].push({
        fieldName: '',
        fieldValue: '',
        fieldType: 'STRING',
        fieldEndValue: '',
        condition: '',
        operator: '',
        dateGroup: false,
      });
    }
    this.isliveReport[index] = false;
    this.FiltersDataSource[index] = [...this.FiltersDataSource[index]];
  }

  deleteFilters(ip: number, removeindex: number) {
    for (let i = 0; i < this.FiltersDataSource[ip]?.length; i++) {
      if (removeindex == +i) {
        this.FiltersDataSource[ip]?.splice(removeindex, 1);
      }
    }
    this.FiltersDataSource[ip] = [...this.FiltersDataSource[ip]];
  }
  displayFieldName(index: number) {
    return (fieldKey: string): string => {
      if (!fieldKey) return '';
      const rc = this.config?.reportSpecifications?.[index];
      if (this.selectedReportType[index] === 'GENERAL' && !rc.customizedColumns) {
        return fieldKey;
      }
      const map: Record<string, string> = rc.customizedHeaderColumnsMap || {};
      return map[fieldKey] ?? fieldKey;
    };
  }

  // filterFields(inputValue: string, index: number) {
  //   const filterValue = (inputValue || '').toLowerCase();
  //   const rc = this.config?.reportSpecifications?.[index];
  //   let allEntries: { key: string; value: string }[] = [];
  //   if (this.selectedReportType[index] === 'GENERAL' && !rc.customizedColumns) {
  //     allEntries = rc.headerColumns.map(name => ({
  //       key: name,
  //       value: name
  //     }));
  //   } else if (this.selectedReportType[index] === 'GENERAL' && rc.customizedColumns) {
  //     const map: Record<string, string> = rc.customizedHeaderColumnsMap || {};
  //     allEntries = Object.entries(map).map(([key, value]) => ({
  //       key,
  //       value
  //     }));
  //   }
  //   this.filteredFilterFieldNames[index] = allEntries.filter(item =>
  //     item.value.toLowerCase().includes(filterValue)
  //   );
  // }
  filterFields(inputValue: string, reportIndex: number, filterIndex?: number) {
    const filterValue = (inputValue || '').toLowerCase();
    const rc = this.config?.reportSpecifications?.[reportIndex];
    let allEntries: { key: string; value: string }[] = [];
    if (this.selectedReportType[reportIndex] === 'GENERAL' && !rc.customizedColumns) {
      allEntries = rc.headerColumns.map(name => ({
        key: name,
        value: name
      }));
    } else if (this.selectedReportType[reportIndex] === 'GENERAL' && rc.customizedColumns) {
      const map: Record<string, string> = rc.customizedHeaderColumnsMap || {};
      allEntries = Object.entries(map).map(([key, value]) => ({
        key,
        value
      }));
    }
    // Exclude already used fields
    const usedFields = this.getUsedFieldNames(reportIndex, filterIndex);
    this.filteredFilterFieldNames[reportIndex] = allEntries
      .filter(item =>
        item.value.toLowerCase().includes(filterValue) &&
        !usedFields.includes(item.key)
      );
  }


  validateFilterField(value: string | undefined, index: number, control: any): void {
    if (!value) return;
    const validKeys =
      this.filteredFilterFieldNames[index]?.map(f => f.key) || [];
    const isValid = validKeys.includes(value);
    if (!isValid) {
      control.control.setErrors({ invalidFilterField: true });
    } else {
      control.control.setErrors(null);
    }
  }

  updatedCustomHeaderColumns(spec: ReportSpecifications, index: number) {
    spec.customizedHeaderColumnsMap = {};
    (spec.customizedHeaderColumns ?? []).forEach((key: any) => {
      const label = this.customizedFieldNames[index][key];
      spec.customizedHeaderColumnsMap[key] = label;
    });
  }
  hasFilters(index: number): boolean {
    const spec = this.config.reportSpecifications[index];
    if (!spec.filtersRequired || !Array.isArray(this.FiltersDataSource[index])) {
      return false;
    }
    return this.FiltersDataSource[index].some(filter => {
      const fieldName = filter.fieldName ? String(filter.fieldName).trim() : '';
      const fieldValue = filter.fieldValue != null ? String(filter.fieldValue).trim() : '';
      const fieldType = filter.fieldType ? String(filter.fieldType).trim() : '';
      const dateGroup = filter.dateGroup ? String(filter.dateGroup).trim() : '';
      return fieldName !== '' || fieldValue !== '' || fieldType !== '';
    });
  }
  isTypesInvalid(i: number, ir: number): boolean {
    const types = this.transactionRules?.[i]?.[ir]?.types;
    return !Array.isArray(types) || types.length === 0;
  }

  isStatusInvalid(i: number, ir: number): boolean {
    const status = this.transactionRules?.[i]?.[ir]?.status;
    return !Array.isArray(status) || status.length === 0;
  }

  areTransactionRulesInvalid(activeReportIndex: number): boolean {
    return areTransactionRulesInvalidFor(this.config.reportSpecifications[activeReportIndex].reportType, this.transactionRules);
  }
  remove(collection: string, index: number): void {
    const spec = this.config?.reportSpecifications?.[index];
    if (!spec?.sourceCollections) {
      return;
    }
    spec.sourceCollections = spec.sourceCollections.filter(
      c => c !== collection
    );
    if (spec.sourceCollections.length === 0) {
      this.fieldNames[index] = [];
      this.enableFields = false;
    } else {
      this.getFieldNames(spec.sourceCollections, index);
    }
  }

  onCollectionSelected(collection: string, index: number): void {
    const spec = this.config?.reportSpecifications?.[index];
    if (!spec) {
      return;
    }
    spec.sourceCollections = spec.sourceCollections ?? [];
    if (!spec.sourceCollections.includes(collection)) {
      spec.sourceCollections.push(collection);
    }
    this.multiSourceCollection[index] = '';
    this.getFieldNames(spec.sourceCollections, index);
  }

  collectionFieldOptions: {
    [index: number]: {
      [collection: string]: { key: string; value: string }[];
    };
  } = {};
  buildCollectionFieldOptions(index: number): void {
    const spec = this.config?.reportSpecifications?.[index];
    if (!spec) {
      return;
    }
    const collections = spec.sourceCollections;
    const fieldLabelMap = this.customizedFieldNames[index] || {};
    const grouped: any = {};
    collections.forEach(collection => {
      grouped[collection] = [];
      Object.entries(fieldLabelMap).forEach(([fullKey, label]) => {
        const [col, field] = fullKey.split('.');
        if (col === collection) {
          grouped[collection].push({
            key: field,
            value: label
          });
        }
      });
    });
    this.collectionFieldOptions[index] = grouped;
    console.log(this.collectionFieldOptions[index]);
  }
  buildMultiCollectionHeaderColumns(index: number): MultiCollectionHeaderColumns {
    const selectedColumns =
      this.config.reportSpecifications[index].customizedHeaderColumnsMulti;
    const grouped = groupColumnsByCollection(selectedColumns, this.customizedFieldNames[index] ?? {});
    if (grouped === null) {
      console.error(
        'customizedHeaderColumnsMulti is not an array:',
        selectedColumns
      );
      return {};
    }
    return grouped;
  }
  normalizeCustomizedHeaderColumns(index: number): void {
    const spec = this.config.reportSpecifications[index];
    if (
      spec.customizedHeaderColumnsMulti &&
      !Array.isArray(spec.customizedHeaderColumnsMulti)
    ) {
      console.warn(
        'Recovering customizedHeaderColumns from object → array',
        spec.customizedHeaderColumnsMulti
      );
      spec.customizedHeaderColumnsMulti =
        Object.keys(spec.customizedHeaderColumnsMulti);
    }
    spec.customizedHeaderColumnsMulti =
      spec.customizedHeaderColumnsMulti ?? [];
  }
  amountFieldSelection: Record<string, string> = {};
  dateFieldSelection: Record<string, string> = {};
  buildMultiCollectionAmountFieldName(index:number): Record<string, string> {
    const result: Record<string, string> = {};
    Object.entries(this.amountFieldSelection).forEach(
      ([collection, field]) => {
        if (collection && field) {
          result[collection] = field;
        }
      }
    );
    return result;
  }
  buildMultiCollectionDateFieldName(index:number): Record<string, string> {
    const result: Record<string, string> = {};
    Object.entries(this.dateFieldSelection).forEach(
      ([collection, field]) => {
        if (collection && field) {
          result[collection] = field;
        }
      }
    );
    return result;
  }
  buildMultiCollectionSensitiveColumns(
    index: number
  ): MultiCollectionHeaderColumns {
    const selectedColumns =
      this.config.reportSpecifications[index].sensitiveColumns;
    const grouped = groupColumnsByCollection(selectedColumns, this.customizedFieldNames[index] ?? {});
    if (grouped === null) {
      console.error(
        'customizedSensitiveColumns is not an array:',
        selectedColumns
      );
      return {};
    }
    return grouped;
  }
  filtersPresent: boolean[] = [];
  ngOnChanges() {
    this.filtersPresent = this.config.reportSpecifications.map((_, i) =>
      this.hasFilters(i)
    );
  }
  getOperatorsForFieldType(fieldType: string): ReadonlyArray<RcOperatorOption> {
    return this.operatorOptionsByFieldType[fieldType] || [];
  }
  onFieldTypeChange(f: any) {
    const validOperators = this.getOperatorsForFieldType(f.fieldType);
    if (!validOperators.some(op => op.value === f.operator)) {
      f.operator = null; // reset invalid operator
    }
  }

  onFilterFieldNameChange(reportIndex: number, filterIndex: number): void {
    const filter = this.FiltersDataSource?.[reportIndex]?.[filterIndex];
    if (!filter || !filter.fieldName) {
      return;
    }
    // 1 Lookup metadata from unfiltered backend list
    const meta = this.unfilteredFieldMetaByIndex?.[reportIndex]
      ?.find(m => m.fieldName === filter.fieldName);
    // 2️ Assign datatype (fallback safe)
    filter.fieldType = meta?.dataType ?? 'STRING';
    // 3️ Reset values (datatype switch safety)
    filter.fieldValue = '';
    filter.fieldEndValue = '';
    filter.dateGroup = meta?.dateGroup;
    // 4️ Assign default operator based on datatype
    const operators = this.getOperatorsForFieldType(filter.fieldType);
  }
  getJsonValue(obj: Record<string, any>): string {
    if (!obj) return '';
    return Object.values(obj)[0] ?? '';
  }
  private getUsedFieldNames(reportIndex: number, currentFilterIndex?: number): string[] {
    if (!this.FiltersDataSource?.[reportIndex]) return [];
    return this.FiltersDataSource[reportIndex]
      .filter((_, idx) => idx !== currentFilterIndex) // exclude current row
      .map(f => f.fieldName)
      .filter(name => !!name);
  }
  validateDuplicateField(reportIndex: number, filterIndex: number): boolean {
    const used = this.getUsedFieldNames(reportIndex, filterIndex);
    const current = this.FiltersDataSource[reportIndex][filterIndex]?.fieldName;
    return used.includes(current);
  }

  removeCustomHeader(col: string, rc: any, index: number) {
    if (!rc.customizedHeaderColumns) return;
    rc.customizedHeaderColumns =
      rc.customizedHeaderColumns.filter((c: string) => c !== col);
  }
  initializeFilter(i: number) {
    this.filteredCustomFields[i] = this.customizedFieldNames[i];
  }
  filterCustomFields(i: number) {
    const search = (this.searchText[i] || '').toLowerCase();
    if (!search) {
      this.filteredCustomFields[i] = this.customizedFieldNames[i];
      return;
    }
    this.filteredCustomFields[i] = Object.entries(this.customizedFieldNames[i])
      .filter(([key, value]: any) =>
        value.toLowerCase().includes(search)
      )
      .reduce((acc: any, [key, value]) => {
        acc[key] = value;
        return acc;
      }, {});
  }
  addJoin(index: number, spec: ReportSpecifications) {
    if (!spec.joins) {
      spec.joins = [];
      this.getCustomFieldsForBase(index, spec.baseCollection);
    }
    const join = new JoinConfig();
    join.joinType = 'LEFT';
    spec.joins.push(join);
  }
  removeJoin(spec: ReportSpecifications, index: number) {
    spec.joins.splice(index, 1);
  }
  getCustomFieldsForBase(index: number, baseCollection: string) {
    this.fetchCustomFields(baseCollection).subscribe(res => {
      if (!res?.success || !res?.responseObject) return;
      this.baseFieldNames[index] = {};
      const data = res.responseObject;
      if (data.fields) {
        Object.entries(data.fields).forEach(([fieldKey, label]) => {
          this.baseFieldNames[index][fieldKey] = label as string;
        });
      }
      this.processUnfilteredMeta(data.unfileteredFields, index);
    });
    this.rebuildHeaderFields(index);
  }
  getCustomFieldsForJoin(index: number, joinIndex: number, fromCollection: string) {
    this.fetchCustomFields(fromCollection).subscribe(res => {
      if (!res?.success || !res?.responseObject) return;
      this.joinFieldNames[index] ??= {};
      this.joinFieldNames[index][joinIndex] = {};
      const data = res.responseObject;
      if (data.fields) {
        Object.entries(data.fields).forEach(([fieldKey, label]) => {
          this.joinFieldNames[index][joinIndex][fieldKey] = label as string;
        });
      }
    });
    this.rebuildHeaderFields(index);
  }
  objectKeys(obj: any): string[] {
    return obj ? Object.keys(obj) : [];
  }
  private filterFieldMap(fieldMap: Record<string, string> | undefined, search: string) {
    return filterFieldMap(fieldMap, search);
  }
  filterBaseCustomFields(i: number) {
    this.filteredBaseFields[i] = this.filterFieldMap(this.baseFieldNames[i], this.searchTextBase[i] || '');
  }
  filterJoinCustomFields(i: number, j: number) {
    const search = this.searchTextJoin[i]?.[j] || '';
    const joinMap = this.joinFieldNames[i]?.[j];
    this.filteredJoinFields[i] ??= {};
    this.filteredJoinFields[i][j] = this.filterFieldMap(joinMap, search);
  }
  private rebuildHeaderFields(index: number) {
    this.customizedFieldNames[index] = {};
    const spec = this.config.reportSpecifications[index];
    // 1️ Add Base Fields
    const baseFields = this.baseFieldNames[index] || {};
    Object.entries(baseFields).forEach(([key, label]) => {
      this.customizedFieldNames[index][key] = label as string;
    });
    // 2️  Add Join Fields (with alias prefix)
    if (spec.relationalJoin && spec.joins?.length) {
      spec.joins.forEach((join, joinIndex) => {
        const joinFields =
          this.joinFieldNames[index]?.[joinIndex] || {};
        Object.entries(joinFields).forEach(([fieldKey, label]) => {
          const aliasKey = `${join.fromCollection}.${fieldKey}`;
          this.customizedFieldNames[index][aliasKey] =
            label as string;
        });
      });
    }
    // Refresh filtered list
    this.filteredCustomFields[index] =
      { ...this.customizedFieldNames[index] };
  }
  selectedOrderMap: Record<number, string[]> = {};
  moveUp(index: number, rc: any, i: number) {
    if (index === 0) return;
    const arr = [...rc.customizedHeaderColumns];
    [arr[index - 1], arr[index]] = [arr[index], arr[index - 1]];
    rc.customizedHeaderColumns = arr;
    this.selectedOrderMap[i] = arr;
  }

  moveDown(index: number, rc: any, i: number) {
    if (index === rc.customizedHeaderColumns.length - 1) return;
    const arr = [...rc.customizedHeaderColumns];
    [arr[index], arr[index + 1]] = [arr[index + 1], arr[index]];
    rc.customizedHeaderColumns = arr;
    this.selectedOrderMap[i] = arr;
  }
  productSelect(index: number, checked: boolean) {
    const spec = this.config.reportSpecifications[index];
    spec.productSpecific = checked;
    if (checked) {
      // Product turned ON → disable merchant
      spec.merchantSpecific = false;
      spec.merchantSelectionType = null as any;
      spec.merchantIds = [];
    }
  }
  merchantSelect(index: number, checked: boolean) {
    const spec = this.config.reportSpecifications[index];
    spec.merchantSpecific = checked;
    if (checked) {
      // Merchant turned ON → disable product
      spec.productSpecific = false;
    } else {
      // Merchant turned OFF → clear merchant data
      spec.merchantSelectionType = null as any;
      spec.merchantIds = [];
    }
  }
  merchantDetails!:any;
  merchantData(merchants: any,index:number) {
    if (merchants === 'SPECIFIC') {
      let obj = {
        "productName":this.config.productName
      }
      this.postService.doPost(APIPath.MERCHANT_GETALL,obj).subscribe((res: any) => {
       this.merchantDetails = res.responseObject;
      }, err => {
        console.log(err);
      })
    }

  }
    private getSelectedExecutionModes(spec: any): string[] {
    if (!spec) {
      return [];
    }
    spec.supportedExecutionModes ??= [];
    return spec.supportedExecutionModes;
  }
  isExecutionModeSelected(spec: any, mode: string): boolean {
    return this.getSelectedExecutionModes(spec).includes(mode);
  }

  /* ---- Template helpers for the native (Bootstrap) controls that replaced the Material ones ---- */

  /** Whether a change event came from a checked checkbox / switch. */
  isChecked(event: Event): boolean {
    return !!(event?.target as HTMLInputElement | null)?.checked;
  }
  /** Whether a value is part of a multi-selection (checkbox lists). */
  isOptionSelected(selection: readonly unknown[] | null | undefined, value: unknown): boolean {
    return Array.isArray(selection) && selection.includes(value);
  }
  /**
   * Adds or removes a value of a multi-selection held in `model[key]` (always a new array, so ngModel sees the change).
   * A change of the customized header columns refreshes their label map, as the former select's selectionChange did.
   */
  toggleOption(model: object, key: string, value: unknown, index: number): void {
    const target = model as Record<string, unknown>;
    target[key] = toggleSelection(target[key] as unknown[] | undefined, value);
    if (key === 'customizedHeaderColumns') {
      this.updatedCustomHeaderColumns(model as ReportSpecifications, index);
    }
  }
  /** Whether a collection typed or picked from the suggestion list is one of the product's collections. */
  isKnownCollection(value: string | undefined, index: number): boolean {
    return !!value && Array.isArray(this.sourceCollections?.[index]) && this.sourceCollections[index].includes(value);
  }
  /** Fields still available for filter row `filterIndex` (fields chosen in the other rows are left out). */
  filterFieldOptionsFor(reportIndex: number, filterIndex: number): HeaderOption[] {
    const rc = this.config?.reportSpecifications?.[reportIndex];
    if (!rc || this.selectedReportType[reportIndex] !== 'GENERAL') return [];
    const all: HeaderOption[] = rc.customizedColumns
      ? Object.entries(rc.customizedHeaderColumnsMap || {}).map(([key, value]) => ({ key, value: String(value) }) as HeaderOption)
      : (rc.headerColumns || []).map((name: string) => ({ key: name, value: name }) as HeaderOption);
    const used = this.getUsedFieldNames(reportIndex, filterIndex);
    return all.filter((o) => !used.includes(o.key));
  }
  trackByKey = (_: number, o: { key: string }) => o.key;

  toDateInput(value: unknown): string { return toDateInputValue(value); }
  fromDateInput(value: string): Date | null { return fromDateInputValue(value); }
  toDateTimeInput(value: unknown): string { return toDateTimeInputValue(value); }
  fromDateTimeInput(value: string): Date | null { return fromDateTimeInputValue(value); }
  toTimeInput(value: unknown): string { return toTimeInputValue(value); }
  fromTimeInput(value: string): Date | null { return fromTimeInputValue(value); }
  /** End of a DATERANGE filter: kept as the local Date the former range picker produced (sent as is). */
  setFilterEndDate(filter: SearchFilterRequest, value: string): void {
    (filter as unknown as { fieldEndValue: Date | null }).fieldEndValue = fromDateInputValue(value);
  }

  /* ---- Wizard: stepper state, Next / Save, when errors show, report scope and the review summary ---- */

  /** The step being shown (title and description of the card). */
  get currentStep(): RcWizardStep {
    return RC_WIZARD_STEPS[this.step] ?? RC_WIZARD_STEPS[0];
  }

  /** Keys of the finished steps of the active report, for the step rail (same array while nothing changes). */
  get completedStepKeys(): string[] {
    const i = this.activeReportIndex;
    const c = this.stepCompletion;
    const flags = [c.systemConfig[i], c.dataSource[i], c.storage[i], c.email[i], c.reviewandsave[i]].map(Boolean);
    this.completedKeysCache = stableList(this.completedKeysCache, completedStepKeysOf(this.stepKeys, flags));
    return this.completedKeysCache;
  }

  /** Keys of the steps `goToStep` would refuse, so the rail never offers them. */
  get lockedStepKeys(): string[] {
    const locked = lockedStepKeysOf(this.stepKeys, this.step, (i) => !!this.isStepEnabled(i, this.activeReportIndex));
    this.lockedKeysCache = stableList(this.lockedKeysCache, locked);
    return this.lockedKeysCache;
  }

  /** The step rail asked for another step; the same rule as the review's "Edit" links applies. */
  onStepSelect(event: RptStepSelectEvent): void {
    this.goToStep(event.index, this.activeReportIndex);
  }

  /** Whether "Next" is blocked on the current step (the rule the former template expression had). */
  isNextBlocked(): boolean {
    const i = this.activeReportIndex;
    return !!this.configForm?.form?.invalid || !!this.isReportFormat[i]
      || (this.step === 2 && !!this.isScheduleCron[i])
      || (this.step === 3 && this.isEmailDeliveryInvalid(i));
  }

  /** Whether the final "Save" is blocked (the rule the former template expression had). */
  isSaveBlocked(): boolean {
    const i = this.activeReportIndex;
    return !!this.configForm?.form?.invalid || !!this.isReportFormat[i] || !!this.isScheduleCron[i]
      || !!this.isStorageOptions[i] || this.isEmailDeliveryInvalid(i);
  }

  /** "Next": moves on when the step is complete, otherwise shows every error of the step (nothing is saved). */
  onNextClick(): void {
    if (this.isNextBlocked()) {
      this.revealStepErrors();
      return;
    }
    this.nextStep(this.activeReportIndex);
  }

  /** "Save configuration" on the review step: saves when nothing blocks it, otherwise shows the errors. */
  onSaveClick(): void {
    if (this.isSaveBlocked()) {
      this.revealStepErrors();
      return;
    }
    this.save(true);
  }

  private revealStepErrors(): void {
    this.attemptedSteps[this.step] = true;
    this.configForm?.form?.markAllAsTouched();
  }

  /**
   * Whether a field shows its error: only once the user touched or changed it, or tried to continue from this step.
   * A form that was just opened shows no errors.
   */
  showErrors(control: { invalid: boolean | null; touched: boolean | null; dirty: boolean | null } | null | undefined): boolean {
    return !!control?.invalid && (!!control.touched || !!control.dirty || !!this.attemptedSteps[this.step]);
  }

  /** Choice groups (format, schedule, storage cards) the user has clicked in, per report. */
  private readonly touchedChoices = new Set<string>();

  /** Records that the user clicked in a choice group, so its "please select" error may show. */
  touchChoice(group: string): void {
    this.touchedChoices.add(`${group}_${this.activeReportIndex}`);
  }

  /** Whether the "please select" error of a choice group shows: nothing chosen and the user interacted or tried Next. */
  showChoiceError(missing: boolean | undefined, group: string): boolean {
    return !!missing && (this.touchedChoices.has(`${group}_${this.activeReportIndex}`) || !!this.attemptedSteps[this.step]);
  }

  /**
   * Why "Next" / "Save" is not available, as one translated line (empty when it is): the step's own condition first
   * (no formats configured, no format, schedule, storage or recipient chosen), then the empty and the invalid fields.
   */
  nextBlockedReason(): string {
    const blocked = this.step === RC_REVIEW_STEP ? this.isSaveBlocked() : this.isNextBlocked();
    if (!blocked) {
      return '';
    }
    const separator = this.tr(RC_NEXT_BLOCKED_KEYS.listSeparator);
    const names = (keys: string[]): string => keys.map((k) => this.tr(k)).join(separator);
    const reasons: string[] = [];
    const stepReason = this.stepBlockedReasonKey();
    if (stepReason) {
      reasons.push(this.tr(stepReason));
    }
    const issues = collectControlIssues(this.configForm?.form?.controls ?? {}, RC_CONTROL_LABEL_KEYS);
    if (issues.missing.length) {
      reasons.push(this.tr(RC_NEXT_BLOCKED_KEYS.fillIn, { fields: names(issues.missing) }));
    }
    if (issues.invalid.length) {
      reasons.push(this.tr(RC_NEXT_BLOCKED_KEYS.fix, { fields: names(issues.invalid) }));
    }
    if (!reasons.length) {
      reasons.push(this.tr(RC_NEXT_BLOCKED_KEYS.generic));
    }
    return reasons.join(RC_NEXT_BLOCKED_SEPARATOR);
  }

  /** The step-specific condition (not a form field) that blocks "Next" / "Save", as a translation key. */
  private stepBlockedReasonKey(): string | null {
    const i = this.activeReportIndex;
    const review = this.step === RC_REVIEW_STEP;
    if (this.isReportFormat[i]) {
      return this.formatsStatus === 'empty' ? RC_NEXT_BLOCKED_KEYS.noFormats : RC_NEXT_BLOCKED_KEYS.selectFormat;
    }
    if ((this.step === 2 || review) && this.isScheduleCron[i]) return RC_NEXT_BLOCKED_KEYS.selectSchedule;
    if (review && this.isStorageOptions[i]) return RC_NEXT_BLOCKED_KEYS.selectStorage;
    if ((this.step === 3 || review) && this.isEmailDeliveryInvalid(i)) return RC_NEXT_BLOCKED_KEYS.addRecipient;
    return null;
  }

  /** Whether the user may open the System configuration list (otherwise the empty state says whom to ask). */
  get canOpenSystemConfig(): boolean {
    return this.access.can(REPORTS_PRIVILEGES.systemConfigQuery);
  }

  /** Opens the System configuration list, where the application's report formats are set up. */
  openSystemConfiguration(): void {
    void this.router.navigate([RC_SYSTEM_CONFIG_ROUTE]);
  }

  /** The report scope the two model flags describe (null when the report is limited to neither). */
  scopeOf(spec: ReportSpecifications | null | undefined): RcReportScope | null {
    return scopeOf(spec);
  }

  /** Picks the scope; the two flags stay mutually exclusive through productSelect / merchantSelect. */
  setScope(index: number, scope: RcReportScope): void {
    if (scope === 'MERCHANT') {
      this.merchantSelect(index, true);
    } else {
      this.productSelect(index, true);
    }
  }

  /** Back to "neither" (both flags off, merchant selection cleared), as switching both toggles off did. */
  clearScope(index: number): void {
    this.productSelect(index, false);
    this.merchantSelect(index, false);
  }

  /** A non-secret value as the review shows it (a dash when not set, lists joined). */
  display(value: unknown): string {
    return displayValue(value, RC_EMPTY_VALUE);
  }

  /** Translated label of a backend code through a key map, falling back to the raw code (or a dash). */
  labelOf(keys: Readonly<Record<string, string>>, code: string | null | undefined): string {
    return code && keys[code] ? this.tr(keys[code]) : this.display(code);
  }

  /** The schedule of a report in words ("Weekly on MON at 07:30"), from the builder fields; a dash when not set. */
  scheduleSummary(spec: ReportSpecifications | null | undefined): string {
    const frequency: string | undefined = spec?.reportFrequency;
    if (!spec || !frequency) {
      return RC_EMPTY_VALUE;
    }
    const option = RC_FREQUENCY_OPTIONS.find((o) => o.value === frequency);
    const frequencyLabel = option ? this.tr(option.labelKey) : frequency;
    if (this.selectedSchedulesCron[this.activeReportIndex] === 'MANUAL') {
      return this.tr(RC_SCHEDULE_SUMMARY_KEYS['MANUAL'], { frequency: frequencyLabel });
    }
    const key = RC_SCHEDULE_SUMMARY_KEYS[frequency];
    if (!key) {
      return frequencyLabel;
    }
    const day = frequency === 'WEEKLY' ? spec.dayofWeek : spec.dayOfMonth;
    return this.tr(key, { day: this.display(day), time: scheduleTimeText(spec.time) || RC_EMPTY_VALUE });
  }

  /** The collection(s) a report reads, for the review. */
  reviewCollections(spec: ReportSpecifications | null | undefined): string {
    if (!spec) return RC_EMPTY_VALUE;
    if (spec.relationalJoin) return this.display(spec.baseCollection);
    if (spec.isMultiCollection) return this.display(spec.sourceCollections);
    return this.display(spec.sourceCollection || spec.baseCollection);
  }

  /** Labels of the columns the report contains, in order, for the review. */
  reviewColumns(spec: ReportSpecifications | null | undefined): string[] {
    if (!spec) return [];
    const i = this.activeReportIndex;
    if (spec.isMultiCollection && spec.customizedHeaderColumnsMulti?.length) {
      return spec.customizedHeaderColumnsMulti.map((col: string) => this.getGroupedColumnLabel(col, i));
    }
    if (Array.isArray(spec.customizedHeaderColumns) && spec.customizedHeaderColumns.length) {
      const labels: Record<string, string> = { ...(spec.customizedHeaderColumnsMap ?? {}), ...(this.customizedFieldNames?.[i] ?? {}) };
      return spec.customizedHeaderColumns.map((col: string) => labels[col] ?? col);
    }
    return Array.isArray(spec.headerColumns) ? [...spec.headerColumns] : [];
  }
}
