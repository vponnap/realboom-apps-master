import { ChangeDetectorRef, Component, Inject, OnInit, ViewEncapsulation, inject, signal } from '@angular/core';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { APIPath } from '../../shared/api-enum';
import { ReportTemplate } from '../../shared/model';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { TEMPLATE_FORM_ROUTE_PREFIX, TEMPLATE_TOAST_KEYS } from '../report-template/report-template.constants';
import { HtmlTemplatePreviewService } from '../report-template/html-template/html-template-preview.service';
import { HTML_ORIENTATION_KEYS, HtmlCodeKeyMap, TEMPLATE_KIND_LABEL_KEYS } from '../report-template/html-template/html-template.constants';
import { buildHtmlPreviewRequest, formatBytes, shortHash } from '../report-template/html-template/html-template.helpers';
import { isHtmlTemplateKind } from '../../shared/utils/template-kind.util';

// Define the interface for strong typing
interface ReportTemplateData {
  templateName?: string;
  status?: 'Active' | 'Draft';
  version?: string;
  paperSize?: string;
  orientation?: string;
  fontFamily?: string;
  fontSize?: string;
  headerText?: string;
  watermarkText?: string;
  showGeneratedDate?: boolean;
  showPageNumbers?: boolean;
  id: string;
}

@Component({
  selector: 'app-report-template-view',
  templateUrl: './report-template-view.component.html',
  styleUrl: './report-template-view.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false,
  // The HTML preview of this dialog (its own object URLs, revoked when the dialog closes).
  providers: [HtmlTemplatePreviewService],
})
export class ReportTemplateViewComponent implements OnInit {
  activeTab = signal<'pdf' | 'excel'>('pdf');
  templateConfig = new ReportTemplate();
  modelkey!: string;
  isLoading!: boolean;
  /** Privilege codes the dialog reads (the Edit button opens the form, which saves with the update entry). */
  readonly privileges = REPORTS_PRIVILEGES;
  private readonly translate = inject(TranslateService);
  readonly preview = inject(HtmlTemplatePreviewService);
  readonly kindLabelKeys: HtmlCodeKeyMap = TEMPLATE_KIND_LABEL_KEYS;
  readonly orientationKeys: HtmlCodeKeyMap = HTML_ORIENTATION_KEYS;
  constructor(private route: ActivatedRoute, private cdr: ChangeDetectorRef, private postService: PostService, private toaster: ToastService,
    public dialogRef: RptDialogRef<ReportTemplateViewComponent>, private router: Router,
    @Inject(RPT_DIALOG_DATA) public data: { element: ReportTemplateData }
  ) {
  }

  ngOnInit(): void {
    if (this.data.element.id) {
      this.templateConfigInq(this.data.element.id);
    }
  }
  templateConfigInq(modelkey: string) {
    this.isLoading = true;
    this.postService.doPostInq(APIPath.REPORTS_TEMPLATE_CONFIGURATION_INQ, modelkey).subscribe((res) => {
      this.isLoading = false;
      if (res.success) {
        this.templateConfig = res.responseObject;
        if (this.templateConfig.reportFormat === 'PDF') {
          this.activeTab.set('pdf');
        } else if (this.templateConfig.reportFormat === 'XLSX') {
          this.activeTab.set('excel');
        }
        this.toaster.success(this.translate.instant(TEMPLATE_TOAST_KEYS.retrieve), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.translate.instant(TEMPLATE_TOAST_KEYS.apiFailed), err.errorMessage.toString());
    })
  }
  /** True for an HTML template (shown as paper settings, code and preview instead of the PDF/Excel tabs). */
  get isHtml(): boolean {
    return isHtmlTemplateKind(this.templateConfig.templateKind);
  }
  /** Edit opens the form, which saves an HTML template with the HTML update privilege. */
  get editPrivilege(): string {
    return this.isHtml ? REPORTS_PRIVILEGES.htmlTemplateSave : REPORTS_PRIVILEGES.templateSave;
  }
  get sizeText(): string {
    return formatBytes(this.templateConfig.htmlBodyBytes);
  }
  get hashText(): string {
    return shortHash(this.templateConfig.htmlBodySha256);
  }
  bytesText(bytes: number): string {
    return formatBytes(bytes);
  }
  /** Renders the stored HTML body with the built-in sample rows. */
  previewHtml(): void {
    const t = this.templateConfig;
    this.preview.run(buildHtmlPreviewRequest({
      productName: t.productName ?? '',
      templateName: t.templateName ?? '',
      description: '',
      htmlBody: t.htmlBody ?? '',
      paperSize: t.paperSize,
      orientation: t.orientation,
      timeZone: t.renderTimeZone ?? '',
    }));
  }
  close(): void {
    this.dialogRef.close();
  }
  cancel() {
    this.dialogRef.close();
  }
  edit() {
    this.dialogRef.close();
    this.router.navigate([TEMPLATE_FORM_ROUTE_PREFIX + this.templateConfig.id]);
  }
}
