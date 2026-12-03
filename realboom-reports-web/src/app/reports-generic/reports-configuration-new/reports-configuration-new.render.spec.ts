import { Location } from '@angular/common';
import { DebugElement, ErrorHandler } from '@angular/core';
import { NgModel } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { HttpClient } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DomSanitizer } from '@angular/platform-browser';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { ROU_PRIVILEGES_STORAGE_KEY, RouNotificationService } from 'rou-shared-lib';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { SearchFilterRequest } from '../../shared/model';
import { LoaderService } from '../../shared/service/loader.service';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { LuckysheetLoaderService } from '../report-preview/luckysheet-loader.service';
import { ReportsGenericModule } from '../reports-generic.module';
import { ReportsConfigurationNewComponent } from './reports-configuration-new.component';

const FORMATS = {
  success: true,
  responseObject: [{ reportFormat: ['CSV', 'PDF', 'XLSX'], reportType: ['GENERAL', 'SUMMARY', 'DETAILED_SUMMARY'], maxAllowedHeaderCountForPdf: 2, maxAllowedHeaderCountForXlsx: 5 }],
};

function grantAll(): void {
  localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: Object.values(REPORTS_PRIVILEGES) }));
}

function filter(over: Partial<SearchFilterRequest>): SearchFilterRequest {
  return Object.assign(new SearchFilterRequest(), { fieldName: 'f', operator: 'EQUAL', condition: 'AND', fieldValue: 'x', ...over });
}

describe('ReportsConfigurationNewComponent template', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<ReportsConfigurationNewComponent>;
  let c: ReportsConfigurationNewComponent;
  let post: Record<'getAllData' | 'doPost' | 'doPostInq' | 'doPostAutoSave' | 'doPostFetchByProductName' | 'doPostGetAllWithSearch' | 'doPostTestConnection' | 'doPostTestCustomFields' | 'previewReport', ReturnType<typeof vi.fn>>;
  let toaster: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let errors: unknown[] = [];
  let location: { back: ReturnType<typeof vi.fn> };

  const root = () => fixture.nativeElement as HTMLElement;
  const text = () => root().textContent ?? '';
  async function refresh(): Promise<void> {
    fixture.componentRef.changeDetectorRef.detectChanges();
    await fixture.whenStable();
    fixture.componentRef.changeDetectorRef.detectChanges();
  }
  async function show(step: number, patch: (rc: ReportsConfigurationNewComponent['config']['reportSpecifications'][number]) => void = () => undefined): Promise<void> {
    c.step = step;
    patch(c.config.reportSpecifications[0]);
    c.activeReportSpec = c.config.reportSpecifications[0];
    await refresh();
  }
  const click = (selector: string, index = 0) => {
    const el = root().querySelectorAll<HTMLElement>(selector)[index];
    expect(el, selector).toBeTruthy();
    el.click();
  };


  /** Every event a listener in the template may receive, so a handler can be invoked the way the browser would. */
  const FAKE_EVENT = {
    target: Object.assign(document.createElement('input'), { value: 'v', checked: true }),
    value: 'v',
    checked: true,
    key: 'Enter',
    option: { value: 'v' },
    previousIndex: 0,
    currentIndex: 1,
    preventDefault: () => undefined,
    stopPropagation: () => undefined,
  };
  /** Marks every ngModel control touched so the validation messages of empty or invalid fields are shown. */
  async function touchAll(): Promise<number> {
    const models = fixture.debugElement.queryAll(By.directive(NgModel));
    models.forEach((m) => {
      const model = m.injector.get(NgModel);
      model.control.markAsTouched();
      model.control.updateValueAndValidity();
    });
    await refresh();
    return models.length;
  }
  /** A value of the right shape for the control behind an ngModelChange output (array for multi selects, flipped boolean). */
  function modelValueFor(el: DebugElement): unknown {
    const current: unknown = el.injector.get(NgModel, null)?.model;
    if (Array.isArray(current)) return [...current];
    if (typeof current === 'boolean') return !current;
    if ((el.componentInstance as { multiple?: boolean } | null)?.multiple) return [];
    if (current !== null && typeof current === 'object') return current;
    return 'v';
  }
  /** Invokes every listener and output subscription the rendered template registered; returns how many ran. */
  async function fireAll(skip: (el: DebugElement) => boolean = () => false): Promise<number> {
    const targets: Array<[DebugElement, string]> = [];
    fixture.debugElement.queryAll(By.all()).forEach((el) => {
      if (skip(el)) return;
      el.listeners.forEach((l) => targets.push([el, l.name]));
    });
    errors = [];
    targets.forEach(([el, name]) => el.triggerEventHandler(name, name === 'ngModelChange' ? modelValueFor(el) : FAKE_EVENT));
    await refresh();
    // handlers of library components may reject the fake event; the app's own handlers must not
    const own = errors.filter((e) => String((e as Error)?.stack).includes('reports-configuration-new.component'));
    expect(own.map((e) => String((e as Error).stack).slice(0, 300))).toEqual([]);
    return targets.length;
  }

  /** Listeners that move between steps or remove the report are covered by their own tests. */
  const navigation = (el: DebugElement): boolean => {
    const node = el.nativeElement as HTMLElement;
    if (!(node instanceof HTMLElement)) return false;
    return node.classList.contains('rpt-step') || !!node.closest('rpt-stepper') || node.classList.contains('btn-link')
      || !!node.closest('.rc-footer');
  };
  async function exercise(): Promise<number> {
    await touchAll();
    return fireAll(navigation);
  }

  async function setup(query: Record<string, string> = { productName: 'P1' }, id: string | null = null, granted = true,
    formats: unknown = FORMATS): Promise<void> {
    localStorage.clear();
    if (granted) grantAll();
    else localStorage.setItem(ROU_PRIVILEGES_STORAGE_KEY, JSON.stringify({ permissions: ['SOMETHING_ELSE'] }));
    post = {
      getAllData: vi.fn(() => of({ success: true, responseObject: ['P1'] })),
      doPost: vi.fn(() => (formats instanceof Error ? throwError(() => formats) : of(formats))),
      doPostInq: vi.fn(() => of({ success: true, responseObject: {} })),
      doPostAutoSave: vi.fn(() => of({ success: true, message: 'ok', responseObject: { productName: 'P1', reportSpecifications: [] } })),
      doPostFetchByProductName: vi.fn(() => of({ success: true, responseObject: { storageChannel: ['SFTP', 'LOCAL'] } })),
      doPostGetAllWithSearch: vi.fn(() => of({ success: true, responseObject: { records: [{ templateCode: 'T1' }] } })),
      doPostTestConnection: vi.fn(() => of({ success: true, responseObject: { collections: ['a', 'b'], fields: ['f1', 'f2'] } })),
      previewReport: vi.fn(() => of({ body: new Blob(['x']), headers: { get: () => 'application/pdf' } })),
      doPostTestCustomFields: vi.fn(() => of({ success: true, responseObject: { collections: ['a', 'b'], fields: { x: 'X', y: 'Y' }, unfileteredFields: [{ fieldName: 'x', headerName: 'X', amountGroup: true, dateGroup: true, dataType: 'DATE' }] } })),
    };
    errors = [];
    toaster = { success: vi.fn(), error: vi.fn() };
    location = { back: vi.fn() };
    TestBed.configureTestingModule({
      imports: [ReportsGenericModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ErrorHandler, useValue: { handleError: (e: unknown) => errors.push(e) } },
        { provide: PostService, useValue: post },
        { provide: ToastService, useValue: toaster },
        { provide: LoaderService, useValue: { show: vi.fn(), hide: vi.fn() } },
        { provide: HttpClient, useValue: {} },
        { provide: Location, useValue: location },
        { provide: RouNotificationService, useValue: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() } },
        { provide: LuckysheetLoaderService, useValue: { release: vi.fn(), load: vi.fn() } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) }, queryParams: new BehaviorSubject(query) } },
      ],
    });
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    fixture = TestBed.createComponent(ReportsConfigurationNewComponent);
    c = fixture.componentInstance;
    fixture.detectChanges(false);
    await fixture.whenStable();
    fixture.detectChanges(false);
    c.fieldNames[0] ??= ['f1', 'f2'];
    c.sourceCollections[0] ??= ['a', 'b'];
  }

  afterEach(() => {
    fixture?.destroy();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('shows the format step with the formats the product allows and selects one on click', async () => {
    await setup();
    expect(text()).toContain('reports.reportConfig.labels.fileName');
    expect(root().querySelectorAll('.report-format-card').length).toBe(3);
    click('.file-format-container .report-format-card', 1);
    expect(c.selectedReportFormat[0]).toBe('CSV');
    expect(c.isReportFormat[0]).toBe(false);
    click('.file-format-container .report-format-card', 2);
    expect(post.doPostGetAllWithSearch).toHaveBeenCalled();
    await refresh();
    expect(root().querySelector('.checkmark-icon')).toBeTruthy();
  });

  it('shows the file name validation errors', async () => {
    await setup();
    const input = root().querySelector<HTMLInputElement>('input[name="outputFileName_0"]')!;
    input.value = 'bad/name';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new Event('blur'));
    await refresh();
    expect(text()).toContain('reports.reportConfig.errors.fileNameInvalid');
    input.value = '';
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new Event('blur'));
    await refresh();
    expect(text()).toContain('reports.reportConfig.errors.fileNameRequired');
  });

  it('reveals the merchant selection fields when the report is merchant specific', async () => {
    await setup();
    c.merchantDetails = [{ merchantId: 'm1', merchantName: 'Shop' }];
    await show(0, (rc) => { rc.merchantSpecific = true; });
        expect(text()).toContain('reports.reportConfig.labels.merchantSelectionType');
    expect(text()).not.toContain('reports.reportConfig.labels.merchantNames');
    await show(0, (rc) => { rc.merchantSelectionType = 'SPECIFIC'; });
    expect(text()).toContain('reports.reportConfig.labels.merchantNames');
    const radios = root().querySelectorAll<HTMLInputElement>('.rc-scope-input');
    expect(radios.length).toBe(2);
    radios[0].click();
    expect(c.config.reportSpecifications[0].productSpecific).toBe(true);
    expect(c.config.reportSpecifications[0].merchantSpecific).toBe(false);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the plain GENERAL collection step with columns and fields', async () => {
    await setup();
    c.selectedReportType[0] = 'GENERAL';
    c.fieldNames[0] = ['f1', 'f2'];
    c.filteredCollections[0] = ['a', 'b'];
    c.filteredFieldNames[0] = ['f1'];
    c.filteredDateFields[0] = ['f2'];
    await show(1, (rc) => { rc.headerColumns = ['f1', 'f2']; rc.sourceCollection = 'a'; rc.customizedColumns = false; });
    expect(text()).toContain('reports.reportConfig.labels.headerColumns');
    expect(text()).toContain('reports.reportConfig.hints.reorderColumns');
    expect(text()).toContain('reports.reportConfig.labels.sensitiveColumns');
    expect(root().querySelectorAll('.selected-columns .rc-chip').length).toBe(2);
    const inputs = root().querySelectorAll<HTMLInputElement>('input[name="sourceCollection_0"], input[name="amtFeld_0"], input[name="dtFeld_0"]');
    inputs.forEach((i) => {
      i.value = 'zzz';
      i.dispatchEvent(new Event('input'));
      i.dispatchEvent(new Event('blur'));
    });
    await refresh();
    expect(text()).toContain('reports.reportConfig.errors.collectionInvalid');
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the customized columns step', async () => {
    await setup();
    c.selectedReportType[0] = 'GENERAL';
    c.customizedFieldNames[0] = { 'a.x': 'X', 'a.y': 'Y' };
    c.customizedColumnsWithDecimal[0] = { 'a.x': 'X' };
    c.customizedColumnsWithDate[0] = { 'a.y': 'Y' };
    c.filteredCustomFields[0] = { 'a.x': 'X', 'a.y': 'Y' };
    c.maxAllowedHeaderCountForPdf = 2;
    c.maxAllowedHeaderCountForXLSX = 2;
    c.selectedReportFormat[0] = 'PDF';
    await show(1, (rc) => {
      rc.customizedColumns = true;
      rc.customizedHeaderColumns = ['a.x', 'a.y'];
      rc.isViewEnabled = true;
    });
    expect(text()).toContain('reports.reportConfig.labels.customizedHeaderColumns');
    expect(text()).toContain('reports.reportConfig.hints.maxColumns');
    expect(text()).toContain('reports.reportConfig.labels.viewName');
    const buttons = root().querySelectorAll<HTMLElement>('.selected-columns button');
    expect(buttons.length).toBe(6);
    buttons[1].click(); // move first down
    expect(c.config.reportSpecifications[0].customizedHeaderColumns).toEqual(['a.y', 'a.x']);
    c.selectedReportFormat[0] = 'XLSX';
    await refresh();
    root().querySelectorAll<HTMLElement>('.selected-columns button')[2].click();
    expect(c.config.reportSpecifications[0].customizedHeaderColumns.length).toBe(1);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the multi collection step', async () => {
    await setup();
    c.customizedFieldNames[0] = { 'a.x': 'X', 'b.y': 'Y' };
    c.filteredCollections[0] = ['a', 'b'];
    await show(1, (rc) => {
      rc.isMultiCollection = true;
      rc.sourceCollections = ['a', 'b'];
      rc.customizedHeaderColumnsMulti = ['a.x', 'b.y'];
      rc.sensitiveColumns = ['a.x'];
    });
    c.buildCollectionFieldOptions(0);
    await refresh();
    expect(text()).toContain('reports.reportConfig.labels.collectionAmountField');
    expect(text()).toContain('reports.reportConfig.labels.collectionDateField');
    expect(text()).toContain('a · X');
    root().querySelectorAll<HTMLElement>('.rc-chip__remove')[0].click();
    expect(c.config.reportSpecifications[0].sourceCollections).toEqual(['b']);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the SUMMARY and DETAILED_SUMMARY sections', async () => {
    await setup();
    c.selectedReportType[0] = 'SUMMARY';
    await show(1);
    expect(text()).toContain('reports.reportConfig.labels.paymentNetworks');
    c.selectedReportType[0] = 'DETAILED_SUMMARY';
    await show(1);
    expect(text()).toContain('reports.reportConfig.headings.detailedSummary');
    expect(text()).toContain('reports.reportConfig.labels.settlementTypes');
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the relational join step and adds and removes a join', async () => {
    await setup();
    c.filteredCollections[0] = ['a'];
    c.customizedColumnsWithDate[0] = { 'a.d': 'D' };
    c.customizedFieldNames[0] = { 'a.x': 'X' };
    c.filteredCustomFields[0] = { 'a.x': 'X' };
    c.baseFieldNames[0] = { k: 'K' };
    c.joinFieldNames[0] = { 0: { j: 'J' } };
    await show(1, (rc) => { rc.relationalJoin = true; rc.customizedHeaderColumns = ['a.x']; });
    expect(text()).toContain('reports.reportConfig.labels.baseCollectionName');
    click('.collection-block button');
    await refresh();
    expect(c.config.reportSpecifications[0].joins.length).toBe(1);
    expect(text()).toContain('reports.reportConfig.labels.fromCollectionName');
    root().querySelectorAll<HTMLElement>('.collection-block .rc-row-actions button')[0].click();
    expect(c.config.reportSpecifications[0].joins.length).toBe(0);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders every schedule variant', async () => {
    await setup();
    await show(2);
    expect(root().querySelectorAll('.report-format-card').length).toBe(c.reportCronSChedule.length);
    expect(text()).not.toContain('reports.reportConfig.errors.selectCronSchedule');
    c.attemptedSteps[2] = true;
    await refresh();
    expect(text()).toContain('reports.reportConfig.errors.selectCronSchedule');
    click('.file-format-container .report-format-card', 0);
    await show(2, (rc) => { rc.reportFrequency = 'WEEKLY' as never; });
    expect(c.selectedSchedulesCron[0]).toBe('SCHEDULE_BUILDER');
    expect(text()).toContain('reports.reportConfig.labels.runPipelineEvery');
    expect(text()).toContain('reports.reportConfig.labels.dayOfWeek');
    await show(2, (rc) => { rc.reportFrequency = 'MONTHLY' as never; });
    expect(text()).toContain('reports.reportConfig.labels.time');
    c.selectedSchedulesCron[0] = 'CRON_EXPRESSION';
    c.cronInvalid[0] = true;
    await show(2);
    expect(text()).toContain('reports.reportConfig.cron.invalid');
    const cron = root().querySelector<HTMLInputElement>('input[name="cronExpression_0"]')!;
    cron.value = '0 0 1 * * *';
    cron.dispatchEvent(new Event('input'));
    await refresh();
    expect(c.cronInvalid[0]).toBe(false);
    c.selectedSchedulesCron[0] = 'MANUAL';
    c.modelkey = 'id1';
    await show(2, (rc) => { rc.reportFrequency = 'DAILY' as never; });
    expect(text()).toContain('reports.reportConfig.buttons.manualReport');
    expect(text()).toContain('reports.reportConfig.buttons.previewReport');
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('hides the manual and preview buttons without the trigger privilege', async () => {
    await setup(undefined, null, false);
    c.selectedSchedulesCron[0] = 'MANUAL';
    c.modelkey = 'id1';
    await show(2, (rc) => { rc.reportFrequency = 'DAILY' as never; });
    expect(text()).not.toContain('reports.reportConfig.buttons.manualReport');
    expect(text()).not.toContain('reports.reportConfig.buttons.previewReport');
    expect(text()).not.toContain('reports.reportConfig.buttons.nextStep');
  });

  it('renders the filter rows for every field type', async () => {
    await setup();
    c.selectedSchedulesCron[0] = 'MANUAL';
    c.filteredFilterFieldNames[0] = [{ key: 'k', value: 'K' }] as never;
    c.FiltersDataSource = [[
      filter({ fieldType: 'STRING' }),
      filter({ fieldType: 'INTEGER', fieldValue: '' }),
      filter({ fieldType: 'DECIMAL', fieldValue: '' }),
      filter({ fieldType: 'BOOLEAN', fieldValue: true }),
      filter({ fieldType: 'STRING', dateGroup: true, fieldValue: null }),
      filter({ fieldType: 'DATE', fieldValue: null }),
      filter({ fieldType: 'DATERANGE', fieldValue: null }),
      filter({ fieldType: 'DATETIME', fieldValue: null }),
      filter({ fieldType: 'TIME', fieldValue: null }),
    ]];
    c.filtersPresent[0] = true;
    await show(2, (rc) => { rc.filtersRequired = true; rc.reportFrequency = 'DAILY' as never; });
    expect(root().querySelectorAll('.inner-row').length).toBe(9);
    expect(text()).toContain('reports.reportConfig.labels.condition');
    expect(text()).toContain('reports.reportConfig.buttons.customizedFilteredReport');
    click('.inner-row .rc-row-actions button', 0);
    expect(c.FiltersDataSource[0].length).toBe(8);
    await refresh();
    expect(root().querySelectorAll('.inner-row').length).toBe(8);
    // an incomplete filter keeps the add button disabled until the form is valid
    expect(root().querySelector<HTMLButtonElement>('.collection-block .rc-add-filter')!.disabled).toBe(true);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('shows the live preview as an iframe or as the excel container', async () => {
    await setup();
    c.isliveReport[0] = true;
    await show(2);
    expect(root().querySelector('#excel-preview-0')).toBeTruthy();
    expect(text()).toContain('reports.reportConfig.preview.live');
    c.pdfPreviewUrl[0] = TestBed.inject(DomSanitizer).bypassSecurityTrustResourceUrl('about:blank');
    await refresh();
    expect(root().querySelector('iframe')).toBeTruthy();
    expect(root().querySelector('#excel-preview-0')).toBeNull();
  });

  it('manages the e-mail recipients on the delivery step', async () => {
    await setup();
    c.filteredStorageOptions = c.storageOptions.slice();
    await show(3, (rc) => { rc.emailRecipients = ['to@x.com']; rc.emailCcRecipients = ['cc@x.com']; });
    c.isStorageOptions[0] = true;
    c.attemptedSteps[3] = true;
    await refresh();
    expect(text()).toContain('reports.reportConfig.errors.storageChannelRequired');
    expect(text()).toContain('to@x.com');
    expect(text()).toContain('cc@x.com');
    click('.selected-providers-box .delete-icon', 0);
    expect(c.config.reportSpecifications[0].emailRecipients).toEqual([]);
    await refresh();
    click('.selected-providers-box .delete-icon', 0);
    expect(c.config.reportSpecifications[0].emailCcRecipients).toEqual([]);
    c.toEmail = 'new@x.com';
    c.ccEmail = 'cc2@x.com';
    await refresh();
    const adds = root().querySelectorAll<HTMLElement>('.input-group button');
    expect(adds.length).toBeGreaterThan(0);
    click('.file-format-container .report-format-card', 0);
    expect(c.selectedStorageOption[0]).toBeTruthy();
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('renders the review step with every summary row and deletes the report', async () => {
    await setup();
    c.selectedReportFormat[0] = 'PDF';
    c.selectedReportType[0] = 'GENERAL';
    c.customizedColumnsWithDecimal[0] = { a: 'A' };
    await show(4, (rc) => {
      rc.outputFileName = 'out';
      rc.sourceCollection = 'a';
      rc.reportFrequency = 'DAILY' as never;
      rc.amountFieldName = 'amt';
      rc.headerColumns = ['h1'];
      rc.customizedHeaderColumns = ['a'];
      rc.customizedHeaderColumnsMap = { a: 'A' };
      rc.emailSubject = 'S';
      rc.emailRecipients = ['to@x.com'];
      rc.emailCcRecipients = ['cc@x.com'];
      rc.reportType = 'GENERAL';
    });
    expect(root().querySelectorAll('.rc-review-card').length).toBe(4);
    ['format', 'collections', 'schedule', 'generation'].forEach((k) => expect(text()).toContain(`reports.reportConfig.stepNav.${k}.title`));
    expect(root().querySelectorAll('.rc-edit-btn').length).toBe(4);
    expect(text()).toContain('reports.reportConfig.labels.recipientCcEmails');
    expect(text()).toContain('cc@x.com');
    expect(text()).toContain('out');
    // the customized columns are listed by their labels
    expect(Array.from(root().querySelectorAll('.rc-review-card--collections .rc-chip')).map((e) => e.textContent?.trim())).toEqual(['A']);
    await show(4, (rc) => { rc.customizedColumns = true; });
    expect(text()).toContain('reports.reportConfig.labels.amountField');
    expect(root().querySelector('.rc-btn-save')!.textContent).toContain('reports.reportConfig.buttons.saveConfiguration');
    click('.rc-remove-report');
    expect(c.config.reportSpecifications.length).toBe(0);
    expect(await exercise()).toBeGreaterThan(0);
  });

  it('walks the footer buttons and the step sidebar', async () => {
    await setup();
    expect(root().querySelector('.rc-btn-prev')).toBeNull();
    click('.rc-btn-cancel');
    expect(location.back).toHaveBeenCalled();
    c.stepCompletion.systemConfig[0] = true;
    c.stepCompletion.dataSource[0] = true;
    c.stepCompletion.storage[0] = true;
    c.stepCompletion.email[0] = true;
    c.stepCompletion.reviewandsave[0] = true;
    await refresh();
    // the current step shows as current, the 4 other finished steps as done
    expect(root().querySelectorAll('.rpt-list .rpt-item.is-done').length).toBe(4);
    click('.rpt-step', 2);
    expect(c.step).toBe(2);
    await refresh();
    click('.rc-btn-prev');
    expect(c.step).toBe(1);
    await refresh();
    click('.rpt-step', 4);
    await refresh();
    expect(c.step).toBe(4);
    expect(root().querySelector('.rc-btn-save')!.textContent).toContain('saveConfiguration');
  });

  it('drives the native checkbox list, time and date-time inputs', async () => {
    await setup();
    c.selectedReportType[0] = 'GENERAL';
    c.fieldNames[0] = ['f1', 'f2'];
    await show(1, (rc) => { rc.headerColumns = []; rc.customizedColumns = false; });
    const boxes = root().querySelectorAll<HTMLInputElement>('.rc-check-list input[type="checkbox"]');
    expect(boxes.length).toBeGreaterThanOrEqual(2);
    boxes[1].click();
    await refresh();
    expect(c.config.reportSpecifications[0].headerColumns).toEqual(['f2']);
    expect(text()).not.toContain('reports.reportConfig.errors.selectAtLeastOneColumn');
    boxes[1].click();
    await refresh();
    expect(c.config.reportSpecifications[0].headerColumns).toEqual([]);
    expect(text()).toContain('reports.reportConfig.errors.selectAtLeastOneColumn');

    c.selectedSchedulesCron[0] = 'SCHEDULE_BUILDER';
    await show(2, (rc) => { rc.reportFrequency = 'DAILY' as never; rc.filtersRequired = false; });
    const time = root().querySelector<HTMLInputElement>('input[type="time"][name="tme_0"]')!;
    time.value = '06:45';
    time.dispatchEvent(new Event('input'));
    await refresh();
    expect(c.formatTime24FromDate(c.config.reportSpecifications[0].time as Date)).toBe('06:45');

    c.selectedSchedulesCron[0] = 'MANUAL';
    c.filteredFilterFieldNames[0] = [{ key: 'k', value: 'K' }] as never;
    c.FiltersDataSource = [[filter({ fieldType: 'DATETIME', fieldValue: null })]];
    await show(2, (rc) => { rc.filtersRequired = true; });
    const dt = root().querySelector<HTMLInputElement>('input[type="datetime-local"]')!;
    dt.value = '2025-03-04T05:10';
    dt.dispatchEvent(new Event('input'));
    await refresh();
    expect((c.FiltersDataSource[0][0].fieldValue as Date).getTime()).toBe(new Date(2025, 2, 4, 5, 10).getTime());
  });

  it('shows the loader while a request is running', async () => {
    await setup();
    c.isLoading = true;
    await refresh();
    expect(root().querySelector('app-loader')).toBeTruthy();
  });
  describe('validation messages and handlers of the remaining states', () => {
    it('shows the required messages of empty column selections and the invalid collection of a join row', async () => {
      await setup();
      c.selectedReportType[0] = 'GENERAL';
      c.fieldNames[0] = ['f1'];
      await show(1, (rc) => {
        rc.headerColumns = [];
        rc.sensitiveColumns = [];
        rc.sourceCollection = '';
        rc.customizedColumns = false;
      });
      await touchAll();
      expect(text()).toContain('reports.reportConfig.errors.selectAtLeastOneColumn');
      expect(text()).toContain('reports.reportConfig.errors.collectionRequired');
      expect(text()).toContain('reports.reportConfig.errors.dateFieldRequired');
    });

    it('renders and exercises join rows with their selectors', async () => {
      await setup();
      c.filteredCollections[0] = ['a'];
      c.customizedColumnsWithDate[0] = { 'a.d': 'D' };
      c.customizedFieldNames[0] = { 'a.x': 'X' };
      c.filteredCustomFields[0] = { 'a.x': 'X' };
      c.baseFieldNames[0] = { k: 'K' };
      c.joinFieldNames[0] = { 0: { j: 'J' } };
      c.maxAllowedHeaderCountForPdf = 1;
      c.selectedReportFormat[0] = 'PDF';
      await show(1, (rc) => {
        rc.relationalJoin = true;
        rc.customizedHeaderColumns = ['a.x'];
        rc.joins = [Object.assign({ fromCollection: 'zzz', localField: 'k', foreignField: 'j', joinType: 'LEFT' }, { alias: 'a' })];
      });
      expect(root().querySelectorAll('.collection-block .rc-join-row').length).toBeGreaterThan(0);
      expect(text()).toContain('reports.reportConfig.hints.maxColumns');
      const inputs = root().querySelectorAll<HTMLInputElement>('input[name="frCollection_0"], input[name="bsCollection_0"]');
      inputs.forEach((i) => {
        i.value = 'unknown';
        i.dispatchEvent(new Event('input'));
        i.dispatchEvent(new Event('blur'));
      });
      await refresh();
      expect(text()).toContain('reports.reportConfig.errors.collectionInvalid');
      expect(await exercise()).toBeGreaterThan(0);
    });

    it('shows the frequency message of a schedule without frequency and the merchant selection change', async () => {
      await setup();
      c.selectedSchedulesCron[0] = 'SCHEDULE_BUILDER';
      await show(2, (rc) => {
        rc.reportFrequency = undefined as never;
      });
      await touchAll();
      expect(text()).toContain('reports.reportConfig.errors.frequencyRequired');
      c.merchantDetails = [];
      await show(0, (rc) => {
        rc.merchantSpecific = true;
        rc.merchantSelectionType = 'SPECIFIC';
      });
      const select = fixture.debugElement.query(By.css('rou-searchable-select[name="merchantSelectTyp_0"]'));
      select.triggerEventHandler('ngModelChange', 'SPECIFIC');
      expect(post.doPost).toHaveBeenCalledWith(expect.stringContaining('merchant'), { productName: 'P1' });
    });

    it('shows the value messages of empty and malformed filter rows', async () => {
      await setup();
      c.selectedSchedulesCron[0] = 'MANUAL';
      c.filteredFilterFieldNames[0] = [{ key: 'k', value: 'K' }] as never;
      c.FiltersDataSource = [[
        filter({ fieldType: 'STRING', fieldName: '', fieldValue: '' }),
        filter({ fieldType: 'INTEGER', fieldValue: 'abc' }),
        filter({ fieldType: 'DECIMAL', fieldValue: 'abc' }),
        filter({ fieldType: 'DATE', fieldValue: null }),
        filter({ fieldType: 'DATETIME', fieldValue: null }),
        filter({ fieldType: 'TIME', fieldValue: null }),
      ]];
      await show(2, (rc) => {
        rc.filtersRequired = true;
        rc.reportFrequency = 'DAILY' as never;
      });
      await touchAll();
      ['valueRequired', 'enterValidValue', 'dateRequired', 'dateTimeRequired', 'timeRequired'].forEach((key) => expect(text()).toContain(`reports.reportConfig.errors.${key}`));
      expect(await exercise()).toBeGreaterThan(0);
    });

    it('shows the pattern message of the read-only file name in the review step', async () => {
      await setup();
      c.selectedReportFormat[0] = 'PDF';
      c.selectedReportType[0] = 'GENERAL';
      await show(4, (rc) => {
        rc.outputFileName = 'bad/name';
        rc.sourceCollection = 'a';
        rc.reportFrequency = 'DAILY' as never;
        rc.amountFieldName = 'amt';
        rc.customizedColumns = false;
        rc.reportType = 'GENERAL';
        rc.customizedHeaderColumns = [];
      });
      c.filteredFieldNames[0] = ['amt'];
      await touchAll();
      expect(root().querySelector('.rc-next-reason')!.textContent).toContain('reports.reportConfig.nextBlocked.fix');
      expect(c.isSaveBlocked()).toBe(true);
      expect(await exercise()).toBeGreaterThan(0);
    });

    it('goes through the sidebar steps and the footer buttons when the steps are completed', async () => {
      await setup();
      [0, 1, 2, 3, 4].forEach((n) => c.markStepCompleted(n, 0));
      await refresh();
      for (const n of [1, 2, 3, 4, 0]) {
        click('.rpt-step', n);
        expect(c.step).toBe(n);
        await refresh();
      }
      const form = fixture.debugElement.query((el) => el.name === 'form');
      form.triggerEventHandler('keydown.enter', { preventDefault: vi.fn() });
      c.step = 3;
      c.selectedStorageOption[0] = 'SFTP';
      await show(3, (rc) => {
        rc.emailSubject = 'S';
        rc.emailRecipients = ['to@x.com'];
        rc.outputFileName = 'out';
      });
      c.isReportFormat[0] = false;
      c.isScheduleCron[0] = false;
      post.doPostAutoSave.mockImplementation(() => of({ success: true, message: 'ok', responseObject: c.config }));
      await refresh();
      click('.rc-btn-next');
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(1);
      expect(c.step).toBe(4);
      expect(c.lastSavedAt).toBeInstanceOf(Date);
      await refresh();
      expect(text()).toContain('reports.reportConfig.stepNav.savedAt');
      click('.rc-btn-save');
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(2);
      expect(location.back).toHaveBeenCalled();
    });

    it('lists the formats and fields of the review step for a SUMMARY report', async () => {
      await setup();
      c.selectedReportFormat[0] = 'XLSX';
      c.selectedReportType[0] = 'SUMMARY';
      await show(4, (rc) => {
        rc.outputFileName = 'out';
        rc.reportType = 'SUMMARY';
        rc.customizedHeaderColumns = [];
        rc.reportFrequency = undefined as never;
      });
      expect(text()).toContain('XLSX');
      expect(text()).toContain('SUMMARY');
      expect(text()).not.toContain('reports.reportConfig.labels.reportFrequency');
      expect(await exercise()).toBeGreaterThan(0);
    });
  });

  describe('wizard redesign (stepper, errors, empty state, scope, footer, review)', () => {
    const reason = () => root().querySelector('.rc-next-reason')?.textContent ?? '';
    const nextButton = () => root().querySelector<HTMLButtonElement>('.rc-btn-next')!;

    it('shows no validation error when the form is first opened', async () => {
      await setup();
      expect(root().querySelectorAll('.is-invalid').length).toBe(0);
      expect(text()).not.toContain('reports.reportConfig.errors.fileNameRequired');
      expect(text()).not.toContain('reports.reportConfig.errors.selectFileFormat');
    });

    it('shows the errors of the step only after the user tries Next, and stays on the step without saving', async () => {
      await setup();
      expect(nextButton().getAttribute('aria-disabled')).toBe('true');
      expect(nextButton().classList).toContain('is-blocked');
      nextButton().click();
      await refresh();
      expect(c.step).toBe(0);
      expect(c.attemptedSteps[0]).toBe(true);
      expect(post.doPostAutoSave).not.toHaveBeenCalled();
      expect(text()).toContain('reports.reportConfig.errors.fileNameRequired');
      expect(text()).toContain('reports.reportConfig.errors.selectFileFormat');
      expect(root().querySelector('input[name="outputFileName_0"]')!.classList).toContain('is-invalid');
    });

    it('shows a field error once that field was changed, before any Next attempt', async () => {
      await setup();
      const input = root().querySelector<HTMLInputElement>('input[name="outputFileName_0"]')!;
      input.value = 'bad/name';
      input.dispatchEvent(new Event('input'));
      await refresh();
      expect(text()).toContain('reports.reportConfig.errors.fileNameInvalid');
      expect(text()).not.toContain('reports.reportConfig.errors.selectFileFormat');
    });

    it('explains under Next why it is disabled and clears the reason once the step is complete', async () => {
      await setup();
      expect(reason()).toContain('reports.reportConfig.nextBlocked.selectFormat');
      expect(reason()).toContain('reports.reportConfig.nextBlocked.fillIn');
      const input = root().querySelector<HTMLInputElement>('input[name="outputFileName_0"]')!;
      input.value = 'Daily_report';
      input.dispatchEvent(new Event('input'));
      click('.file-format-container .report-format-card', 1);
      await refresh();
      expect(c.isNextBlocked()).toBe(false);
      expect(reason().trim()).toBe('');
      expect(nextButton().getAttribute('aria-disabled')).toBeNull();
      nextButton().click();
      expect(c.step).toBe(1);
      expect(post.doPostAutoSave).toHaveBeenCalledTimes(1);
    });

    it('names the missing schedule and the missing recipients in the reason line of their steps', async () => {
      await setup();
      c.isReportFormat[0] = false;
      await show(2);
      expect(reason()).toContain('reports.reportConfig.nextBlocked.selectSchedule');
      c.isScheduleCron[0] = false;
      await show(3, (rc) => { rc.emailSubject = 'S'; rc.emailRecipients = []; rc.emailCcRecipients = []; });
      expect(reason()).toContain('reports.reportConfig.nextBlocked.addRecipient');
      c.isStorageOptions[0] = true;
      await show(4, (rc) => { rc.outputFileName = 'out'; rc.emailRecipients = ['to@x.com']; });
      expect(reason()).toContain('reports.reportConfig.nextBlocked.selectStorage');
      expect(root().querySelector('.rc-ready')).toBeNull();
      c.isStorageOptions[0] = false;
      await refresh();
      expect(reason().trim()).toBe('');
      expect(root().querySelector('.rc-ready')).toBeTruthy();
    });

    it('hides Previous on the first step and shows it on the next ones', async () => {
      await setup();
      expect(root().querySelector('.rc-btn-prev')).toBeNull();
      await show(1);
      expect(root().querySelector('.rc-btn-prev')).toBeTruthy();
      click('.rc-btn-prev');
      expect(c.step).toBe(0);
    });

    it('locks the steps after the first unfinished one and unlocks them as steps are completed', async () => {
      await setup();
      expect(c.lockedStepKeys).toEqual(['collections', 'schedule', 'generation', 'review']);
      expect(root().querySelectorAll('.rpt-list .rpt-item.is-locked').length).toBe(4);
      click('.rpt-step', 2);
      expect(c.step).toBe(0);
      c.markStepCompleted(0, 0);
      await refresh();
      expect(c.completedStepKeys).toEqual(['format']);
      expect(c.lockedStepKeys).toEqual(['schedule', 'generation', 'review']);
      click('.rpt-step', 1);
      expect(c.step).toBe(1);
      // same array instance while nothing changes, so the stepper input does not churn
      expect(c.lockedStepKeys).toBe(c.lockedStepKeys);
    });

    it('shows the empty state with a link to System configuration when the application has no report formats', async () => {
      await setup(undefined, null, true, { success: true, responseObject: [{ productName: 'P1', reportFormat: [], reportType: [] }] });
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      expect(c.formatsStatus).toBe('empty');
      expect(root().querySelectorAll('.report-format-card').length).toBe(0);
      expect(root().querySelector('.rc-empty')).toBeTruthy();
      expect(text()).toContain('reports.reportConfig.formatsState.emptyTitle');
      expect(text()).toContain('reports.reportConfig.formatsState.emptyBody');
      expect(text()).not.toContain('reports.reportConfig.errors.selectFileFormat');
      expect(reason()).toContain('reports.reportConfig.nextBlocked.noFormats');
      click('.rc-empty-action');
      expect(navigate).toHaveBeenCalledWith(['/reports/csearch/SYSTEM_CONFIGURATION']);
    });

    it('treats a successful answer without data as the empty state too', async () => {
      await setup(undefined, null, true, { success: true, responseObject: null });
      expect(c.formatsStatus).toBe('empty');
      expect(toaster.error).not.toHaveBeenCalled();
    });

    it('hides the System configuration link without its privilege and says whom to ask', async () => {
      await setup(undefined, null, false, { success: true, responseObject: [{ reportFormat: [], reportType: [] }] });
      expect(root().querySelector('.rc-empty-action')).toBeNull();
      expect(text()).toContain('reports.reportConfig.formatsState.emptyNoAccess');
    });

    it('offers a retry when the report formats cannot be loaded', async () => {
      await setup(undefined, null, true, new Error('down'));
      expect(c.formatsStatus).toBe('error');
      expect(toaster.error).toHaveBeenCalled();
      expect(text()).toContain('reports.reportConfig.formatsState.errorBody');
      post.doPost.mockImplementation(() => of(FORMATS));
      click('.rc-retry');
      await refresh();
      expect(c.formatsStatus).toBe('ready');
      expect(root().querySelectorAll('.report-format-card').length).toBe(3);
    });

    it('presents the scope as one optional choice that keeps the two flags mutually exclusive', async () => {
      await setup();
      const legend = root().querySelector('.rc-fieldset legend')!;
      expect(legend.classList).not.toContain('required-label');
      const radios = () => root().querySelectorAll<HTMLInputElement>('.rc-scope-input');
      expect(radios().length).toBe(2);
      expect(Array.from(radios()).some((r) => r.checked)).toBe(false);
      radios()[1].click();
      await refresh();
      const rc = c.config.reportSpecifications[0];
      expect(rc.merchantSpecific).toBe(true);
      expect(rc.productSpecific).toBe(false);
      expect(text()).toContain('reports.reportConfig.labels.merchantSelectionType');
      rc.merchantSelectionType = 'ALL';
      radios()[0].click();
      await refresh();
      expect(rc.productSpecific).toBe(true);
      expect(rc.merchantSpecific).toBe(false);
      expect(rc.merchantSelectionType).toBeNull();
      expect(rc.merchantIds).toEqual([]);
      click('.rc-scope-clear');
      await refresh();
      expect(rc.productSpecific).toBe(false);
      expect(rc.merchantSpecific).toBe(false);
      expect(root().querySelector('.rc-scope-clear')).toBeNull();
    });

    it('shows the review per step with Edit links, the schedule in words and no secret values', async () => {
      await setup();
      [0, 1, 2, 3].forEach((n) => c.markStepCompleted(n, 0));
      c.selectedSchedulesCron[0] = 'SCHEDULE_BUILDER';
      c.selectedStorageOption[0] = 'SFTP';
      const instant = vi.spyOn(TestBed.inject(TranslateService), 'instant');
      await show(4, (rc) => {
        rc.outputFileName = 'out';
        rc.reportFrequency = 'WEEKLY' as never;
        rc.dayofWeek = 'MON';
        rc.time = new Date(2025, 0, 1, 7, 5);
        rc.merchantSpecific = true;
        rc.merchantSelectionType = 'SPECIFIC';
        rc.merchantIds = ['m1', 'm2'];
        rc.emailRecipients = ['to@x.com'];
      });
      expect(text()).toContain('reports.reportConfig.scheduleSummary.WEEKLY');
      expect(instant).toHaveBeenCalledWith('reports.reportConfig.scheduleSummary.WEEKLY', { day: 'MON', time: '07:05' });
      expect(text()).toContain('reports.reportConfig.merchantSelection.SPECIFIC (2)');
      expect(text()).toContain('SFTP');
      // the form holds no secret (no password, key or token field), so nothing in the review is masked or hidden
      expect(root().querySelectorAll('.rc-review input[type="password"]').length).toBe(0);
      click('.rc-review-card--schedule .rc-edit-btn');
      expect(c.step).toBe(2);
    });

    it('describes manual and unset schedules and the collections of every kind of report', async () => {
      await setup();
      const spec = c.config.reportSpecifications[0];
      expect(c.scheduleSummary(null)).toBe('—');
      expect(c.scheduleSummary(spec)).toBe('—');
      spec.reportFrequency = 'DAILY' as never;
      c.selectedSchedulesCron[0] = 'MANUAL';
      expect(c.scheduleSummary(spec)).toBe('reports.reportConfig.scheduleSummary.MANUAL');
      c.selectedSchedulesCron[0] = 'SCHEDULE_BUILDER';
      expect(c.scheduleSummary(spec)).toBe('reports.reportConfig.scheduleSummary.DAILY');
      spec.reportFrequency = 'HOURLY_4' as never;
      expect(c.scheduleSummary(spec)).toBe('HOURLY_4');
      expect(c.reviewCollections(null)).toBe('—');
      spec.sourceCollection = 'orders';
      expect(c.reviewCollections(spec)).toBe('orders');
      spec.isMultiCollection = true;
      spec.sourceCollections = ['a', 'b'];
      expect(c.reviewCollections(spec)).toBe('a, b');
      spec.relationalJoin = true;
      spec.baseCollection = 'base';
      expect(c.reviewCollections(spec)).toBe('base');
      expect(c.reviewColumns(null)).toEqual([]);
      expect(c.labelOf({ ALL: 'k.all' }, 'OTHER')).toBe('OTHER');
      expect(c.labelOf({ ALL: 'k.all' }, null)).toBe('—');
    });

    it('shows the application as a badge in the page header and a draft-saved line after an auto-save', async () => {
      await setup();
      expect(root().querySelector('.rc-app-badge')!.textContent).toContain('reports.reportConfig.page.applicationBadge');
      expect(text()).toContain('reports.reportConfig.stepNav.autosaveHint');
      c.lastSavedAt = new Date();
      await refresh();
      expect(text()).toContain('reports.reportConfig.stepNav.savedAt');
    });
  });
});
