import { Location } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { BehaviorSubject, of } from 'rxjs';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { APIPath } from '../../shared/api-enum';
import { LoaderService } from '../../shared/service/loader.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { ReportsConfigurationNewComponent } from './reports-configuration-new.component';

/** The parts of the saved specification this spec checks. */
interface SentSpec {
  deliveryChannel: string;
  reportFormat: string;
  reportType: string;
  fileStorageChannel: string;
  cronScheduleType: string;
  customizedHeaderColumns: unknown;
  customizedHeaderColumnsMap: unknown;
}

const FORMATS_RESPONSE = {
  success: true,
  responseObject: [
    { reportFormat: ['CSV', 'PDF'], reportType: ['GENERAL'], maxAllowedHeaderCountForPdf: 10, maxAllowedHeaderCountForXlsx: 20 },
  ],
};

function setup(options: { id?: string | null; query?: Record<string, string>; allowed?: boolean } = {}) {
  const queryParams = new BehaviorSubject<Record<string, string>>(options.query ?? {});
  const post = {
    getAllData: vi.fn(() => of({ success: true, responseObject: [] })),
    doPost: vi.fn(() => of(FORMATS_RESPONSE)),
    doPostInq: vi.fn(() => of({ success: true, responseObject: { productName: 'P1', reportSpecifications: [] } })),
    doPostAutoSave: vi.fn(() => of({ success: true, message: 'ok', responseObject: { productName: 'P1', reportSpecifications: [] } })),
    doPostFetchByProductName: vi.fn(() => of({ success: true, responseObject: { storageChannel: ['SFTP'] } })),
    doPostGetAllWithSearch: vi.fn(() => of({ success: true, responseObject: { records: [] } })),
    doPostTestConnection: vi.fn(() => of({ success: true, responseObject: { collections: [], fields: [] } })),
    doPostTestCustomFields: vi.fn(() => of({ success: true, responseObject: { collections: [], fields: {} } })),
    previewReport: vi.fn(),
  };
  const toaster = { success: vi.fn(), error: vi.fn() };
  const notifier = { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() };
  const access = { can: vi.fn(() => options.allowed ?? true) };
  TestBed.configureTestingModule({
    imports: [TranslateModule.forRoot()],
    providers: [
      { provide: PostService, useValue: post },
      { provide: ToastService, useValue: toaster },
      { provide: LoaderService, useValue: { show: vi.fn(), hide: vi.fn() } },
      { provide: HttpClient, useValue: {} },
      { provide: Location, useValue: { back: vi.fn() } },
      { provide: RouNotificationService, useValue: notifier },
      { provide: RouPrivilegeAccessService, useValue: access },
      {
        provide: ActivatedRoute,
        useValue: { snapshot: { paramMap: convertToParamMap(options.id ? { id: options.id } : {}) }, queryParams },
      },
    ],
  });
  TestBed.overrideComponent(ReportsConfigurationNewComponent, { set: { template: '', styles: [], styleUrl: undefined, templateUrl: undefined } });
  const fixture = TestBed.createComponent(ReportsConfigurationNewComponent);
  return { fixture, component: fixture.componentInstance, post, toaster, notifier, access, queryParams };
}

describe('ReportsConfigurationNewComponent', () => {
  describe('create mode', () => {
    it('starts with one report and loads formats, products and storage channels for the product', () => {
      const { component, post } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      expect(component.isEditMode).toBe(false);
      expect(component.config.productName).toBe('P1');
      expect(component.config.reportSpecifications.length).toBe(1);
      expect(post.doPost).toHaveBeenCalledWith(APIPath.REPORTS_CONFIGURATION_REPORTFORMATS, { productName: 'P1' });
      expect(post.getAllData).toHaveBeenCalledWith(APIPath.SYSTEM_FILTERED_PRODUCTNAMES);
      expect(component.filteredreportFomats.map((f) => f.key)).toEqual(['CSV', 'PDF']);
      expect(component.filteredStorageOptions.map((o) => o.key)).toEqual(['SFTP']);
      expect(component.maxAllowedHeaderCountForPdf).toBe(10);
      expect(component.maxAllowedHeaderCountForXLSX).toBe(20);
    });

    it('does nothing for a missing product name', () => {
      const { component, post } = setup();
      component.ngOnInit();
      expect(post.doPost).not.toHaveBeenCalled();
      expect(component.config.reportSpecifications.length).toBe(0);
    });

    it('saves through the create endpoint and asks for the create privilege', () => {
      const { component, post } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      expect(component.savePrivilege).toBe(REPORTS_PRIVILEGES.configCreate);
      component.save(false);
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(1);
      const [endpoint, , isCreate] = (post.doPostAutoSave.mock.calls as unknown as unknown[][])[0] as [APIPath, unknown, boolean];
      expect(endpoint).toBe(APIPath.REPORTS_CONFIGURATION_CRE);
      expect(isCreate).toBe(true);
    });
  });

  describe('edit mode', () => {
    it('loads the configuration, saves through the update endpoint and asks for the update privilege', () => {
      const { component, post } = setup({ id: 'cfg-1' });
      component.ngOnInit();
      expect(component.isEditMode).toBe(true);
      expect(post.doPostInq).toHaveBeenCalledWith(APIPath.REPORTS_CONFIGURATION_INQ, 'cfg-1');
      expect(component.savePrivilege).toBe(REPORTS_PRIVILEGES.configSave);
      component.save(true);
      const [endpoint, , isCreate] = (post.doPostAutoSave.mock.calls as unknown as unknown[][])[0] as [APIPath, unknown, boolean];
      expect(endpoint).toBe(APIPath.REPORTS_CONFIGURATION_UPD);
      expect(isCreate).toBe(false);
    });

    it('canSave follows the privilege service', () => {
      const denied = setup({ id: 'x', allowed: false });
      denied.component.ngOnInit();
      expect(denied.component.canSave).toBe(false);
      expect(denied.access.can).toHaveBeenCalledWith(REPORTS_PRIVILEGES.configSave);
    });
  });

  describe('save payload', () => {
    it('forces the NMS delivery channel, maps the selected columns to their labels', () => {
      const { component, post } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      component.selectedReportFormat[0] = 'CSV';
      component.selectedReportType[0] = 'GENERAL';
      component.selectedSchedulesCron[0] = 'MANUAL';
      component.selectedStorageOption[0] = 'SFTP';
      component.customizedFieldNames[0] = { a: 'Alpha', b: 'Beta', c: 'Gamma' };
      spec.customizedHeaderColumns = ['b', 'a', 'zzz'];
      spec.outputFileName = 'Daily';

      component.save(false);
      const payload = (post.doPostAutoSave.mock.calls as unknown as unknown[][])[0][1] as { productName: string; reportSpecifications: SentSpec[] };
      expect(payload.productName).toBe('P1');
      const sent = payload.reportSpecifications[0];

      expect(sent.deliveryChannel).toBe('NMS');
      expect(sent.reportFormat).toBe('CSV');
      expect(sent.reportType).toBe('GENERAL');
      expect(sent.fileStorageChannel).toBe('SFTP');
      expect(sent.cronScheduleType).toBe('MANUAL');
      expect(sent.customizedHeaderColumns).toEqual({ b: 'Beta', a: 'Alpha' });
      expect(sent.customizedHeaderColumnsMap).toEqual({ b: 'Beta', a: 'Alpha' });
      // the form-bound object is untouched (the payload is a clone)
      expect(spec.customizedHeaderColumns).toEqual(['b', 'a', 'zzz']);
    });

    it('shows the API message as an error toast when the save is refused', () => {
      const { component, post, toaster } = setup({ query: { productName: 'P1' } });
      post.doPostAutoSave.mockReturnValue(of({ success: false, message: 'nope', responseObject: null as never }));
      component.ngOnInit();
      component.save(false);
      expect(toaster.error).toHaveBeenCalledWith('reports.reportConfig.toasts.apiFailed', 'nope');
    });
  });

  describe('steps', () => {
    it('only lets the user reach a step once the previous one is completed', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      expect(component.isStepEnabled(0, 0)).toBe(true);
      expect(component.isStepEnabled(1, 0)).toBe(false);
      component.goToStep(2, 0);
      expect(component.step).toBe(0);
      component.markStepCompleted(0, 0);
      expect(component.isStepEnabled(1, 0)).toBe(true);
      component.goToStep(1, 0);
      expect(component.step).toBe(1);
      expect(component.isStepEnabled(9, 0)).toBe(false);
    });

    it('records completed steps on the specification and restores them when editing', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.markStepCompleted(0, 0);
      component.markStepCompleted(0, 0);
      component.markStepCompleted(1, 0);
      expect(component.config.reportSpecifications[0].stepsCompleted).toEqual([0, 1]);
      expect(component.stepCompletion.systemConfig[0]).toBe(true);
      expect(component.stepCompletion.dataSource[0]).toBe(true);
      expect(component.stepCompletion.storage[0]).toBeFalsy();
    });

    it('next step saves, advances and never goes past the review step', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const save = vi.spyOn(component, 'save').mockImplementation(() => undefined);
      for (let i = 0; i < 7; i++) {
        component.nextStep(0);
      }
      expect(save).toHaveBeenCalledTimes(7);
      expect(component.step).toBe(4);
      component.prevStep();
      expect(component.step).toBe(3);
    });
  });

  describe('form rules', () => {
    it('product specific and merchant specific are mutually exclusive', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      component.merchantSelect(0, true);
      spec.merchantSelectionType = 'SPECIFIC';
      spec.merchantIds = ['m1'];
      component.productSelect(0, true);
      expect(spec.productSpecific).toBe(true);
      expect(spec.merchantSpecific).toBe(false);
      expect(spec.merchantIds).toEqual([]);
      component.merchantSelect(0, true);
      expect(spec.productSpecific).toBe(false);
      component.merchantSelect(0, false);
      expect(spec.merchantSelectionType).toBeNull();
    });

    it('limits the header columns to the format maximum', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.selectedReportFormat[0] = 'PDF';
      expect(component.getMaxAllowedHeaders(0)).toBe(10);
      component.selectedReportFormat[0] = 'XLSX';
      expect(component.getMaxAllowedHeaders(0)).toBe(20);
      component.selectedReportFormat[0] = 'CSV';
      expect(component.getMaxAllowedHeaders(0)).toBe(Infinity);
    });

    it('validates and formats the cron expression', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const rc = { cronExpression: '  0  0 19 * * * ' };
      component.validateAndFormatCron(rc, 0);
      expect(rc.cronExpression).toBe('0 0 19 * * *');
      expect(component.cronInvalid[0]).toBe(false);
      component.validateAndFormatCron({ cronExpression: '0 0 99 * * *' }, 1);
      expect(component.cronInvalid[1]).toBe(true);
      component.validateAndFormatCron({ cronExpression: '' }, 2);
      expect(component.cronInvalid[2]).toBe(true);
      component.validateAndFormatCron({ cronExpression: '12345' }, 3);
      expect(component.cronInvalid[3]).toBe(true);
    });

    it('requires a valid collection / amount / date field', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.sourceCollections[0] = ['orders'];
      component.fieldNames[0] = ['amt', 'created'];
      const control = () => ({ control: { setErrors: vi.fn() } });
      const c1 = control();
      component.validateSourceCollection('nope', 0, c1);
      expect(c1.control.setErrors).toHaveBeenCalledWith({ invalidCollection: true });
      const c2 = control();
      component.validateAmountField('amt', 0, c2);
      expect(c2.control.setErrors).toHaveBeenCalledWith(null);
      const c3 = control();
      component.validateDateField('x', 0, c3);
      expect(c3.control.setErrors).toHaveBeenCalledWith({ invalidDateField: true });
    });

    it('rejects a duplicate recipient with a warning notice and lower-cases new ones', () => {
      const { component, notifier } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.addToEmail('John@Example.COM', 0);
      component.addToEmail('john@example.com', 0);
      expect(component.config.reportSpecifications[0].emailRecipients).toEqual(['john@example.com']);
      expect(notifier.warning).toHaveBeenCalledTimes(1);
      expect((notifier.warning.mock.calls as unknown as unknown[][])[0][0]).toBe('reports.reportConfig.toasts.duplicateToEmail');
      component.addCcEmail('a@b.co', 0);
      component.addCcEmail('a@b.co', 0);
      expect(component.config.reportSpecifications[0].emailCcRecipients).toEqual(['a@b.co']);
      expect((notifier.warning.mock.calls as unknown as unknown[][])[1][0]).toBe('reports.reportConfig.toasts.duplicateCcEmail');
    });

    it('needs at least one recipient (to or cc) before the generation step can continue', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      expect(component.isEmailDeliveryInvalid(0)).toBe(true);
      component.addCcEmail('a@b.co', 0);
      expect(component.isEmailDeliveryInvalid(0)).toBe(false);
    });

    it('keeps the active report in range when a report is deleted', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.addReports();
      component.addReports();
      expect(component.activeReportIndex).toBe(2);
      component.deleteReports(2);
      expect(component.activeReportIndex).toBe(1);
      component.deleteReports(0);
      expect(component.activeReportIndex).toBe(0);
      component.deleteReports(0);
      expect(component.activeReportSpec).toBeNull();
    });
  });

  describe('multi collection columns', () => {
    it('builds the header, amount, date and sensitive column maps per collection', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      component.customizedFieldNames[0] = { 'orders.id': 'Order Id', 'users.name': 'User' };
      spec.customizedHeaderColumnsMulti = ['orders.id', 'users.name'];
      spec.sensitiveColumns = ['users.name'];
      component.amountFieldSelection = { orders: 'total', users: '' };
      component.dateFieldSelection = { orders: 'created' };
      expect(component.buildMultiCollectionHeaderColumns(0)).toEqual({ orders: { id: 'Order Id' }, users: { name: 'User' } });
      expect(component.buildMultiCollectionSensitiveColumns(0)).toEqual({ users: { name: 'User' } });
      expect(component.buildMultiCollectionAmountFieldName(0)).toEqual({ orders: 'total' });
      expect(component.buildMultiCollectionDateFieldName(0)).toEqual({ orders: 'created' });
    });

    it('recovers an object selection into an array of keys', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      spec.customizedHeaderColumnsMulti = { 'orders.id': 'Order Id' };
      component.normalizeCustomizedHeaderColumns(0);
      expect(spec.customizedHeaderColumnsMulti).toEqual(['orders.id']);
    });

    it('labels a grouped column with its collection', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      component.collectionFieldOptions[0] = { orders: [{ key: 'id', value: 'Order Id' }] };
      expect(component.getGroupedColumnLabel('orders.id', 0)).toBe('orders · Order Id');
      expect(component.getGroupedColumnLabel('orders.zzz', 0)).toBe('orders.zzz');
    });
  });
  describe('template helpers of the Bootstrap controls', () => {
    it('toggles a multi-selection and refreshes the customized header label map', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      component.customizedFieldNames[0] = { 'a.x': 'X', 'a.y': 'Y' };
      spec.customizedHeaderColumns = [];
      component.toggleOption(spec, 'customizedHeaderColumns', 'a.x', 0);
      component.toggleOption(spec, 'customizedHeaderColumns', 'a.y', 0);
      expect(spec.customizedHeaderColumns).toEqual(['a.x', 'a.y']);
      expect(spec.customizedHeaderColumnsMap).toEqual({ 'a.x': 'X', 'a.y': 'Y' });
      component.toggleOption(spec, 'customizedHeaderColumns', 'a.x', 0);
      expect(spec.customizedHeaderColumnsMap).toEqual({ 'a.y': 'Y' });
      const before = spec.paymentNetworks;
      component.toggleOption(spec, 'paymentNetworks', 'VISA', 0);
      expect(spec.paymentNetworks).toEqual([...(before ?? []), 'VISA']);
      expect(spec.paymentNetworks).not.toBe(before);
      expect(component.isOptionSelected(spec.paymentNetworks, 'VISA')).toBe(true);
      expect(component.isOptionSelected(undefined, 'VISA')).toBe(false);
    });

    it('reads the checked state of a switch and recognises known collections', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      const box = document.createElement('input');
      box.type = 'checkbox';
      box.checked = true;
      expect(component.isChecked({ target: box } as unknown as Event)).toBe(true);
      box.checked = false;
      expect(component.isChecked({ target: box } as unknown as Event)).toBe(false);
      expect(component.isChecked({} as Event)).toBe(false);
      component.sourceCollections[0] = ['orders'];
      expect(component.isKnownCollection('orders', 0)).toBe(true);
      expect(component.isKnownCollection('other', 0)).toBe(false);
      expect(component.isKnownCollection(undefined, 0)).toBe(false);
      expect(component.isKnownCollection('orders', 3)).toBe(false);
    });

    it('offers each filter row the fields not chosen in the other rows', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      component.ngOnInit();
      const spec = component.config.reportSpecifications[0];
      component.selectedReportType[0] = 'GENERAL';
      spec.customizedColumns = false;
      spec.headerColumns = ['a', 'b', 'c'];
      component.FiltersDataSource = [[{ fieldName: 'a' }, { fieldName: 'b' }] as never];
      expect(component.filterFieldOptionsFor(0, 0).map((o) => o.key)).toEqual(['a', 'c']);
      expect(component.filterFieldOptionsFor(0, 1).map((o) => o.key)).toEqual(['b', 'c']);
      spec.customizedColumns = true;
      spec.customizedHeaderColumnsMap = { k1: 'Label 1', b: 'B' };
      expect(component.filterFieldOptionsFor(0, 0)).toEqual([{ key: 'k1', value: 'Label 1' }]);
      component.selectedReportType[0] = 'SUMMARY';
      expect(component.filterFieldOptionsFor(0, 0)).toEqual([]);
      expect(component.filterFieldOptionsFor(5, 0)).toEqual([]);
      expect(component.trackByKey(0, { key: 'k' })).toBe('k');
    });

    it('maps the native date, date-time and time inputs to the Date values the screen saves', () => {
      const { component } = setup({ query: { productName: 'P1' } });
      expect(component.toDateInput(new Date(2025, 1, 3))).toBe('2025-02-03');
      expect(component.fromDateInput('2025-02-03')!.getDate()).toBe(3);
      expect(component.toDateTimeInput(new Date(2025, 1, 3, 4, 5))).toBe('2025-02-03T04:05');
      expect(component.fromDateTimeInput('2025-02-03T04:05')!.getMinutes()).toBe(5);
      expect(component.toTimeInput(new Date(2025, 1, 3, 4, 5))).toBe('04:05');
      expect(component.fromTimeInput('04:05')!.getHours()).toBe(4);
      const filter = { fieldEndValue: '' } as never as Parameters<typeof component.setFilterEndDate>[0];
      component.setFilterEndDate(filter, '2025-02-04');
      expect((filter.fieldEndValue as unknown as Date).getDate()).toBe(4);
      component.setFilterEndDate(filter, '');
      expect(filter.fieldEndValue).toBeNull();
    });
  });
});
