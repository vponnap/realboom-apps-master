import { Location } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import LuckyExcel from 'luckyexcel';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { APIPath } from '../../shared/api-enum';
import { SearchFilterRequest } from '../../shared/model';
import { LoaderService } from '../../shared/service/loader.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { captureDownloads } from '../../../testing/downloads';
import { LuckysheetLoaderService } from '../report-preview/luckysheet-loader.service';
import { ReportsConfigurationNewComponent } from './reports-configuration-new.component';


type Spy = ReturnType<typeof vi.fn>;
interface Posts {
  getAllData: Spy; doPost: Spy; doPostInq: Spy; doPostAutoSave: Spy; doPostFetchByProductName: Spy;
  doPostGetAllWithSearch: Spy; doPostTestConnection: Spy; doPostTestCustomFields: Spy; previewReport: Spy;
}

const FORMATS = { success: true, responseObject: [{ reportFormat: ['CSV', 'PDF'], reportType: ['GENERAL'], maxAllowedHeaderCountForPdf: 10, maxAllowedHeaderCountForXlsx: 20 }] };
const META = [
  { fieldName: 'amt', headerName: 'Amount', amountGroup: true, dateGroup: false, dataType: 'DECIMAL', sensitive: true },
  { fieldName: 'dt', headerName: 'Date', amountGroup: false, dateGroup: true, dataType: 'DATETIME' },
];

describe('ReportsConfigurationNewComponent flows', () => {
  let post: Posts;
  let toaster: { success: Spy; error: Spy };
  let notifier: { warning: Spy };
  let location: { back: Spy };
  let luckysheet: { create: Spy };
  let loaderService: { load: Spy; release: Spy };
  let c: ReportsConfigurationNewComponent;

  function setup(id: string | null = null, query: Record<string, string> = { productName: 'P1' }): void {
    post = {
      getAllData: vi.fn(() => of({ success: true, responseObject: ['P1'] })),
      doPost: vi.fn(() => of(FORMATS)),
      doPostInq: vi.fn(() => of({ success: true, responseObject: { productName: 'P1', reportSpecifications: [] } })),
      doPostAutoSave: vi.fn(() => of({ success: true, message: 'ok', responseObject: { productName: 'P1', reportSpecifications: [] } })),
      doPostFetchByProductName: vi.fn(() => of({ success: true, responseObject: { storageChannel: ['SFTP'], deliveryChannel: ['SMTP'] } })),
      doPostGetAllWithSearch: vi.fn(() => of({ success: true, responseObject: { records: [{ templateCode: 'T1' }] } })),
      doPostTestConnection: vi.fn(() => of({ success: true, responseObject: { collections: ['a', 'b'], fields: ['f1', 'f2'] } })),
      doPostTestCustomFields: vi.fn(() => of({ success: true, responseObject: { collections: ['a', 'b'], fields: { x: 'X' }, unfileteredFields: META } })),
      previewReport: vi.fn(() => of({ body: new Blob(['x'], { type: 'application/pdf' }) })),
    };
    toaster = { success: vi.fn(), error: vi.fn() };
    notifier = { warning: vi.fn() };
    location = { back: vi.fn() };
    luckysheet = { create: vi.fn() };
    loaderService = { load: vi.fn(() => Promise.resolve(luckysheet)), release: vi.fn() };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: LoaderService, useValue: { show: vi.fn(), hide: vi.fn() } },
        { provide: HttpClient, useValue: {} },
        { provide: Location, useValue: location },
        { provide: RouNotificationService, useValue: notifier },
        { provide: LuckysheetLoaderService, useValue: loaderService },
        { provide: RouPrivilegeAccessService, useValue: { can: vi.fn(() => true) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) }, queryParams: new BehaviorSubject(query) } },
      ],
    });
    TestBed.overrideComponent(ReportsConfigurationNewComponent, { set: { template: '', styles: [], styleUrl: undefined, templateUrl: undefined } });
    c = TestBed.createComponent(ReportsConfigurationNewComponent).componentInstance;
    c.config.productName = query['productName'] ?? '';
  }

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  describe('error paths of the loaders', () => {
    it('reports a failed product, format, channel, template, collection and field load', () => {
      setup();
      post.getAllData.mockReturnValue(throwError(() => ({ message: 'products down' })));
      c.getProductNames();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'products down');
      post.doPost.mockReturnValue(throwError(() => ({ errorMessage: 'formats down' })));
      c.getReportFormats();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'formats down');
      post.doPost.mockReturnValue(of({ success: false, message: 'no formats' }));
      c.getReportFormats();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no formats');
      post.doPostFetchByProductName.mockReturnValue(throwError(() => ({ message: 'channels down' })));
      c.getStorageChannels('P1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'channels down');
      c.getDeliveryChannels('P1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'channels down');
      post.doPostGetAllWithSearch.mockReturnValue(throwError(() => ({ errorMessage: 'tpl down' })));
      c.getReportTemplates('PDF', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'tpl down');
      post.doPostGetAllWithSearch.mockReturnValue(of({ success: true, responseObject: { records: [] }, message: 'none' }));
      c.getReportTemplates({ key: 'PDF' }, 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'none');
      post.doPostTestConnection.mockReturnValue(throwError(() => ({ errorMessage: 'mongo down' })));
      c.getSourceCollections('P1', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'mongo down');
      post.doPostTestConnection.mockReturnValue(of({ success: false, message: 'no collections' }));
      c.getSourceCollections('P1', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'no collections');
      expect(c.isLoading).toBe(false);
    });

    it('loads templates, collections and fields on success', () => {
      setup();
      c.addReports();
      c.getReportTemplates('PDF', 0);
      expect(c.reportTemplates[0]).toEqual([{ templateCode: 'T1' }]);
      expect(c.config.reportSpecifications[0].templateCode).toBe('T1');
      c.getSourceCollections('P1', 0);
      expect(c.sourceCollections[0]).toEqual(['a', 'b']);
      expect(c.enableCollection).toBe(true);
    });

    it('getFieldNames fetches the plain field list only when columns are not customized, and reports failures', () => {
      setup();
      c.addReports();
      c.getFieldNames('a', 0);
      // customizedColumns is forced on, so the custom fields endpoint is used
      expect(c.config.reportSpecifications[0].customizedColumns).toBe(true);
      expect(post.doPostTestCustomFields).toHaveBeenCalled();
      c.getFieldNames('a', 5);
      expect(c.fieldNames[5]).toBeUndefined();
      const handle = c['handleFieldResponses'].bind(c) as (r: unknown[], i: number) => void;
      handle([{ success: true, responseObject: { fields: ['p', 'p', 'q'] } }], 0);
      expect(c.fieldNames[0]).toEqual(['p', 'q']);
      expect(c.enableFields).toBe(true);
      handle([{ success: false }], 0);
      expect(toaster.error).toHaveBeenCalled();
      (c['handleFieldError'] as (e: unknown) => void).call(c, { errorMessage: 'conn' });
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'conn');
      c['prepareFieldState'](0);
      expect(c.fieldNames[0]).toEqual([]);
      expect(c.enableFields).toBe(false);
      c['fetchFieldNames']('a').subscribe();
      expect(post.doPostTestConnection).toHaveBeenCalledWith(APIPath.MONGO_TESTCONNECTION, 'P1', 'a', 'FIELDS');
    });

    it('customColumns and customFields report failures and fill the custom field maps on success', () => {
      setup();
      c.addReports();
      c.customColumns(0);
      expect(c.sourceCollections[0]).toEqual(['a', 'b']);
      post.doPostTestCustomFields.mockReturnValue(throwError(() => ({ errorMessage: 'custom down' })));
      c.customColumns(0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'custom down');
      post.doPostTestCustomFields.mockReturnValue(of({ success: false, message: 'refused' }));
      c.customColumns(0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
      c.customFields('a', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
      post.doPostTestCustomFields.mockReturnValue(throwError(() => ({ errorMessage: 'fields down' })));
      c.customFields(['a'], 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'fields down');
      post.doPostTestCustomFields.mockReturnValue(of({ success: true, responseObject: { fields: { x: 'X' }, unfileteredFields: META } }));
      c.config.reportSpecifications[0].isMultiCollection = true;
      c.config.reportSpecifications[0].sourceCollections = ['a'];
      c.customFields(['a'], 0);
      expect(c.customizedFieldNames[0]).toEqual({ 'a.x': 'X' });
      expect(c.customizedColumnsWithDecimal[0]).toEqual({ amt: 'Amount' });
      expect(c.customizedColumnsWithDate[0]).toEqual({ dt: 'Date' });
      expect(c.collectionFieldOptions[0]['a']).toEqual([{ key: 'x', value: 'X' }]);
    });

    it('prefixes the fields of a joined collection with its alias', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      spec.relationalJoin = true;
      spec.joins = [Object.assign({ fromCollection: 'a', localField: 'l', foreignField: 'f', joinType: 'LEFT' }, { alias: 'al' })];
      c.customFields('a', 0);
      expect(c.customizedFieldNames[0]['al.x']).toBe('X');
      expect(c.customizedFieldNames[0]['x']).toBe('X');
    });
  });

  describe('create mode helpers', () => {
    it('adds, removes and deletes reports and keeps the active index valid', () => {
      setup();
      c.addReports();
      c.addReports();
      expect(c.activeReportIndex).toBe(1);
      c.activeReportIndex = 1;
      c.deleteReports(0);
      expect(c.activeReportIndex).toBe(0);
      c.addReports();
      c.activeReportIndex = 1;
      c.deleteReports(1);
      expect(c.activeReportIndex).toBe(0);
      c.deleteReports(0);
      expect(c.activeReportSpec).toBeNull();
      c.addReports();
      c.removeReports(0);
      expect(c.config.reportSpecifications.length).toBe(0);
      c.onCancel();
      expect(location.back).toHaveBeenCalled();
    });

    it('reorders reports and columns', () => {
      setup();
      c.addReports();
      c.addReports();
      c.config.reportSpecifications[0].outputFileName = 'one';
      c.config.reportSpecifications[1].outputFileName = 'two';
      c.reorderFields({ previousIndex: 0, currentIndex: 1 } as never);
      expect(c.config.reportSpecifications.map((s) => s.outputFileName)).toEqual(['two', 'one']);
      const rc = { customizedHeaderColumns: ['a', 'b', 'c'], headerColumns: ['x', 'y'], customizedHeaderColumnsMulti: ['m', 'n'] };
      c.reorderColumns({ previousIndex: 0, currentIndex: 2 } as never, rc);
      expect(rc.customizedHeaderColumns).toEqual(['b', 'c', 'a']);
      c.reorderHeaderColumns({ previousIndex: 1, currentIndex: 0 } as never, rc);
      expect(rc.headerColumns).toEqual(['y', 'x']);
      c.reorderGroupedColumns({ previousIndex: 1, currentIndex: 0 } as never, rc);
      expect(rc.customizedHeaderColumnsMulti).toEqual(['n', 'm']);
      c.fetchColumns(0);
      expect(c.availableColumns[0].length).toBeGreaterThan(0);
    });

    it('labels grouped columns with their collection', () => {
      setup();
      c.collectionFieldOptions[0] = { a: [{ key: 'x', value: 'X' }] };
      expect(c.getGroupedColumnLabel('a.x', 0)).toBe('a · X');
      expect(c.getGroupedColumnLabel('a.zzz', 0)).toBe('a.zzz');
      expect(c.getGroupedColumnLabel('', 0)).toBe('');
    });

    it('converts times to and from the saved 24h string', () => {
      setup();
      const d = c.convertTimeStringToDate('09:05');
      expect(d.getHours()).toBe(9);
      expect(c.formatTime24FromDate(d)).toBe('09:05');
    });

    it('step helpers follow the completion flags', () => {
      setup();
      c.addReports();
      expect(c.isStepEnabled(0, 0)).toBe(true);
      expect(c.isStepEnabled(1, 0)).toBe(false);
      expect(c.isStepEnabled(9, 0)).toBe(false);
      [0, 1, 2, 3, 4].forEach((n) => c.markStepCompleted(n, 0));
      [1, 2, 3, 4].forEach((n) => expect(c.isStepEnabled(n, 0)).toBe(true));
      expect(c.config.reportSpecifications[0].stepsCompleted).toEqual([0, 1, 2, 3, 4]);
      c.markStepCompleted(0, 0);
      expect(c.config.reportSpecifications[0].stepsCompleted?.length).toBe(5);
      c.applyStepToView(99, 0);
    });

    it('nextStep saves, advances and starts the summary rule once', () => {
      setup();
      c.addReports();
      c.selectedReportType[0] = 'SUMMARY';
      post.doPostAutoSave.mockReturnValue(of({ success: false }));
      c.step = 0;
      c.nextStep(0);
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(1);
      expect(c.step).toBe(1);
      expect(post.doPostTestCustomFields).toHaveBeenCalled();
      expect(c.ruleAdded[0]).toBe(true);
      c.step = 4;
      c.nextStep(0);
      expect(c.step).toBe(4);
      c.prevStep();
      expect(c.step).toBe(3);
      c.step = 0;
      c.prevStep();
      expect(c.step).toBe(0);
    });

    it('summary rules can be added, edited and removed', () => {
      setup();
      c.addReports();
      c.addRule(0);
      expect(c.transactionRules[0].length).toBe(1);
      expect(c.isTypesInvalid(0, 0)).toBe(true);
      expect(c.isStatusInvalid(0, 0)).toBe(true);
      c.addType(0, 0, 'SALE');
      c.addStatus(0, 0, 'APPROVED');
      c.addType(0, 0, 'SALE');
      c.addStatus(0, 0, 'APPROVED');
      expect(c.transactionRules[0][0].types).toEqual(['SALE']);
      expect(c.transactionRules[0][0].status).toEqual(['APPROVED']);
      expect(c.isTypesInvalid(0, 0)).toBe(false);
      expect(c.isStatusInvalid(0, 0)).toBe(false);
      c.removeType(0, 0, 0);
      c.removeStatus(0, 0, 0);
      expect(c.transactionRules[0][0].types).toEqual([]);
      c.removeRule(0, 0);
      expect(c.transactionRules[0]).toEqual([]);
      c.config.reportSpecifications[0].reportType = 'SUMMARY';
      expect(typeof c.areTransactionRulesInvalid(0)).toBe('boolean');
    });

    it('selects formats, schedules, types and storage and reports each flag', () => {
      setup();
      c.addReports();
      c.filteredreportFomats = c.reportFormats.slice();
      c.selectReportFormats('CSV', 0);
      expect(c.selectedReportFormat[0]).toBe('CSV');
      expect(c.getReportFormatClasses({ key: 'CSV' }, 0)).toBeTruthy();
      c.selectReportFormats('XLSX', 0);
      expect(post.doPostGetAllWithSearch).toHaveBeenCalled();
      c.maxAllowedHeaderCountForXLSX = 5;
      expect(c.getMaxAllowedHeaders(0)).toBe(5);
      c.selectCronSchedule({ key: 'CRON_EXPRESSION' }, 0);
      expect(c.selectedSchedulesCron[0]).toBe('CRON_EXPRESSION');
      expect(c.getCronScheduleClasses({ key: 'CRON_EXPRESSION' }, 0)).toBeTruthy();
      c.selectReportTypes('SUMMARY', 0);
      expect(c.selectedReportType[0]).toBe('SUMMARY');
      expect(c.config.reportSpecifications[0].filtersRequired).toBe(false);
      c.selectReportTypes({ key: 'GENERAL' }, 0);
      expect(c.selectedReportType[0]).toBe('GENERAL');
      c.selectReportTypes('GENERAL', 0);
      expect(c.selectedReportType[0]).toBe('');
      expect(c.isReportType[0]).toBe(true);
      c.selectReportTypes('SUMMARY', 0);
      expect(c.getReportTypeClasses({ key: 'SUMMARY' }, 0)).toBeTruthy();
      c.selectStorageOptions({ key: 'SFTP' }, 0);
      expect(c.selectedStorageOption[0]).toBe('SFTP');
      expect(c.getStorageClasses({ key: 'SFTP' }, 0)).toBeTruthy();
      expect(c.getDeliveryClasses({ key: 'SMTP' }, 0)).toBeDefined();
      expect(c.progressPercentage).toBe((c.step / 4) * 100);
      expect(c.getGradient()).toContain('linear-gradient');
    });

    it('validates e-mail addresses and rejects duplicates and malformed input', () => {
      setup();
      c.addReports();
      c.addToEmail('', 0);
      c.addToEmail('no-at-sign', 0);
      c.addCcEmail('', 0);
      c.addCcEmail('nope', 0);
      expect(c.config.reportSpecifications[0].emailRecipients).toBeUndefined();
      c.addToEmail('Bob@Example.COM', 0);
      expect(c.config.reportSpecifications[0].emailRecipients).toEqual(['bob@example.com']);
      expect(c.toEmail).toBe('');
      c.addToEmail('bob@example.com', 0);
      expect(notifier.warning).toHaveBeenCalledTimes(1);
      c.addCcEmail('Amy@Example.COM', 0);
      c.addCcEmail('amy@example.com', 0);
      expect(c.config.reportSpecifications[0].emailCcRecipients).toEqual(['amy@example.com']);
      expect(notifier.warning).toHaveBeenCalledTimes(2);
      expect(c.hasEmailRecipients(0)).toBe(true);
      expect(c.hasEmailccRecipients(0)).toBe(true);
      expect(c.isEmailDeliveryInvalid(0)).toBe(false);
      c.removeEmailRecipient(0, 0);
      c.removeEmailccRecipient(0, 0);
      expect(c.isEmailDeliveryInvalid(0)).toBe(true);
    });

    it('legacy delete helpers keep the lists consistent', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      spec.emailCcRecipients = ['a@x.com'];
      spec.emailRecipients = ['b@x.com'];
      c.deleteCcEmail(0, 0);
      expect(spec.emailCcRecipients).toEqual([]);
      spec.emailCcRecipients = ['a@x.com'];
      c.deleteToEmail(0, 0);
      expect(spec.emailRecipients).toEqual(['b@x.com']);
      expect(c.trackById(0, { id: 'k' } as never)).toBe('k');
      c.selectHEX('#abc', 0);
      expect(spec.headerColor).toBe('#abc');
      c.selectHEX('def', 0);
      expect(spec.headerColor).toBe('#def');
    });

    it('product and merchant toggles are mutually exclusive', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      c.merchantSelect(0, true);
      spec.merchantSelectionType = 'SPECIFIC';
      c.productSelect(0, true);
      expect(spec.productSpecific).toBe(true);
      expect(spec.merchantSpecific).toBe(false);
      expect(spec.merchantIds).toEqual([]);
      c.merchantSelect(0, true);
      expect(spec.productSpecific).toBe(false);
      spec.merchantSelectionType = 'SPECIFIC';
      c.merchantSelect(0, false);
      expect(spec.merchantSelectionType).toBeNull();
      post.doPost.mockReturnValue(of({ responseObject: [{ merchantId: 'm' }] }));
      c.merchantData('SPECIFIC', 0);
      expect(c.merchantDetails).toEqual([{ merchantId: 'm' }]);
      post.doPost.mockReturnValue(throwError(() => new Error('x')));
      const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
      c.merchantData('SPECIFIC', 0);
      expect(log).toHaveBeenCalled();
      post.doPost.mockClear();
      c.merchantData('ALL', 0);
      expect(post.doPost).not.toHaveBeenCalled();
    });

    it('execution mode helpers create the list on demand', () => {
      setup();
      const spec: { supportedExecutionModes?: string[] } = {};
      expect(c.isExecutionModeSelected(spec, 'SCHEDULER')).toBe(false);
      expect(spec.supportedExecutionModes).toEqual([]);
      spec.supportedExecutionModes = ['CUSTOM'];
      expect(c.isExecutionModeSelected(spec, 'CUSTOM')).toBe(true);
      expect(c['getSelectedExecutionModes'](undefined)).toEqual([]);
    });
  });

  describe('filters', () => {
    function withFilters(): SearchFilterRequest[] {
      setup();
      c.addReports();
      c.selectedReportType[0] = 'GENERAL';
      const spec = c.config.reportSpecifications[0];
      spec.headerColumns = ['name', 'city'];
      spec.filtersRequired = true;
      c.AddFilters(0);
      c.AddFilters(0);
      return c.FiltersDataSource[0];
    }

    it('adds, toggles and deletes filters', () => {
      withFilters();
      expect(c.FiltersDataSource[0].length).toBe(2);
      c.AddFilters(0, false);
      expect(c.FiltersDataSource[0]).toEqual([]);
      c.AddFilters(0, true);
      c.AddFilters(0, true);
      expect(c.FiltersDataSource[0].length).toBe(1);
      c.AddFilters(1);
      c.deleteFilters(0, 0);
      expect(c.FiltersDataSource[0].length).toBe(0);
      expect(c.isliveReport[0]).toBe(false);
    });

    it('detects when a filter has been filled in', () => {
      const f = withFilters();
      f.forEach((x) => (x.fieldType = '' as never));
      expect(c.hasFilters(0)).toBe(false);
      f[0].fieldName = 'name';
      expect(c.hasFilters(0)).toBe(true);
      c.config.reportSpecifications[0].filtersRequired = false;
      expect(c.hasFilters(0)).toBe(false);
      c.ngOnChanges();
      expect(c.filtersPresent).toEqual([false]);
    });

    it('offers only unused header columns as filter fields and validates the chosen one', () => {
      const f = withFilters();
      f[1].fieldName = 'city';
      c.filterFields('', 0, 0);
      expect(c.filteredFilterFieldNames[0].map((x) => x.key)).toEqual(['name']);
      c.filterFields('NA', 0);
      expect(c.filteredFilterFieldNames[0].map((x) => x.key)).toEqual(['name']);
      expect(c.validateDuplicateField(0, 0)).toBe(false);
      f[0].fieldName = 'city';
      expect(c.validateDuplicateField(0, 0)).toBe(true);
      const control = { control: { setErrors: vi.fn() } };
      c.validateFilterField('zzz', 0, control);
      expect(control.control.setErrors).toHaveBeenCalledWith({ invalidFilterField: true });
      c.filterFields('', 0, 5);
      c.validateFilterField('name', 0, control);
      expect(control.control.setErrors).toHaveBeenLastCalledWith(null);
      c.validateFilterField('', 0, control);
      expect(control.control.setErrors).toHaveBeenCalledTimes(2);
    });

    it('uses the customized header map for customized reports', () => {
      withFilters();
      const spec = c.config.reportSpecifications[0];
      spec.customizedColumns = true;
      spec.customizedHeaderColumnsMap = { k: 'Label' };
      c.filterFields('lab', 0);
      expect(c.filteredFilterFieldNames[0]).toEqual([{ key: 'k', value: 'Label' }]);
      expect(c.displayFieldName(0)('k')).toBe('Label');
      expect(c.displayFieldName(0)('other')).toBe('other');
      expect(c.displayFieldName(0)('')).toBe('');
      spec.customizedColumns = false;
      expect(c.displayFieldName(0)('k')).toBe('k');
      c.selectedReportType[0] = 'SUMMARY';
      c.filterFields('', 0);
      expect(c.filteredFilterFieldNames[0]).toEqual([]);
    });

    it('takes the data type of the chosen field from the metadata and resets the value', () => {
      const f = withFilters();
      c.unfilteredFieldMetaByIndex[0] = META;
      f[0].fieldName = 'dt';
      f[0].fieldValue = 'old';
      c.onFilterFieldNameChange(0, 0);
      expect(f[0].fieldType).toBe('DATETIME');
      expect(f[0].fieldValue).toBe('');
      expect(f[0].dateGroup).toBe(true);
      f[0].fieldName = 'unknown';
      c.onFilterFieldNameChange(0, 0);
      expect(f[0].fieldType).toBe('STRING');
      f[0].fieldName = '';
      c.onFilterFieldNameChange(0, 0);
      c.onFilterFieldNameChange(0, 9);
      f[1].fieldType = 'STRING';
      f[1].operator = 'NOPE';
      c.onFieldTypeChange(f[1]);
      expect(f[1].operator).toBeNull();
      expect(c.getOperatorsForFieldType('STRING').length).toBeGreaterThan(0);
      expect(c.getOperatorsForFieldType('NOPE')).toEqual([]);
    });
  });

  describe('field and collection search', () => {
    it('filters collections, amount fields and date fields by the typed text', () => {
      setup();
      c.sourceCollections[0] = ['alpha', 'beta'];
      c.fieldNames[0] = ['Amount', 'Date'];
      c.filterCollections('AL', 0);
      expect(c.filteredCollections[0]).toEqual(['alpha']);
      c.filterCollections(undefined, 0);
      expect(c.filteredCollections[0]).toEqual(['alpha', 'beta']);
      c.filterCollections('x', 7);
      c.filterAmountFields('am', 0);
      expect(c.filteredFieldNames[0]).toEqual(['Amount']);
      c.filterDateFields('da', 0);
      expect(c.filteredDateFields[0]).toEqual(['Date']);
    });

    it('marks values that are not in the loaded lists as invalid', () => {
      setup();
      c.sourceCollections[0] = ['alpha'];
      c.fieldNames[0] = ['Amount'];
      const ctl = () => ({ control: { setErrors: vi.fn() } });
      let k = ctl();
      c.validateSourceCollection('zzz', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith({ invalidCollection: true });
      k = ctl();
      c.validateSourceCollection('alpha', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith(null);
      c.validateSourceCollection(undefined, 0, k);
      k = ctl();
      c.validateAmountField('zzz', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith({ invalidAmountField: true });
      k = ctl();
      c.validateAmountField('Amount', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith(null);
      k = ctl();
      c.validateAmountField('', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith(null);
      k = ctl();
      c.validateDateField('zzz', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith({ invalidDateField: true });
      k = ctl();
      c.validateDateField('Amount', 0, k);
      expect(k.control.setErrors).toHaveBeenCalledWith(null);
      c.validateDateField('', 0, k);
    });

    it('validates and normalises the cron expression', () => {
      setup();
      const rc = { cronExpression: '' };
      c.validateAmountField('', 0, { control: { setErrors: vi.fn() } });
      c.validateAndFormatCron(rc, 0);
      expect(c.cronInvalid[0]).toBe(true);
      rc.cronExpression = 'garbage!';
      c.validateAndFormatCron(rc, 0);
      expect(c.cronInvalid[0]).toBe(true);
      rc.cronExpression = '0 0 1 * * *';
      c.validateAndFormatCron(rc, 0);
      expect(c.cronInvalid[0]).toBe(false);
      c.validateAndFormatCron(undefined, 1);
      expect(c.cronInvalid[1]).toBe(true);
    });
  });

  describe('multi collection and joins', () => {
    it('adds and removes collections and rebuilds the field list', () => {
      setup();
      c.addReports();
      c.onCollectionSelected('a', 0);
      c.onCollectionSelected('a', 0);
      c.onCollectionSelected('b', 0);
      expect(c.config.reportSpecifications[0].sourceCollections).toEqual(['a', 'b']);
      expect(c.multiSourceCollection[0]).toBe('');
      c.remove('a', 0);
      expect(c.config.reportSpecifications[0].sourceCollections).toEqual(['b']);
      c.remove('b', 0);
      expect(c.fieldNames[0]).toEqual([]);
      expect(c.enableFields).toBe(false);
      c.remove('x', 4);
      c.onCollectionSelected('x', 4);
      c.buildCollectionFieldOptions(4);
    });

    it('builds the grouped column maps and recovers an object into an array', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      c.customizedFieldNames[0] = { 'a.x': 'X' };
      spec.customizedHeaderColumnsMulti = { 'a.x': 'X' };
      const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
      c.normalizeCustomizedHeaderColumns(0);
      expect(warn).toHaveBeenCalled();
      expect(spec.customizedHeaderColumnsMulti).toEqual(['a.x']);
      spec.customizedHeaderColumnsMulti = null;
      c.normalizeCustomizedHeaderColumns(0);
      expect(spec.customizedHeaderColumnsMulti).toEqual([]);
      spec.customizedHeaderColumnsMulti = ['a.x'];
      expect(Object.keys(c.buildMultiCollectionHeaderColumns(0))).toEqual(['a']);
      spec.sensitiveColumns = ['a.x'];
      expect(Object.keys(c.buildMultiCollectionSensitiveColumns(0))).toEqual(['a']);
      const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
      spec.customizedHeaderColumnsMulti = 'oops';
      expect(c.buildMultiCollectionHeaderColumns(0)).toEqual({});
      spec.sensitiveColumns = 'oops' as never;
      expect(c.buildMultiCollectionSensitiveColumns(0)).toEqual({});
      expect(error).toHaveBeenCalledTimes(2);
      c.amountFieldSelection = { a: 'amt', b: '' };
      c.dateFieldSelection = { a: 'dt', '': 'x' };
      expect(c.buildMultiCollectionAmountFieldName(0)).toEqual({ a: 'amt' });
      expect(c.buildMultiCollectionDateFieldName(0)).toEqual({ a: 'dt' });
    });

    it('builds the header fields from the base collection and every join', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      spec.relationalJoin = true;
      spec.baseCollection = 'base';
      c.addJoin(0, spec);
      spec.joins[0].fromCollection = 'other';
      c.getCustomFieldsForBase(0, 'base');
      c.getCustomFieldsForJoin(0, 0, 'other');
      expect(c.baseFieldNames[0]).toEqual({ x: 'X' });
      expect(c.joinFieldNames[0][0]).toEqual({ x: 'X' });
      expect(c.customizedFieldNames[0]).toEqual({ x: 'X', 'other.x': 'X' });
      expect(c.objectKeys(c.baseFieldNames[0])).toEqual(['x']);
      expect(c.objectKeys(null)).toEqual([]);
      c.searchTextBase[0] = 'x';
      c.filterBaseCustomFields(0);
      expect(c.filteredBaseFields[0]).toEqual({ x: 'X' });
      c.searchTextJoin[0] = { 0: 'zzz' };
      c.filterJoinCustomFields(0, 0);
      expect(c.filteredJoinFields[0][0]).toEqual({});
      c.removeJoin(spec, 0);
      expect(spec.joins).toEqual([]);
      spec.joins = undefined as never;
      c.addJoin(0, spec);
      expect(spec.joins.length).toBe(1);
      post.doPostTestCustomFields.mockReturnValue(of({ success: false }));
      c.getCustomFieldsForBase(0, 'base');
      c.getCustomFieldsForJoin(0, 0, 'other');
    });

    it('filters and orders the selected custom columns', () => {
      setup();
      c.addReports();
      c.customizedFieldNames[0] = { a: 'Alpha', b: 'Beta' };
      c.initializeFilter(0);
      expect(c.filteredCustomFields[0]).toEqual({ a: 'Alpha', b: 'Beta' });
      c.searchText[0] = 'BE';
      c.filterCustomFields(0);
      expect(c.filteredCustomFields[0]).toEqual({ b: 'Beta' });
      c.searchText[0] = '';
      c.filterCustomFields(0);
      expect(c.filteredCustomFields[0]).toEqual({ a: 'Alpha', b: 'Beta' });
      const rc = c.config.reportSpecifications[0];
      rc.customizedHeaderColumns = ['a', 'b'];
      c.updatedCustomHeaderColumns(rc, 0);
      expect(rc.customizedHeaderColumnsMap).toEqual({ a: 'Alpha', b: 'Beta' });
      c.moveUp(0, rc, 0);
      expect(rc.customizedHeaderColumns).toEqual(['a', 'b']);
      c.moveUp(1, rc, 0);
      expect(rc.customizedHeaderColumns).toEqual(['b', 'a']);
      c.moveDown(1, rc, 0);
      expect(rc.customizedHeaderColumns).toEqual(['b', 'a']);
      c.moveDown(0, rc, 0);
      expect(rc.customizedHeaderColumns).toEqual(['a', 'b']);
      c.removeCustomHeader('a', rc, 0);
      expect(rc.customizedHeaderColumns).toEqual(['b']);
      c.removeCustomHeader('a', {}, 0);
      expect(c.getJsonValue({ k: 'v' })).toBe('v');
      expect(c.getJsonValue(undefined as never)).toBe('');
    });
  });

  describe('saving', () => {
    function prepared(): ReportsConfigurationNewComponent['config']['reportSpecifications'][number] {
      setup();
      c.addReports();
      c.selectedReportFormat[0] = 'PDF';
      c.selectedReportType[0] = 'GENERAL';
      c.selectedStorageOption[0] = 'SFTP';
      c.selectedSchedulesCron[0] = 'MANUAL';
      c.unfilteredFieldMetaByIndex[0] = META;
      c.customizedFieldNames[0] = { dt: 'Date', amt: 'Amount' };
      c.transactionRules[0] = [{ types: ['A'] }];
      c.FiltersDataSource = [[Object.assign(new SearchFilterRequest(), { fieldName: 'dt', fieldValue: 'v', fieldType: 'STRING', operator: 'EQUAL', condition: 'AND' })]];
      const spec = c.config.reportSpecifications[0];
      spec.filtersRequired = true;
      spec.dateFieldName = 'dt';
      spec.baseDateFieldName = 'dt';
      spec.customizedHeaderColumns = ['dt', 'gone'];
      spec.time = new Date(2024, 0, 1, 7, 30).toISOString();
      return spec;
    }

    it('sends the normalised specification to the create endpoint and navigates back on final submit', () => {
      prepared();
      c.save(true);
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(1);
      const [endpoint, payload, create] = post.doPostAutoSave.mock.calls[0];
      expect(endpoint).toBe(APIPath.REPORTS_CONFIGURATION_CRE);
      expect(create).toBe(true);
      const sent = payload.reportSpecifications[0];
      expect(sent.reportFormat).toBe('PDF');
      expect(sent.fileStorageChannel).toBe('SFTP');
      expect(sent.cronScheduleType).toBe('MANUAL');
      expect(sent.sensitiveColumns).toEqual(['amt']);
      expect(sent.dateFieldType).toBe('DATETIME');
      expect(sent.customizedHeaderColumns).toEqual({ dt: 'Date' });
      expect(sent.transactionRules).toEqual([{ types: ['A'] }]);
      expect(sent.filters.length).toBe(1);
      expect(sent.time).toBe('07:30');
      expect(location.back).toHaveBeenCalled();
      expect(toaster.success).toHaveBeenCalled();
    });

    it('uses the update endpoint in edit mode and stays on the page for an intermediate save', () => {
      prepared();
      c.modelkey = 'id1';
      post.doPostAutoSave.mockReturnValue(of({
        success: true,
        message: 'saved',
        responseObject: { productName: 'P1', reportSpecifications: [{ productSpecific: true, merchantSpecific: true, time: '10:15', customizedHeaderColumns: { a: 'A' } }] },
      }));
      c.save(false);
      expect(post.doPostAutoSave.mock.calls[0][0]).toBe(APIPath.REPORTS_CONFIGURATION_UPD);
      expect(post.doPostAutoSave.mock.calls[0][2]).toBe(false);
      expect(location.back).not.toHaveBeenCalled();
      const saved = c.config.reportSpecifications[0];
      expect(saved.productSpecific).toBe(false);
      expect(saved.customizedHeaderColumns).toEqual(['a']);
      expect(saved.customizedHeaderColumnsMap).toEqual({ a: 'A' });
      expect((saved.time as unknown as Date).getHours()).toBe(10);
      expect(c.activeReportSpec).toBe(saved);
    });

    it('shows the server message when saving fails or is refused', () => {
      prepared();
      post.doPostAutoSave.mockReturnValue(of({ success: false, message: 'refused' }));
      c.save(true);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'refused');
      post.doPostAutoSave.mockReturnValue(throwError(() => ({ errorMessage: 'down' })));
      c.save(true);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'down');
      expect(location.back).not.toHaveBeenCalled();
      expect(c.isLoading).toBe(false);
    });

    it('resolves the date type from the metadata and exposes the privilege helpers', () => {
      setup();
      expect(c.resolveDateFieldType('dt', META)).toBe('DATETIME');
      expect(c.resolveDateFieldType('amt', META)).toBe('STRING');
      expect(c.canSave).toBe(true);
      expect(c.savePrivilege).toBeTruthy();
      expect(c.isSelected('CSV')).toBe(true);
      expect(c.isSelected('NOPE')).toBe(false);
    });

    it('the unused inactive-selection cleanup resets every inactive section', () => {
      const spec = prepared();
      const clean = c['clearInactiveSelectionsForSave'].bind(c) as (s: unknown, i: number) => void;
      const s = spec as unknown as Record<string, unknown>;
      Object.assign(s, { reportType: 'GENERAL', supportedExecutionModes: ['CUSTOM'], productSpecific: true, merchantSpecific: true, merchantSelectionType: 'ALL', merchantIds: ['m'], relationalJoin: false, isMultiCollection: false, customizedColumns: false, viewName: 'v', isViewEnabled: true });
      clean(s, 0);
      expect(s['filtersRequired']).toBe(true);
      expect(s['productSpecific']).toBe(false);
      expect(s['merchantIds']).toEqual([]);
      expect(s['cronExpression']).toBe('');
      expect(s['time']).toBeNull();
      expect(s['joins']).toEqual([]);
      expect(s['sourceCollections']).toEqual([]);
      expect(s['viewName']).toBeNull();
      expect(c.ruleAdded[0]).toBe(false);
      expect(c.FiltersDataSource[0]).toBeDefined();
      Object.assign(s, { reportType: 'SUMMARY', supportedExecutionModes: ['SCHEDULER'], merchantSpecific: false, isMultiCollection: true, relationalJoin: true, merchantSelectionType: 'SPECIFIC' });
      clean(s, 0);
      expect(s['filtersRequired']).toBe(false);
      expect(s['filters']).toEqual([]);
      expect(s['merchantSelectionType']).toBeNull();
      expect(s['sourceCollection']).toBeNull();
      Object.assign(s, { merchantSpecific: true, merchantSelectionType: 'SPECIFIC', merchantIds: ['m'], isMultiCollection: true, relationalJoin: false });
      clean(s, 0);
      expect(s['merchantIds']).toEqual(['m']);
      expect(s['customizedHeaderColumns']).toBeNull();
    });
  });

  describe('edit mode', () => {
    const SAVED = {
      success: true,
      message: 'ok',
      responseObject: {
        productName: 'P1',
        reportSpecifications: [
          {
            reportFormat: 'PDF', reportType: 'SUMMARY', cronScheduleType: 'MANUAL', fileStorageChannel: 'SFTP',
            productSpecific: true, merchantSpecific: true, merchantSelectionType: 'SPECIFIC', time: '08:00',
            customizedColumns: true, sourceCollection: 'a', relationalJoin: true, baseCollection: 'base',
            joins: [{ fromCollection: 'other' }], filters: [{ fieldName: 'f' }], transactionRules: [{ types: ['A'] }],
            customizedHeaderColumns: { a: 'A' }, stepsCompleted: [0, 1],
          },
          { reportFormat: 'CSV', reportType: 'GENERAL', cronScheduleType: 'SCHEDULE_BUILDER', fileStorageChannel: 'LOCAL' },
        ],
      },
    };

    it('loads the stored configuration and restores selections, steps, filters and rules', () => {
      setup('cfg1', { productName: 'P1' });
      post.doPostInq.mockReturnValue(of(SAVED));
      c.ngOnInit();
      expect(c.isEditMode).toBe(true);
      expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_CONFIGURATION_INQ, 'cfg1');
      expect(c.selectedReportFormat).toEqual(['PDF', 'CSV']);
      expect(c.selectedReportType).toEqual(['SUMMARY', 'GENERAL']);
      expect(c.selectedSchedulesCron[0]).toBe('MANUAL');
      expect(c.selectedStorageOption[0]).toBe('SFTP');
      expect(c.stepCompletion.systemConfig[0]).toBe(true);
      expect(c.stepCompletion.dataSource[0]).toBe(true);
      expect(c.ruleAdded[0]).toBe(true);
      expect(c.transactionRules[0]).toEqual([{ types: ['A'] }]);
      expect(c.FiltersDataSource[0]).toEqual([{ fieldName: 'f' }]);
      const first = c.config.reportSpecifications[0];
      expect(first.productSpecific).toBe(false);
      expect(first.customizedHeaderColumns).toEqual(['a']);
      expect((first.time as unknown as Date).getHours()).toBe(8);
      expect(first.filtersRequired).toBe(false);
      expect(c.merchantDetails).toBeDefined();
      expect(c.isReportFormat[0]).toBe(false);
      expect(c.savePrivilege).toBeTruthy();
      c.ngOnDestroy();
      expect(loaderService.release).toHaveBeenCalled();
    });

    it('shows an error when the stored configuration cannot be loaded', () => {
      setup('cfg1');
      post.doPostInq.mockReturnValue(of({ success: false, message: 'gone' }));
      c.ngOnInit();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'gone');
      post.doPostInq.mockReturnValue(throwError(() => ({ errorMessage: 'inq down' })));
      c.reportConfigInq('cfg1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'inq down');
    });
  });

  describe('preview and instant report', () => {
    function ready(): void {
      setup();
      c.addReports();
      c.selectedReportFormat[0] = 'PDF';
      c.selectedReportType[0] = 'GENERAL';
      c.customizedFieldNames[0] = { a: 'A' };
      c.config.reportSpecifications[0].customizedHeaderColumns = ['a'];
      c.config.reportSpecifications[0].outputFileName = 'out';
    }

    it('previews a PDF through an object URL', () => {
      ready();
      const url = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
      c.previewReport(c.config.reportSpecifications[0], 0);
      const body = post.previewReport.mock.calls[0][1];
      expect(post.previewReport.mock.calls[0][0]).toBe(APIPath.REPORT_PREVIEW);
      expect(body.productName).toBe('P1');
      expect(body.requestObject.customizedHeaderColumns).toEqual({ a: 'A' });
      expect(url).toHaveBeenCalled();
      expect(c.isliveReport[0]).toBe(true);
      expect(c.pdfPreviewUrl[0]).toBeTruthy();
    });

    it('builds the multi collection maps for the preview request', () => {
      ready();
      vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
      const spec = c.config.reportSpecifications[0];
      spec.isMultiCollection = true;
      spec.customizedHeaderColumnsMulti = ['a.x'];
      spec.sensitiveColumns = ['a.x'];
      c.customizedFieldNames[0] = { 'a.x': 'X' };
      c.previewReport(spec, 0);
      const sent = post.previewReport.mock.calls[0][1].requestObject;
      expect(Object.keys(sent.multiCollectionHeaderColumns)).toEqual(['a']);
      expect(Object.keys(sent.multiCollectionSensitiveColumns)).toEqual(['a']);
    });

    it('tells the user when the preview is empty, a JSON error or fails', async () => {
      ready();
      post.previewReport.mockReturnValue(of({ body: new Blob([]) }));
      c.previewReport(c.config.reportSpecifications[0], 0);
      expect(toaster.success).toHaveBeenCalled();
      post.previewReport.mockReturnValue(of({ body: new Blob([JSON.stringify({ message: 'bad spec' })], { type: 'application/json' }) }));
      c.previewReport(c.config.reportSpecifications[0], 0);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledWith(expect.any(String), 'bad spec'));
      post.previewReport.mockReturnValue(of({ body: new Blob(['not json'], { type: 'application/json' }) }));
      c.previewReport(c.config.reportSpecifications[0], 0);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledTimes(2));
      post.previewReport.mockReturnValue(throwError(() => new Error('x')));
      c.previewReport(c.config.reportSpecifications[0], 0);
      expect(toaster.error).toHaveBeenCalledTimes(3);
      expect(c.isLoading).toBe(false);
    });

    it('renders an xlsx preview into luckysheet once the container exists', async () => {
      ready();
      vi.useFakeTimers();
      const sheets = { sheets: [{ name: 's' }], info: { name: 'Book' } };
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb(sheets)) as never);
      const container = document.createElement('div');
      container.id = 'excel-preview-0';
      document.body.appendChild(container);
      const destroy = vi.fn();
      (window as unknown as { luckysheet: unknown }).luckysheet = { create: vi.fn(), destroy };
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(2000);
      const lucky = (window as unknown as { luckysheet: { create: Spy } }).luckysheet;
      expect(lucky.create).toHaveBeenCalledWith(expect.objectContaining({ container: 'excel-preview-0', title: 'Book', data: sheets.sheets }));
      expect(destroy).toHaveBeenCalled();
      expect(c.pdfPreviewUrl[0]).toBeNull();
      container.remove();
      delete (window as unknown as { luckysheet?: unknown }).luckysheet;
    });

    it('gives up on the xlsx preview when the container never appears or the sheet is unreadable', async () => {
      ready();
      vi.useFakeTimers();
      const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => undefined);
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [] })) as never);
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(10);
      expect(alertSpy).toHaveBeenCalled();
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [{}] })) as never);
      c.displayXlsxBlob(new Blob(['x']), 9);
      await vi.advanceTimersByTimeAsync(60_000);
      expect(toaster.error).toHaveBeenCalled();
      loaderService.load.mockImplementation(() => Promise.reject(new Error('no lib')));
      c.displayXlsxBlob(new Blob(['x']), 0);
      await vi.advanceTimersByTimeAsync(10);
      expect(toaster.error.mock.calls.length).toBeGreaterThanOrEqual(2);
    });

    it('turns a CSV preview into a padded sheet', async () => {
      ready();
      c.displayCsvBlob(new Blob(['a,b,c\n1,2\n\n']), 0);
      await vi.waitFor(() => expect(luckysheet.create).toHaveBeenCalled());
      const arg = luckysheet.create.mock.calls[0][0];
      expect(arg.container).toBe('excel-preview-0');
      expect(arg.data[0].data[1].map((cell: { v: string }) => cell.v)).toEqual(['1', '2', '']);
      expect(c.safeSplitCsvLine('x,"y,z"')).toEqual(['x', 'y,z']);
      loaderService.load.mockImplementation(() => Promise.reject(new Error('no lib')));
      c.displayCsvBlob(new Blob(['a']), 0);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalled());
    });

    it('routes the preview blob by format', () => {
      ready();
      const render = c['renderPreview'].bind(c) as (b: Blob, f: string, i: number) => void;
      const pdf = vi.spyOn(c, 'displayPdfBlob').mockImplementation(() => undefined);
      const xlsx = vi.spyOn(c, 'displayXlsxBlob').mockImplementation(() => undefined);
      const csv = vi.spyOn(c, 'displayCsvBlob').mockImplementation(() => undefined);
      render(new Blob(), 'PDF', 0);
      render(new Blob(), 'XLSX', 0);
      render(new Blob(), 'CSV', 0);
      expect([pdf, xlsx, csv].map((s) => s.mock.calls.length)).toEqual([1, 1, 1]);
    });

    it('downloads an instant report with the extension of its format', async () => {
      ready();
      const downloads = captureDownloads();
      const spec = c.config.reportSpecifications[0];
      spec.filtersRequired = true;
      c.FiltersDataSource = [[Object.assign(new SearchFilterRequest(), { fieldName: 'a', fieldValue: 'v', fieldType: 'STRING', operator: 'EQUAL', condition: 'AND' })]];
      post.previewReport.mockReturnValue(of({ body: new Blob(['data'], { type: 'application/pdf' }) }));
      c.InstantReport(spec, 0);
      expect(post.previewReport.mock.calls[0][0]).toBe(APIPath.REPORT_GEN_INSTANT);
      expect(post.previewReport.mock.calls[0][1].requestObject.filters.length).toBe(1);
      await vi.waitFor(() => expect(downloads.names()).toContain('out.pdf'));
      expect(c.isLoading).toBe(false);
      downloads.restore();
    });

    it('falls back to an anchor download when the file cannot be saved the normal way', () => {
      ready();
      const clicked: string[] = [];
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
        clicked.push(this.download);
      });
      const create = vi.spyOn(URL, 'createObjectURL');
      create.mockImplementationOnce(() => {
        throw new Error('blocked');
      });
      create.mockReturnValue('blob:y');
      vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
      c.InstantReport(c.config.reportSpecifications[0], 0);
      expect(clicked).toEqual(['out.pdf']);
    });

    it('reports empty, JSON and failed instant reports', async () => {
      ready();
      post.previewReport.mockReturnValue(of({ body: new Blob([]) }));
      c.InstantReport(c.config.reportSpecifications[0], 0);
      expect(toaster.error).toHaveBeenCalledTimes(1);
      post.previewReport.mockReturnValue(of({ body: new Blob(['{"message":"m"}'], { type: 'application/json' }) }));
      c.InstantReport(c.config.reportSpecifications[0], 0);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledWith(expect.any(String), 'm'));
      post.previewReport.mockReturnValue(throwError(() => new Error('x')));
      c.InstantReport(c.config.reportSpecifications[0], 0);
      expect(toaster.error).toHaveBeenCalledTimes(3);
      expect(c['resolveFileExtension']('UNKNOWN')).toBeTruthy();
    });

    it('drops the custom header map when no labels are loaded', () => {
      ready();
      c.customizedFieldNames = [];
      c.InstantReport(c.config.reportSpecifications[0], 0);
      expect(post.previewReport.mock.calls[0][1].requestObject.customizedHeaderColumns).toBeNull();
      c.maxAllowedHeaderCountForPdf = 7;
      c.maxAllowedHeaderCountForXLSX = 9;
      expect(c.getMaxAllowedHeaders(0)).toBe(7);
      c.selectedReportFormat[0] = 'XLSX';
      expect(c.getMaxAllowedHeaders(0)).toBe(9);
      c.selectedReportFormat[0] = 'CSV';
      expect(c.getMaxAllowedHeaders(0)).toBe(Infinity);
    });
  });

  describe('storage and delivery channels', () => {
    it('keeps only the storage channels the product allows', () => {
      setup();
      c.getStorageChannels('P1');
      expect(c.filteredStorageOptions.map((o) => o.key)).toEqual(['SFTP']);
      post.doPostFetchByProductName.mockReturnValue(of({ success: false, message: 'none' }));
      c.getStorageChannels('P1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'none');
      c.getDeliveryChannels('P1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), 'none');
      post.doPostFetchByProductName.mockReturnValue(of({ success: true, responseObject: { deliveryChannel: ['SMTP'] } }));
      c.getDeliveryChannels('P1');
      expect(toaster.success).toHaveBeenCalled();
    });
  });
  describe('fallbacks when the server or the data is incomplete', () => {
    it('shows a default text when an error carries no message', () => {
      setup();
      const handlers = [
        'handleProductNamesError', 'handleReportFormatsError', 'handleReportTemplateError', 'handleSourceCollectionsError', 'handleFieldError',
        'handleSaveError', 'handleReportConfigError', 'handleCustomColumnsError', 'handleCustomFieldError', 'handleDeliveryChannelsError', 'handleStorageChannelsError',
      ];
      const internals = c as unknown as Record<string, (e: unknown) => void>;
      handlers.forEach((name) => {
        toaster.error.mockClear();
        internals[name].call(c, {});
        expect(toaster.error, name).toHaveBeenCalledTimes(1);
        expect(String(toaster.error.mock.calls[0][1]), name).toMatch(/^reports\.reportConfig\.toasts\./);
      });
    });

    it('uses the default text for refused answers without a message', () => {
      setup();
      const defaultText = expect.stringMatching(/^reports\./);
      post.getAllData.mockReturnValue(of({ success: false }));
      c.getProductNames();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPost.mockReturnValue(of({ success: true, responseObject: [] }));
      c.getReportFormats();
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPostGetAllWithSearch.mockReturnValue(of({ success: false }));
      c.addReports();
      c.getReportTemplates({}, 0);
      c.getReportTemplates(undefined, 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPostTestConnection.mockReturnValue(of({ success: false }));
      c.getSourceCollections('P1', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPostTestCustomFields.mockReturnValue(of({ success: false }));
      c.customColumns(0);
      c.customFields('a', 0);
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPostInq.mockReturnValue(of({ success: false }));
      c.reportConfigInq('x');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
      post.doPostFetchByProductName.mockReturnValue(of({ success: false }));
      c.getStorageChannels('P1');
      c.getDeliveryChannels('P1');
      expect(toaster.error).toHaveBeenLastCalledWith(expect.any(String), defaultText);
    });

    it('tolerates missing lists in successful answers', () => {
      setup();
      (c as unknown as { handleProductNamesSuccess: (p: unknown) => void }).handleProductNamesSuccess(null);
      expect(c.productInfo).toEqual([]);
      post.doPostFetchByProductName.mockReturnValue(of({ success: true, responseObject: {} }));
      c.getStorageChannels('P1');
      expect(c.filteredStorageOptions).toEqual([]);
      c.getDeliveryChannels('P1');
      expect(toaster.success).toHaveBeenCalled();
    });

    it('deleting the first active report keeps the first one active', () => {
      setup();
      c.addReports();
      c.addReports();
      c.activeReportIndex = 0;
      c.deleteReports(0);
      expect(c.activeReportIndex).toBe(0);
      expect(c.activeReportSpec).toBe(c.config.reportSpecifications[0]);
    });

    it('saves without field metadata, without custom field names and with an empty header selection', () => {
      setup();
      c.addReports();
      c.selectedReportFormat[0] = 'PDF';
      const spec = c.config.reportSpecifications[0];
      spec.dateFieldName = 'dt';
      spec.baseDateFieldName = 'dt';
      post.doPostAutoSave.mockReturnValue(of({ success: false }));
      c.customizedFieldNames = undefined as never;
      c.save(false);
      const sent = post.doPostAutoSave.mock.calls[0][1].reportSpecifications[0];
      expect(sent.sensitiveColumns).toEqual([]);
      expect(sent.dateFieldType).toBe('STRING');
      expect(sent.baseDateFieldType).toBe('STRING');
      c.customizedFieldNames = [{ a: 'A' }];
      spec.customizedHeaderColumns = undefined;
      c.save(false);
      expect(post.doPostAutoSave.mock.calls[1][1].reportSpecifications[0].customizedHeaderColumns).toEqual({});
    });

    it('opens a configuration that only has a base collection', () => {
      setup('cfg1');
      post.doPostInq.mockReturnValue(of({ success: true, responseObject: { productName: 'P1', reportSpecifications: [{ reportFormat: 'CSV', baseCollection: 'base', relationalJoin: true, joins: [] }] } }));
      c.ngOnInit();
      expect(post.doPostTestCustomFields).toHaveBeenCalled();
      expect(c.baseFieldNames[0]).toEqual({ x: 'X' });
    });

    it('ignores an empty type or status and a re-selected format', () => {
      setup();
      c.addReports();
      c.addRule(0);
      c.addType(0, 0, '');
      c.addStatus(0, 0, '');
      expect(c.transactionRules[0][0].types ?? []).toEqual([]);
      expect(c.transactionRules[0][0].status ?? []).toEqual([]);
      c.selectReportFormats('CSV', 0);
      c.selectReportFormats('CSV', 0);
      expect(c.selectedReportFormat[0]).toBe('');
      expect(c.isReportFormat[0]).toBe(true);
    });

    it('shows a default message for a JSON preview error without a message and handles a preview without an object url', async () => {
      setup();
      c.addReports();
      c.selectedReportFormat[0] = 'PDF';
      post.previewReport.mockReturnValue(of({ body: new Blob(['{}'], { type: 'application/json' }) }));
      c.previewReport(c.config.reportSpecifications[0], 0);
      await vi.waitFor(() => expect(toaster.error).toHaveBeenCalledWith(expect.any(String), expect.stringMatching(/^reports\./)));
      vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:x');
      c.pdfPreviewUrl = undefined as never;
      c.displayPdfBlob(new Blob(['x']), 0);
      expect(c.pdfPreviewUrl[0]).toBeTruthy();
      c.pdfPreviewUrl = undefined as never;
      loaderService.load.mockReturnValue(new Promise(() => undefined));
      c.displayXlsxBlob(new Blob(['x']), 1);
      expect(c.pdfPreviewUrl[1]).toBeNull();
    });

    it('titles an xlsx preview without a workbook name with the default sheet title', async () => {
      setup();
      c.addReports();
      vi.useFakeTimers();
      const create = vi.fn();
      (window as unknown as { luckysheet: unknown }).luckysheet = { create };
      const container = document.createElement('div');
      container.id = 'excel-preview-0';
      document.body.appendChild(container);
      vi.spyOn(LuckyExcel, 'transformExcelToLucky').mockImplementation(((_f: unknown, cb: (j: unknown) => void) => cb({ sheets: [{}] })) as never);
      try {
        c.displayXlsxBlob(new Blob(['x']), 0);
        await vi.advanceTimersByTimeAsync(2000);
        expect(create).toHaveBeenCalledWith(expect.objectContaining({ title: expect.stringMatching(/^reports\./) }));
      } finally {
        container.remove();
        delete (window as unknown as { luckysheet?: unknown }).luckysheet;
      }
    });

    it('builds the instant report without field labels and without filter rows', () => {
      setup();
      c.addReports();
      const spec = c.config.reportSpecifications[0];
      spec.filtersRequired = true;
      c.FiltersDataSource = [];
      c.customizedFieldNames = [{ a: 'A' }];
      spec.customizedHeaderColumns = undefined;
      c.InstantReport(spec, 0);
      const sent = post.previewReport.mock.calls[0][1].requestObject;
      expect(sent.customizedHeaderColumns).toEqual({});
      expect(sent.filters).toEqual([]);
    });

    it('tolerates fields and maps that were never loaded', () => {
      setup();
      c.addReports();
      c.sourceCollections = [undefined as never];
      c.filterCollections('a', 0);
      expect(c.filteredCollections[0]).toEqual([]);
      c.config.reportSpecifications[0].customizedColumns = true;
      c.selectedReportType[0] = 'GENERAL';
      expect(c.displayFieldName(0)('k')).toBe('k');
      c.filterFields('', 0);
      expect(c.filteredFilterFieldNames[0]).toEqual([]);
      c.validateFilterField('x', 3, { control: { setErrors: vi.fn() } });
      c.customizedFieldNames = [];
      c.config.reportSpecifications[0].sourceCollections = ['a'];
      c.buildCollectionFieldOptions(0);
      expect(c.collectionFieldOptions[0]).toEqual({ a: [] });
      c.config.reportSpecifications[0].customizedHeaderColumnsMulti = [];
      expect(c.buildMultiCollectionHeaderColumns(0)).toEqual({});
      expect(c.buildMultiCollectionSensitiveColumns(0)).toEqual({});
      expect(c.getJsonValue({})).toBe('');
      c.FiltersDataSource = undefined as never;
      c.filterFields('', 0, 1);
      c.searchTextBase = {};
      c.baseFieldNames[0] = { a: 'A' };
      c.filterBaseCustomFields(0);
      expect(c.filteredBaseFields[0]).toEqual({ a: 'A' });
      c.searchTextJoin = {};
      c.filterJoinCustomFields(0, 0);
      expect(c.filteredJoinFields[0][0]).toEqual({});
    });

    it('counts a filter as filled by its value, type or date group', () => {
      setup();
      c.addReports();
      c.config.reportSpecifications[0].filtersRequired = true;
      const blank = { fieldName: '', fieldValue: null, fieldType: '', fieldEndValue: '', condition: '', operator: '', dateGroup: false };
      c.FiltersDataSource = [[blank as never]];
      expect(c.hasFilters(0)).toBe(false);
      c.FiltersDataSource = [[{ ...blank, fieldValue: 'v' } as never]];
      expect(c.hasFilters(0)).toBe(true);
      c.FiltersDataSource = [[{ ...blank, fieldType: 'STRING', dateGroup: true } as never]];
      expect(c.hasFilters(0)).toBe(true);
    });
  });
});
