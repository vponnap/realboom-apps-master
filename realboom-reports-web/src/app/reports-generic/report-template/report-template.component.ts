import { ChangeDetectorRef, Component, OnDestroy, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { CommonReqObjectVo, ReportTemplate, } from '../../shared/model';
import { ActivatedRoute, Router } from '@angular/router';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { ToastService } from '../../shared/service/toast.service';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import LuckyExcel from 'luckyexcel';
import { LoaderService } from '../../shared/service/loader.service';
import { HttpClient } from '@angular/common/http';
import { NgForm } from '@angular/forms';
import { Observable, Subject } from 'rxjs';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouPendingChangesAware, RouPrivilegeAccessService } from 'rou-shared-lib';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { LuckysheetLoaderService, LuckysheetWindow } from '../report-preview/luckysheet-loader.service';
import {
  BORDER_STYLE_OPTIONS,
  BorderStyleOption,
  DEFAULT_TABLE_HEADER_HEX,
  FONT_FAMILIES,
  FONT_SIZES,
  PAGE_ORIENTATIONS,
  PAGE_SIZES,
  TEMPLATE_EXCEL_CONTAINER_PREFIX,
  TEMPLATE_FORMAT_PDF,
  TEMPLATE_LIST_ROUTE,
  TEMPLATE_PREVIEW_FILE_NAME,
  TEMPLATE_TOAST_KEYS,
} from './report-template.constants';
import { TemplateKind } from '../../shared/html-template.model';
import { isHtmlTemplateKind, TEMPLATE_KIND_HTML, TEMPLATE_KIND_STYLE } from '../../shared/utils/template-kind.util';
import { HtmlTemplatePreviewService } from './html-template/html-template-preview.service';
import {
  HTML_DEFAULT_ORIENTATION,
  HTML_DEFAULT_PAPER_SIZE,
  HTML_TEMPLATE_ERROR_FALLBACK_KEY,
  HTML_TEMPLATE_TEXT_KEYS,
  TEMPLATE_KIND_LABEL_KEYS,
} from './html-template/html-template.constants';
import {
  buildHtmlCreateRequest,
  buildHtmlUpdateRequest,
  draftSnapshot,
  HtmlTemplateDraft,
  HtmlTemplateErrorView,
  htmlSaveBlocker,
  parseHtmlTemplateError,
  SaveBlocker,
  utf8ByteLength,
} from './html-template/html-template.helpers';

@Component({
  selector: 'app-report-template',
  templateUrl: './report-template.component.html',
  styleUrl: './report-template.component.scss',
  standalone: false,
  // One preview service per form: the HTML editor renders through it and the form blocks Save on its findings.
  providers: [HtmlTemplatePreviewService],
})
export class ReportTemplateComponent implements OnInit, OnDestroy, RouPendingChangesAware {
  @ViewChild('templateConfigForm') templateConfigForm!: NgForm;
  templateConfig = new ReportTemplate();
  pageOrientations = PAGE_ORIENTATIONS;
  pagesizes = PAGE_SIZES;
  fontFamilys = FONT_FAMILIES;
  fontSizesArray = FONT_SIZES;
  borderStylesArray: readonly BorderStyleOption[] = BORDER_STYLE_OPTIONS;
  /** Privilege codes the template reads (preview card, save button). */
  readonly privileges = REPORTS_PRIVILEGES;
  activeTab = 'PDF';
  modelkey!: string;
  isCreateTrue!: boolean;
  isEditMode!: boolean;
  productNames!: Array<any>;
  private destroy$ = new Subject<void>();
  private excelPollTimer: ReturnType<typeof setInterval> | null = null;
  pdfPreviewUrl!: SafeResourceUrl;
  excelPreviewHtml!: any;
  private readonly translate = inject(TranslateService);
  private readonly privilegeAccess = inject(RouPrivilegeAccessService);
  private readonly luckysheetLoader = inject(LuckysheetLoaderService);
  private readonly appDialog = inject(RouAppDialogService);

  /* ---------------- HTML templates ---------------- */
  /** Backend codes of the two kinds, for the template. */
  readonly templateKinds = { style: TEMPLATE_KIND_STYLE, html: TEMPLATE_KIND_HTML } as const;
  readonly templateKindLabelKeys = TEMPLATE_KIND_LABEL_KEYS;
  /** Kind of the template on screen: chosen on create (with the privilege), fixed by the loaded template on edit. */
  templateKind: TemplateKind = TEMPLATE_KIND_STYLE;
  readonly htmlPreview = inject(HtmlTemplatePreviewService);
  readonly htmlBody = signal('');
  readonly htmlPaperSize = signal(HTML_DEFAULT_PAPER_SIZE);
  readonly htmlOrientation = signal(HTML_DEFAULT_ORIENTATION);
  readonly htmlTimeZone = signal('');
  /** Body size limit from the starter response (the editor reports it); null until known. */
  readonly htmlMaxBytes = signal<number | null>(null);
  private readonly htmlBytes = computed(() => utf8ByteLength(this.htmlBody()));
  /** Fingerprint of the HTML draft as loaded (unsaved-changes check). */
  private htmlSnapshot = '';
  private htmlSaved = false;
  constructor(private route: ActivatedRoute, private cdr: ChangeDetectorRef, public router: Router,
    private postService: PostService, private toaster: ToastService, private http: HttpClient,
    private sanitizer: DomSanitizer, private loader: LoaderService
  ) {

  }
  /** The privilege the save button needs: the update entry when an existing template is open, else the create entry. */
  get savePrivilege(): string {
    if (this.isHtml) {
      return this.isEditMode ? REPORTS_PRIVILEGES.htmlTemplateSave : REPORTS_PRIVILEGES.htmlTemplateCreate;
    }
    return this.isEditMode ? REPORTS_PRIVILEGES.templateSave : REPORTS_PRIVILEGES.templateCreate;
  }
  /** True when the template on screen is an HTML template. */
  get isHtml(): boolean {
    return this.templateKind === TEMPLATE_KIND_HTML;
  }
  /** The kind choice is offered on create only, and only to a user who may create HTML templates. */
  get canChooseKind(): boolean {
    return !this.isEditMode && this.privilegeAccess.can(REPORTS_PRIVILEGES.htmlTemplateCreate);
  }
  /** On edit the kind is shown read-only: always for an HTML template, for a style one when the user works with HTML. */
  get showKindReadonly(): boolean {
    return this.isEditMode && (this.isHtml || this.privilegeAccess.can(REPORTS_PRIVILEGES.htmlTemplateSave));
  }
  /** Why Save is disabled on the HTML side (empty body, too large, problems to fix), or null. */
  get htmlBlocker(): SaveBlocker | null {
    return this.isHtml ? htmlSaveBlocker(this.htmlBody(), this.htmlBytes(), this.htmlMaxBytes(), this.htmlPreview.issues()) : null;
  }
  /** Switches the kind of a new template (product, name and description are kept; HTML renders PDF only). */
  selectKind(kind: TemplateKind): void {
    if (this.isEditMode || kind === this.templateKind) {
      return;
    }
    this.templateKind = kind;
    if (kind === TEMPLATE_KIND_HTML) {
      this.activeTab = TEMPLATE_FORMAT_PDF;
    }
  }
  /** RouPendingChangesAware: an HTML draft that differs from what was loaded (style forms keep their old behaviour). */
  hasPendingChanges(): boolean {
    return this.isHtml && !this.htmlSaved && draftSnapshot(this.htmlDraft()) !== this.htmlSnapshot;
  }
  confirmDiscardChanges(): Observable<boolean> {
    return this.appDialog.confirm({
      title: this.t(HTML_TEMPLATE_TEXT_KEYS.unsavedTitle),
      message: this.t(HTML_TEMPLATE_TEXT_KEYS.unsavedMessage),
      confirmText: this.t(HTML_TEMPLATE_TEXT_KEYS.unsavedLeave),
      cancelText: this.t(HTML_TEMPLATE_TEXT_KEYS.unsavedStay),
      variant: 'warning',
    });
  }
  /** The HTML side of the form as one value. */
  private htmlDraft(): HtmlTemplateDraft {
    return {
      productName: this.templateConfig.productName ?? '',
      templateName: this.templateConfig.templateName ?? '',
      description: this.templateConfig.description ?? '',
      htmlBody: this.htmlBody(),
      paperSize: this.htmlPaperSize(),
      orientation: this.htmlOrientation(),
      timeZone: this.htmlTimeZone(),
    };
  }
  /** Puts a loaded HTML template into the editor and remembers it as the unchanged state. */
  private loadHtmlTemplate(template: ReportTemplate): void {
    this.templateKind = TEMPLATE_KIND_HTML;
    this.activeTab = TEMPLATE_FORMAT_PDF;
    this.htmlBody.set(template.htmlBody ?? '');
    this.htmlPaperSize.set(template.paperSize || HTML_DEFAULT_PAPER_SIZE);
    this.htmlOrientation.set(template.orientation || HTML_DEFAULT_ORIENTATION);
    this.htmlTimeZone.set(template.renderTimeZone ?? '');
    this.htmlSnapshot = draftSnapshot(this.htmlDraft());
  }
  /** Create -> POST /html/create, edit -> POST /html/update; a refusal shows its findings next to the editor. */
  private saveHtml(): void {
    const draft = this.htmlDraft();
    const call = this.isEditMode
      ? this.postService.htmlTemplateUpdate(buildHtmlUpdateRequest(this.modelkey, draft))
      : this.postService.htmlTemplateCreate(buildHtmlCreateRequest(draft));
    this.isLoading = true;
    call.subscribe({
      next: (res) => {
        this.isLoading = false;
        if (res?.success && res.responseObject) {
          this.htmlSaved = true;
          this.toaster.success(this.t(TEMPLATE_TOAST_KEYS.update), this.t(HTML_TEMPLATE_TEXT_KEYS.saved));
          this.router.navigate([...TEMPLATE_LIST_ROUTE]);
        } else {
          this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), res?.message ?? '');
        }
      },
      error: (err: unknown) => {
        this.isLoading = false;
        const view = parseHtmlTemplateError(err);
        this.htmlPreview.applySaveError(view);
        this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), this.errorText(view));
      },
    });
  }
  /** The translated sentence of an error (with the server's message when only the generic sentence applies). */
  private errorText(view: HtmlTemplateErrorView): string {
    const text: string = this.translate.instant(view.messageKey, view.params);
    return view.messageKey === HTML_TEMPLATE_ERROR_FALLBACK_KEY && view.serverMessage ? text + ' ' + view.serverMessage : text;
  }
  private t(key: string): string {
    return this.translate.instant(key);
  }
  switchTab(tab: string) {
    this.activeTab = tab;
    const preserve = {
      productName: this.templateConfig.productName,
      templateName: this.templateConfig.templateName,
      description: this.templateConfig.description
    };
    this.templateConfigForm.resetForm();
    setTimeout(() => {
      Object.assign(this.templateConfig, preserve);
    });
  }
  resetProduct() {
    this.templateConfig.productName = '';
  }
  onRemovedTemplateLogo() {
    console.log('Removed');
  }
  onRejectedTemplateLogo(reason: any) {
    console.warn('Rejected:', reason);
  }
  onUploadTemplateLogo(meta: any) {
    this.templateConfig.logoAsset = meta;
  }
  ngOnInit(): void {
    this.modelkey = this.route.snapshot.paramMap.get('id')!;
    this.isCreateTrue = !this.modelkey;
    this.isEditMode = !!this.modelkey;
    this.htmlSnapshot = draftSnapshot(this.htmlDraft());
    this.getProductNames();
    if (this.modelkey) {
      this.templateConfigInq(this.modelkey);
    } else {
      this.cdr.detectChanges();
    }
    setTimeout(() => this.cdr.detectChanges(), 0);
  }
  getProductNames(): void {
    this.isLoading = true;
    this.postService
      .getAllData(APIPath.SYSTEM_PRODUCTNAMES)
      .subscribe({
        next: (response: any) => {
          this.isLoading = false;
          if (!response?.success || !response.responseObject) {
            this.toaster.error(
              this.t(TEMPLATE_TOAST_KEYS.apiFailed),
              response?.message ?? this.t(TEMPLATE_TOAST_KEYS.productNamesFailed)
            );
            return;
          }
          this.productNames = response.responseObject;
          this.toaster.success(this.t(TEMPLATE_TOAST_KEYS.retrieve), response.message?.toString());
        },
        error: (err: any) => {
          this.isLoading = false;
          this.toaster.error(
            this.t(TEMPLATE_TOAST_KEYS.apiFailed),
            err?.errorMessage ?? this.t(TEMPLATE_TOAST_KEYS.unexpectedError)
          );
        }
      });
  }
  templateConfigInq(modelkey: string) {
    this.isLoading = true;
    this.postService.doPostInq(APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, modelkey).subscribe((res) => {
      this.isLoading = false;
      if (res.success && res.responseObject) {
        this.templateConfig = res.responseObject;
        if (isHtmlTemplateKind(this.templateConfig.templateKind)) {
          this.loadHtmlTemplate(this.templateConfig);
        } else {
          this.activeTab = this.templateConfig.reportFormat;
          this.loadPreview();
        }
        this.toaster.success(this.t(TEMPLATE_TOAST_KEYS.retrieve), res.message?.toString());
      } else {
        this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), res.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), err.errorMessage?.toString());
    })
  }
  tableHeaderHexColor = DEFAULT_TABLE_HEADER_HEX;
  onTableHeaderColorChange(event: any) {
    this.templateConfig.headerBgColor = event.target.value;
    this.loadPreview();
  }
  onTableXLSXHeaderColorChange(event: any) {
    this.templateConfig.xlsheaderBgColor = event.target.value;
    this.loadPreview();
  }
  onTableBorderColorChange(event: any) {
    this.templateConfig.borderColor = event.target.value;
    this.loadPreview();
  }
  onTableRowStriprColorChange(event: any) {
    this.templateConfig.rowStripColor = event.target.value;
    this.loadPreview();
  }
  save() {
    if (this.isHtml) {
      this.saveHtml();
      return;
    }
    const isUpdate = this.modelkey;
    const endpoint = isUpdate
      ? APIPath.REPORTS_TEMPLATE_CONFIGURATION_UPD
      : APIPath.REPORTS_TEMPLATE_CONFIGURATION_CRE;
    this.templateConfig.reportFormat = this.activeTab;
    this.isLoading = true;
    this.postService.doPost(endpoint, this.templateConfig).subscribe((res) => {
      this.isLoading = false;
      if (res.responseObject) {
        this.router.navigate([...TEMPLATE_LIST_ROUTE]);
        this.toaster.success(this.t(TEMPLATE_TOAST_KEYS.update), res.message?.toString());
      } else {
        this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), res.message?.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), err.errorMessage?.toString());
    })
  }
  cancel() {
    this.router.navigate([...TEMPLATE_LIST_ROUTE]);
  }
  isLoading!: boolean;
  loadPreview() {
    this.templateConfig.reportFormat = this.activeTab;
    // The live preview calls a privileged endpoint: without the privilege the form works, only the preview is off.
    if (!this.privilegeAccess.can(REPORTS_PRIVILEGES.templatePreviewCreate)) {
      return;
    }
    const reqData = new CommonReqObjectVo();
    reqData.requestObject = this.templateConfig;
    reqData.productName = this.templateConfig.productName;
    this.isLoading = true;
    const apiPath = this.postService.getBaseUrl() + APIPath.REPORTS_TEMPLATE_CONFIGURATION_PREVIEW;
    this.http
      .post(apiPath, reqData, { observe: 'response', responseType: 'blob' as 'json' })
      .subscribe({
        next: (res: any) => {
          this.loader.hide();
          this.isLoading = false;
          const blob = (res && res.body) ? (res.body as Blob) : new Blob();
          if (this.activeTab === TEMPLATE_FORMAT_PDF) {
            this.displayPdfBlob(blob);
          } else {
            this.displayXlsxBlob(blob, 0);
          }
        },
        error: (err) => {
          this.loader.hide();
          this.isLoading = false;
          this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), err.errorMessage);
        }
      });
  }
  displayPdfBlob(blob: Blob) {
    const file = new Blob([blob], { type: 'application/pdf' });
    const fileURL = URL.createObjectURL(file);
    this.pdfPreviewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(fileURL);
  }
  displayXlsxBlob(blob: Blob, index: number) {
    const file = new File([blob], TEMPLATE_PREVIEW_FILE_NAME);
    if (!this.pdfPreviewUrl) {
      this.pdfPreviewUrl = [];
    }
    // luckysheet is a global script: load it on first use (it cannot come from angular.json inside a federated remote)
    this.luckysheetLoader.load().then(() => {
      LuckyExcel.transformExcelToLucky(file, (exportJson: any) => {
        if (!exportJson.sheets) {
          alert(this.t(TEMPLATE_TOAST_KEYS.sheetReadFailed));
          return;
        }
        const containerId = `${TEMPLATE_EXCEL_CONTAINER_PREFIX}${index}`;
        this.clearExcelPoll();
        this.excelPollTimer = setInterval(() => {
          const luckysheet = (window as LuckysheetWindow).luckysheet;
          if (luckysheet && document.getElementById(containerId)) {
            this.clearExcelPoll();
            luckysheet.create({
              container: containerId,
              data: exportJson.sheets,
              title: exportJson.info.name
            });
          }
        }, 100);
      });
    }).catch(() => {
      this.toaster.error(this.t(TEMPLATE_TOAST_KEYS.apiFailed), this.t(TEMPLATE_TOAST_KEYS.sheetReadFailed));
    });
  }
  private clearExcelPoll(): void {
    if (this.excelPollTimer !== null) {
      clearInterval(this.excelPollTimer);
      this.excelPollTimer = null;
    }
  }
  // availableColors: string[] = [
  //   '#0000FF', // Blue
  //   '#FF0000', // Red
  //   '#008000', // Green
  //   '#FFA500', // Orange
  //   '#000000', // Black
  //   '#FFFFFF'  // White
  // ];
  selectHEX(value: string) {
    if (value.charAt(0) === '#') {
      value = value.slice(1);
    }
    this.templateConfig.headerBgColor = '#' + value;
  }
  selectHeaderColor(newColor: string): void {
    this.templateConfig.headerBgColor = newColor;
  }
  reset() {
    this.templateConfigForm.resetForm();
  }
  ngOnDestroy() {
    this.clearExcelPoll();
    this.luckysheetLoader.release();
    this.destroy$.next();
    this.destroy$.complete();
  }
}
