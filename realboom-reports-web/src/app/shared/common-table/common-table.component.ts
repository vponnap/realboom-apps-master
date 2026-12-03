import { Component, Input, OnDestroy, inject } from '@angular/core';
import { TableSearchviewService } from '../service/table-searchview.service';
import { ActivatedRoute, Router } from '@angular/router';
import { PostService } from '../service/post.service';
import { APIPath } from '../api-enum';
import { Observable, Subscription, map, of, switchMap } from 'rxjs';
import { RptDialogService } from '../dialog/rpt-dialog.service';
import { ChatContext, CommonReqObjectVo, ErrorMessageModule, FilterCondition, JobAcceptedResponse, OPSMenu, ReportsMetadata, SearchGroup, searchObj } from '../model';
import { RouAppDialogService, RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { HttpClient } from '@angular/common/http';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { ToastService } from '../service/toast.service';
import { LoaderService } from '../service/loader.service';
import { SystemConfigViewComponent } from '../../reports-generic/system-config-view/system-config-view.component';
import { SelectProductComponent } from '../../reports-generic/select-product/select-product.component';
import { ReportConfigurationViewComponent } from '../../reports-generic/report-configuration-view/report-configuration-view.component';
import { ReportsCustomFieldConfigViewComponent } from '../../reports-generic/reports-custom-field-config-view/reports-custom-field-config-view.component';
import { ReportTemplateViewComponent } from '../../reports-generic/report-template-view/report-template-view.component';
import { AuditLogViewComponent } from '../../reports-generic/audit-log-view/audit-log-view.component';
import { JobLogsViewComponent } from '../../reports-generic/job-logs-view/job-logs-view.component';
import { NotificationService } from '../service/notification.service';
import { ReportPreviewComponent } from '../../reports-generic/report-preview/report-preview.component';
import { ROUTE_TABLE_ID_DATA_KEY } from '../../core/constants/reports-access.constants';
import { TableActionPrivileges } from '../service/table-searchview.constants';
import { hostUserEmail } from '../utils/host-user.util';
import {
  CLOUD_STORAGE_CHANNEL,
  JOB_STATUS_QUEUED,
  NESTED_PATH_BY_TABLE,
  SEARCH_DATE_FIELDS,
  SEARCH_FIELD_MAPPINGS,
  SEARCH_OPERATOR_GTE_FIELDS,
  SEARCH_OPERATOR_LTE_FIELDS,
  TABLE_DEFAULT_PAGE_SIZE,
  TABLE_PAGE_SIZE_OPTIONS,
  DATE_COLUMN_FORMATS,
  TABLE_PAGE_HEADER_FALLBACK,
  TABLE_PAGE_HEADER_KEYS,
  TABLE_PAGE_KICKER_KEY,
  TablePageHeaderKeys,
  TEMPLATE_KIND_COLUMN,
  TEMPLATE_KIND_UNKNOWN_TEXT,
  TEMPLATE_ROW_ACTION_PRIVILEGES,
  TemplateRowAction,
} from './common-table.constants';
import { TemplateKind } from '../html-template.model';
import { TEMPLATE_KIND_HTML, TEMPLATE_KIND_STYLE, templateKindOf } from '../utils/template-kind.util';
import { TEMPLATE_KIND_LABEL_KEYS } from '../../reports-generic/report-template/html-template/html-template.constants';

/** The list whose rows are report templates (style or HTML). */
const TEMPLATE_TABLE_ID = 'REPORTS_TEMPLATE';
import { ISO_DATE_ONLY_PATTERN } from '../utils/iso-date.util';

/**
 * The generic list screen: one component for the six lists (system configuration, custom fields, templates, report
 * configurations, generated reports, trace logs). Which list it shows comes from the route (`data.tableId`, or an `id`
 * route param); the columns, API paths and action privileges come from TableSearchviewService.
 */
@Component({
  selector: 'app-common-table',
  standalone: false,
  templateUrl: './common-table.component.html',
  styleUrl: './common-table.component.scss',
})
export class CommonTableComponent implements OnDestroy {
  excludedTableIds: string[] = [];
  editAllowedTables: string[] = [];
  deleteNotAllowedTables: string[] = [];
  downloadAllowedTables: string[] = [];

  selectedTab = 'users';
  filters = new searchObj();
  ctFields: any = [];
  breadCrumb = new Array<OPSMenu>();
  /** Columns handed to rou-common-table (labels translated, dates shown in the user's timezone). */
  columns: RouCommonTableColumn<Record<string, unknown>>[] = [];
  private columnLabelKeys: { [key: string]: string } = {};
  /** Translation key of the page header kicker (the Reports section). */
  readonly pageKickerKey = TABLE_PAGE_KICKER_KEY;
  /** Translation keys of the page header title and subtitle of the list shown. */
  pageHeader: TablePageHeaderKeys = TABLE_PAGE_HEADER_FALLBACK;
  /** Privilege codes behind the actions of the list shown; empty when the list is unknown. */
  privileges: TableActionPrivileges | null = null;
  pageIndex!: number;
  pageNumber = 0;
  displayedColumns!: string[];
  /** Rows of the current page. */
  rows: any[] = [];
  private searchAfterMap: { [page: number]: any[] } = {};
  modelKey!: string;
  messageId!: APIPath;
  @Input() tableID!: string;
  private routeSubscription!: Subscription;
  isSearch!: boolean;
  value: any;
  apiurl!: APIPath;
  downloadurl!: APIPath;
  searchApiurl!: APIPath;
  pagesize = 10;
  fileType: any;
  currentPage: number = 1;
  pageSize: number = TABLE_DEFAULT_PAGE_SIZE;
  pageSizeOptions: number[] = [...TABLE_PAGE_SIZE_OPTIONS];
  totalElements: number = 0;
  isSearchActive: boolean = false;
  searchQuery: string = '';
  isLoading!: boolean;
  highlightIndex!: number;
  today: Date = new Date();
  private readonly translate = inject(TranslateService);
  private readonly appDialog = inject(RouAppDialogService);
  private readonly rouTimezone = inject(RouTimezoneService);
  private langSubscription?: Subscription;
  constructor(
    public tableService: TableSearchviewService,
    private route: ActivatedRoute,
    public postService: PostService,
    private router: Router,
    public dialog: RptDialogService,
    private http: HttpClient,
    public toaster: ToastService,
    public loader: LoaderService,
    private notificationService: NotificationService
  ) {
    this.routeSubscription = this.route.params.subscribe(routeParams => {
      this.tableID = routeParams?.['id'] ?? this.route.snapshot.data?.[ROUTE_TABLE_ID_DATA_KEY];
      this.rows = [];
      this.currentPage = 1;
      this.getTable();
      this.today = new Date();
    });
    this.langSubscription = this.translate.onLangChange.subscribe(() => this.buildColumns());
  }
  /** Translated text for a key of the shared reports namespace. */
  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }
  getTable() {
    this.filters = new searchObj();
    this.pageHeader = TABLE_PAGE_HEADER_KEYS[this.tableID] ?? TABLE_PAGE_HEADER_FALLBACK;
    this.privileges = this.tableService.getActionPrivileges(this.tableID);
    const columnsData = this.tableService.getColumnName(this.tableID);
    this.displayedColumns = columnsData.displayedColumns;
    this.columnLabelKeys = columnsData.columnNames;
    this.buildColumns();
    this.apiurl = this.tableService.getAPIPATH(this.tableID);
    this.downloadurl = this.tableService.getDownloadAPIPATH(this.tableID);
    this.searchApiurl = this.tableService.getSearchAPIPATH(this.tableID);
    this.getAll(0, this.pageSize);
  }
  ngOnDestroy() {
    if (this.routeSubscription) {
      this.routeSubscription.unsubscribe();
    }
    this.langSubscription?.unsubscribe();
  }
  /** Data columns of the list (the action column is rou-common-table's own); date columns use the user's timezone. */
  private buildColumns(): void {
    this.columns = this.displayedColumns
      .filter((field) => field !== 'action')
      .map((field) => {
        const column: RouCommonTableColumn<Record<string, unknown>> = {
          key: field,
          label: this.t(this.columnLabelKeys[field] ?? field),
          sortable: true,
          tooltip: true,
        };
        const format = DATE_COLUMN_FORMATS[field];
        if (format) {
          column.render = (row) => (row[field] ? this.rouTimezone.formatDateTime(row[field], format) || '-' : '-');
        }
        if (field === TEMPLATE_KIND_COLUMN) {
          column.render = (row) => {
            const kind = templateKindOf(row[field]);
            return kind ? this.t(TEMPLATE_KIND_LABEL_KEYS[kind]) : TEMPLATE_KIND_UNKNOWN_TEXT;
          };
        }
        return column;
      });
  }
  new(tableID: string) {
    switch (tableID) {
      case 'REPORTS_CUSTOM_FIELDS':
        this.router.navigate(['reports/reports-custom-fields/cre']);
        break;
      case 'REPORTS_CONFIGURATION':
        this.dialog.open(SelectProductComponent, {});
        break;
      case 'SYSTEM_CONFIGURATION':
        this.router.navigate(['reports/system-config/cre']);
        break;
      case 'REPORTS_TEMPLATE':
        this.router.navigate(['reports/report-template/cre']);
        break;
      default:
        break;
    }
  }
  edit(tableID: string, element: any) {
    switch (tableID) {
      case 'REPORTS_CUSTOM_FIELDS':
        this.router.navigate(['reports/reports-custom-fields/' + element.id]);
        break;
      case 'REPORTS_CONFIGURATION':
        this.router.navigate(['reports/reports-config/' + element.id]);
        break;
      case 'SYSTEM_CONFIGURATION':
        this.router.navigate(['reports/system-config/' + element.id]);
        break;
      case 'REPORTS_TEMPLATE':
        this.router.navigate(['reports/report-template/' + element.id]);
        break;
      case 'REPORTS':
        this.dialog.open(ReportPreviewComponent, {
          data: { element },
          width: '850px',
          maxWidth: '95vw',
          height: '94vh',
          maxHeight: '94vh',
          panelClass: 'report-template-preview-dialog'
        });
        break;
      default:
        break;
    }
  }
  view(tableID: string, element: any) {
    switch (tableID) {
      case 'REPORTS_TEMPLATE':
        this.dialog.open(ReportTemplateViewComponent, {
          width: '1055px',
          maxWidth: '95vw',
          height: '94vh',
          maxHeight: '94vh',
          panelClass: 'report-template-preview-dialog',
          data: { element }
        });
        break;
      case 'REPORTS_CUSTOM_FIELDS':
        this.dialog.open(ReportsCustomFieldConfigViewComponent, {
          data: { element }
        });
        break;
      case 'REPORTS_CONFIGURATION':
        this.dialog.open(ReportConfigurationViewComponent, {
          data: { element }
        });
        break;
      case 'SYSTEM_CONFIGURATION':
        this.dialog.open(SystemConfigViewComponent, {
          data: { element }
        });
        break;
      case 'AUDITLOG':
        this.dialog.open(AuditLogViewComponent, {
          data: { element },
          width: '850px',
          maxWidth: '95vw',
          height: '94vh',
          maxHeight: '94vh',
          panelClass: 'report-template-preview-dialog'
        });
        break;
      case 'REPORTS':
        this.dialog.open(JobLogsViewComponent, {
          data: { element },
          width: '850px',
          maxWidth: '95vw',
          height: '94vh',
          maxHeight: '94vh',
          panelClass: 'report-template-preview-dialog'
        });
        break;
      default:
        break;
    }
  }
  /** Runs the search with the filters chosen in the inline filter bar. */
  onFiltersApplied(filters: searchObj): void {
    this.filters = filters;
    this.search();
  }
  applyFilters() { }

  clearFilters() {
    this.filters = new searchObj();
  }
  getAll(pageNumber: number, pageSize: number): void {
    this.rows = [];
    this.isLoading = true;
    this.loader.show();
    this.postService.doPostGetAll(this.apiurl, pageNumber, pageSize).subscribe(
      (response: any) => this.handleGetAllSuccess(response),
      (error: ErrorMessageModule) => this.handleError(error)
    );
  }
  handleGetAllSuccess(response: any) {
    const dataArr = response.responseObject?.content || response.responseObject?.records || [];
    this.loader.hide();
    this.isLoading = false;
    this.totalElements =
      response.responseObject?.totalElements ||
      response.responseObject?.total ||
      response.totalCount || 0;
    this.rows = dataArr;
    const nextSearchAfter = response.responseObject?.nextSearchAfter;
    if (nextSearchAfter) {
      this.searchAfterMap[this.currentPage] = nextSearchAfter;
    }
    this.toaster.success(this.t('reports.common.toasts.retrieve'), response.message?.toString());
  }
  trackById(index: number, item: any): number {
    return item.id;
  }
  handleError(error: any) {
    this.loader.hide();
    this.isLoading = false;
    this.toaster.error(this.t('reports.common.toasts.apiFailed'), error.errorMessage?.toString());
  }
  /**
   * Privilege code(s) of a row action: on the template list Edit and Delete follow the row's kind (style or HTML, either
   * when the row does not say); every other list uses the list's own code.
   */
  rowPrivilege(action: TemplateRowAction, element: Record<string, unknown>, listCode: string): string | readonly string[] {
    if (this.tableID !== TEMPLATE_TABLE_ID) {
      return listCode;
    }
    return TEMPLATE_ROW_ACTION_PRIVILEGES[templateKindOf(element['templateKind']) ?? 'UNKNOWN'][action];
  }
  deleteRecord(element: any, index: number): void {
    this.highlightIndex = index;
    this.appDialog.confirm({
      title: this.t('reports.common.confirmDelete.title'),
      message: this.t('reports.common.confirmDelete.message'),
      confirmText: this.t('reports.common.confirmDelete.delete'),
      cancelText: this.t('reports.common.confirmDelete.cancel'),
      variant: 'danger',
    }).subscribe(confirmed => {
      if (confirmed) {
        this.confirmDelete(element);
      }
    });
  }
  /** The template's kind: from the row, else from /inq (a row of the search index may not carry it; old rows are STYLE). */
  private templateKindFor(id: string, element: Record<string, unknown>): Observable<TemplateKind> {
    const known = templateKindOf(element['templateKind']);
    if (known) {
      return of(known);
    }
    return this.postService.doPostInq(APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, id)
      .pipe(map((res: { responseObject?: { templateKind?: unknown } }) => templateKindOf(res?.responseObject?.templateKind) ?? TEMPLATE_KIND_STYLE));
  }
  /** The delete call of a row: an HTML template goes to /html/delete, everything else to the list's delete path. */
  private deleteCall(id: string, element: Record<string, unknown>): Observable<unknown> {
    const deletePath = this.tableService.getDeleteAPIPATH(this.tableID);
    if (this.tableID !== TEMPLATE_TABLE_ID) {
      return this.postService.doPostInq(deletePath, id);
    }
    return this.templateKindFor(id, element).pipe(
      switchMap((kind): Observable<unknown> => kind === TEMPLATE_KIND_HTML
        ? this.postService.htmlTemplateDelete(id)
        : this.postService.doPostInq(deletePath, id)),
    );
  }
  private confirmDelete(element: Record<string, unknown>): void {
    const id = String(element['id']);
    this.loader.show();
    this.isLoading = true;
    this.deleteCall(id, element).subscribe({
      next: (res: any) => {
        this.loader.hide();
        this.isLoading = false;
        this.toaster.success(this.t('reports.common.toasts.delete'), res.message || this.t('reports.common.toasts.recordDeleted'));
        this.removeDeletedItemFromTable(element['id'] as string);
      },
      error: (err) => {
        this.loader.hide();
        this.isLoading = false;
        this.toaster.error(this.t('reports.common.toasts.apiFailed'), err.errorMessage || this.t('reports.common.toasts.deleteFailed'));
      }
    });
  }
  private removeDeletedItemFromTable(deletedId: string): void {
    const updatedData = this.rows.filter((item: any) => item.id !== deletedId);
    this.totalElements = Math.max(0, this.totalElements - 1);
    this.rows = updatedData;
    if (updatedData.length === 0 && this.currentPage > 1) {
      this.currentPage--;
      this.getAll(this.currentPage - 1, this.pageSize);
    }
    this.highlightIndex = -1;
  }
  goToPage(page: number) {
    if (page >= 1 && page <= this.totalPages) {
      this.currentPage = page;
      if (this.isSearchActive) {
        // Paging inside a filtered result is not wired in the original either (the search-after cursor is read but unused).
      } else {
        this.getAll(this.currentPage - 1, this.pageSize);
      }
    }
  }

  onPageSizeChange() {
    if (this.isSearchActive) {
      // Not wired in the original either.
    } else {
      const pageNumber = this.currentPage === 1 ? 0 : this.currentPage;
      this.getAll(pageNumber, this.pageSize);
    }
  }

  get totalPages(): number {
    return Math.ceil(this.totalElements / this.pageSize);
  }

  /** Whether another page exists (drives rou-table-footer's Next). */
  get hasMore(): boolean {
    return this.currentPage < this.totalPages;
  }

  /** rou-table-footer reports a 0-based page; the screen keeps a 1-based current page. */
  onFooterPage(page: number): void {
    this.goToPage(page + 1);
  }

  onFooterSize(size: number): void {
    this.pageSize = size;
    this.onPageSizeChange();
  }

  downloadReport(data: ReportsMetadata): void {
    this.loader.show();
    this.isLoading = true;
    const payload = {
      requestObject: {
        fileName: data.fileName,
        filePath: data.filePath,
        productName: data.productName,
        fileStorageChannel: data.fileStorageChannel
      }
    };
    // No Authorization header here: Rider_Web's HTTP interceptor adds the bearer token to every request.
    const apiPath = this.postService.getBaseUrl() + this.downloadurl;
    this.http.post<any>(apiPath, payload).subscribe({
      next: (res) => {
        this.loader.hide();
        this.isLoading = false;

        if (data.fileStorageChannel === CLOUD_STORAGE_CHANNEL) {
          this.downloadFromPresignedUrl(
            res?.responseObject?.presignedUrl,
            data.fileName
          );
        } else {
          this.downloadDirect(res, data.fileName);
        }
      },
      error: (err) => {
        this.loader.hide();
        this.isLoading = false;
        this.toaster.error(this.t('reports.common.toasts.error'), err?.errorMessage || this.t('reports.common.toasts.downloadFailed'));
      }
    });
  }
  private downloadFromPresignedUrl(url: string, filename: string): void {
    if (!url) {
      this.toaster.error(this.t('reports.common.toasts.error'), this.t('reports.common.toasts.invalidDownloadUrl'));
      return;
    }
    this.http.get(url, { responseType: 'blob' }).subscribe(blob => {
      saveAs(blob, filename);
    });
  }
  private downloadDirect(res: any, filename: string): void {
    const blob = new Blob([res], { type: 'application/octet-stream' });
    saveAs(blob, filename);
  }

  fieldMappings: { [key: string]: string } = { ...SEARCH_FIELD_MAPPINGS };

  dateFieldNames: string[] = [...SEARCH_DATE_FIELDS];

  selectedDropdownField: string = '';

  search(isClear: boolean = false, isPagination: boolean = false, nextSearchAfter: any = null): void {
    this.pageNumber = 0;
    const nestedPath = NESTED_PATH_BY_TABLE[this.tableID];
    let requestBody: any;
    if (isClear) {
      this.isSearchActive = false;
      const group: any[] = [];
      const topGroup = {
        criteria1: 0,
        group: [{
          criteria1: 0,
          group,
          ...(nestedPath ? { nestedPath } : {})
        }]
      };
      requestBody = {
        page: this.pageNumber,
        size: this.pageSize,
        sortField: 'id',
        sortOrder: 'DESC',
        searchAfter: null,
        requestObject: {
          group: topGroup
        }
      };
    } else {
      this.isSearchActive = true;
      const groupConditions: FilterCondition[] = Object.keys(this.filters)
        .filter((key: any) =>
          this.filters[key] !== null &&
          this.filters[key] !== '' &&
          this.filters[key] !== undefined &&
          this.fieldMappings[key]
        )
        .map((key) => {
          let value = this.filters[key];
          if (this.dateFieldNames.includes(key)) {
            value = this.convertDateToYMD(value);
          }
          let operator = 'EQUAL';
          if (SEARCH_OPERATOR_GTE_FIELDS.includes(key)) {
            operator = 'GTE';
          } else if (SEARCH_OPERATOR_LTE_FIELDS.includes(key)) {
            operator = 'LTE';
          }
          return {
            field: this.fieldMappings[key],
            operator: operator,
            value: value
          };
        });
      const nestedGroup: SearchGroup = {
        criteria1: 0,
        group: groupConditions,
        ...(nestedPath ? { nestedPath } : {})
      };
      const topGroup = {
        criteria1: 0,
        group: [nestedGroup]
      };
      requestBody = {
        page: this.pageNumber,
        size: this.pageSize,
        sortField: 'id',
        sortOrder: 'DESC',
        searchAfter: isPagination ? nextSearchAfter : null,
        requestObject: {
          group: topGroup
        }
      };
    }
    this.loader.show();
    this.isLoading = true;
    this.postService.doPostGetAllWithSearch(this.searchApiurl, 0, this.pageSize, requestBody).subscribe(
      (response: any) => {
        this.loader.hide();
        this.isLoading = false;
        if (response.success) {
          this.rows = response?.responseObject?.records || [];
          this.totalElements = response?.responseObject?.total || 0;
          if (response?.responseObject?.nextSearchAfter) {
            this.searchAfterMap[this.currentPage] = response.responseObject.nextSearchAfter;
          }
          this.toaster.success(this.t('reports.common.toasts.retrieve'), response?.message?.toString());
        } else {
          this.toaster.success(this.t('reports.common.toasts.apiFailed'), response?.message?.toString());
        }
      },
      (error) => {
        this.loader.hide();
        this.isLoading = false;
        const backendMsg = error?.errorMessage || error?.message;
        this.toaster.error(this.t('reports.common.toasts.apiFailed'), backendMsg);
      }
    );
  }

  convertDateToYMD(dateInput: any): string {
    if (!dateInput) return '';
    let date: Date;
    if (dateInput instanceof Date) {
      date = dateInput;
    }
    else if (typeof dateInput === 'string') {
      if (ISO_DATE_ONLY_PATTERN.test(dateInput)) {
        // Value of a native date input: already the calendar date to send (parsing it would shift it by the UTC offset).
        return dateInput;
      }
      if (dateInput.includes('/')) {
        const [day, month, year] = dateInput.split('/');
        date = new Date(+year, +month - 1, +day);
      } else {
        date = new Date(dateInput);
      }
    } else {
      return '';
    }
    if (isNaN(date.getTime())) return '';
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  clearSearch() {
    this.selectedDropdownField = '';
    this.filters = new searchObj();
    this.searchAfterMap = {};
    this.currentPage = 1;
    this.isSearchActive = false;
    this.getAll(0, 10);
  }

  /** Index of a row of the current page (the row-action template only receives the row). */
  rowIndex(row: unknown): number {
    return this.rows.indexOf(row);
  }

  retryReport(data: ReportsMetadata) {
    this.loader.show();
    this.isLoading = true;
    const reportSpec = {
      outputFileName: data.fileName.split('-')[0],
    }
    const reqData = new CommonReqObjectVo();
    reqData.requestObject = reportSpec;
    reqData.productName = data.productName;
    this.loader.show();
    this.isLoading = true;
    this.postService
      .previewReport(APIPath.RETRY_JOB, reqData)
      .subscribe({
        next: (res: any) => this.handleRetryJobResponse(res),
        error: () => this.handleRetryJobError()
      });
  }
  private handleRetryJobError(): void {
    this.loader.hide();
    this.isLoading = false;
    this.toaster.error(
      this.t('reports.common.toasts.apiFailed'),
      this.t('reports.common.toasts.retryFailed')
    );
  }
  private handleRetryJobResponse(res: JobAcceptedResponse): void {
    this.loader.hide();
    this.isLoading = false;
    if (res?.status === JOB_STATUS_QUEUED) {
      this.toaster.success(res.message, this.t('reports.common.toasts.jobAccepted'));
    } else {
      this.toaster.error(res?.message || this.t('reports.common.toasts.unexpectedJobStatus'), this.t('reports.common.toasts.warning'));
    }
  }
  chatOpen = false;
  chatContext: ChatContext | null = null;
  chatPrefill: any
  askRow(row: any, rowIndex: number) {
    this.chatContext = { tableId: this.tableID, row, rowIndex, mode: 'ROW' };
    this.chatOpen = true;
    this.chatPrefill =
      `${this.t('reports.common.chat.explainRow')}\n` +
      `${JSON.stringify(row, null, 2)}\n`;
    this.notificationService.notifications = this.chatPrefill;
  }

  onChatSend(evt: { text: string; context: ChatContext | null; messageId: string }) {
    const payload = {
      message: evt.text,
      context: evt.context,          // includes tableId + row data
      user: hostUserEmail()
    };
    this.notificationService.sendMessageToBackend(payload);
  }

}
