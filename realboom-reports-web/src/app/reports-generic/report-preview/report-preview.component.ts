import { Component, Inject, OnDestroy, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import LuckyExcel from 'luckyexcel';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { APIPath } from '../../shared/api-enum';
import { ReportJobLog } from '../../shared/model';
import { LoaderService } from '../../shared/service/loader.service';
import { ToastService } from '../../shared/service/toast.service';
import { PostService } from '../../shared/service/post.service';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { LuckysheetLoaderService, LuckysheetWindow } from './luckysheet-loader.service';
import {
  PREVIEW_CONTAINER_ID,
  PREVIEW_EXCEL_FILE_NAME,
  PREVIEW_FORMAT_CSV,
  PREVIEW_FORMAT_PDF,
  PREVIEW_FORMAT_XLSX,
  PREVIEW_POLL_MS,
  PREVIEW_TOAST_KEYS,
} from './report-preview.constants';
import { resolvePreviewFormat, splitCsvLine } from './report-preview.helpers';

@Component({
  selector: 'app-report-preview',
  templateUrl: './report-preview.component.html',
  styleUrl: './report-preview.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class ReportPreviewComponent implements OnInit, OnDestroy {
  isLoading = false;
  reportsmetadata = new ReportJobLog();
  pdfPreviewUrl: SafeResourceUrl | null = null;
  previewMode: 'PDF' | 'SHEET' | null = null;
  previewTitle = '';
  private objectUrl: string | null = null;
  private sheetPollTimer: ReturnType<typeof setInterval> | null = null;
  private readonly translate = inject(TranslateService);
  private readonly privilegeAccess = inject(RouPrivilegeAccessService);
  private readonly luckysheetLoader = inject(LuckysheetLoaderService);

  constructor(
    @Inject(RPT_DIALOG_DATA) public dialogData: any,
    private dialogRef: RptDialogRef<ReportPreviewComponent>,
    private postService: PostService,
    private toaster: ToastService,
    private http: HttpClient,
    public loader: LoaderService,
    private sanitizer: DomSanitizer,
  ) {}

  ngOnInit(): void {
    this.previewTitle = this.t(PREVIEW_TOAST_KEYS.defaultTitle);
    if (!this.dialogData?.element) {
      this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.detailsMissing));
      return;
    }

    this.reportsmetadata = this.dialogData.element;
    this.previewTitle = this.reportsmetadata.fileName || this.previewTitle;
    this.previewReport(this.reportsmetadata);
  }

  ngOnDestroy(): void {
    this.clearSheetPoll();
    this.revokeObjectUrl();
    this.destroyLuckysheet();
    this.luckysheetLoader.release();
  }

  private t(key: string): string {
    return this.translate.instant(key);
  }

  close(): void {
    this.dialogRef.close();
  }

  previewReport(data: ReportJobLog): void {
    // const payload = {
    //   fileName: this.getPreviewFileName(data),
    //   filePath: this.getPreviewFilePath(data),
    //   productName: data.productName,
    //   fileStorageChannel: data.fileStorageChannel,
    //   reportFormat: this.resolveFormat(data)
    // };


    const payload = {
      requestObject: {
        fileName: this.getPreviewFileName(data),
        filePath: this.getPreviewFilePath(data),
        productName: data.productName,
        fileStorageChannel: data.fileStorageChannel,
        reportFormat: this.resolveFormat(data)
      }
    };

    // The preview calls a privileged endpoint: without the privilege nothing is requested.
    if (!this.privilegeAccess.can(REPORTS_PRIVILEGES.generatedPreviewCreate)) {
      return;
    }

    this.isLoading = true;
    this.loader.show();

    this.postService.previewReport(APIPath.PREVIEW_REPORT, payload as any).subscribe({
      next: (res) => {
        this.isLoading = false;
        this.loader.hide();

        const body = res?.body;
        if (!(body instanceof Blob) || body.size === 0) {
          this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.noFile));
          return;
        }

        if (body.type?.includes('application/json')) {
          this.handleJsonBlobResponse(body, data);
          return;
        }

        this.renderPreview(body, this.resolveFormat(data));
        this.toaster.success(this.t(PREVIEW_TOAST_KEYS.retrieve), this.t(PREVIEW_TOAST_KEYS.loaded));
      },
      error: (err) => {
        this.isLoading = false;
        this.loader.hide();
        this.toaster.error(this.t(PREVIEW_TOAST_KEYS.apiFailed), err?.errorMessage || this.t(PREVIEW_TOAST_KEYS.loadFailed));
      }
    });
  }

  private handleJsonBlobResponse(blob: Blob, data: ReportJobLog): void {
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const json = JSON.parse(reader.result as string);
        const presignedUrl = json?.responseObject?.presignedUrl || json?.presignedUrl;

        if (presignedUrl) {
          this.loadPreviewFromUrl(presignedUrl, data);
          return;
        }

        this.toaster.error(this.t(PREVIEW_TOAST_KEYS.apiFailed), json?.message || this.t(PREVIEW_TOAST_KEYS.unexpectedResponse));
      } catch {
        this.toaster.error(this.t(PREVIEW_TOAST_KEYS.apiFailed), this.t(PREVIEW_TOAST_KEYS.unexpectedResponse));
      }
    };
    reader.readAsText(blob);
  }

  private loadPreviewFromUrl(url: string, data: ReportJobLog): void {
    this.isLoading = true;
    this.loader.show();

    this.http.get(url, { responseType: 'blob' }).subscribe({
      next: (blob) => {
        this.isLoading = false;
        this.loader.hide();
        this.renderPreview(blob, this.resolveFormat(data));
        this.toaster.success(this.t(PREVIEW_TOAST_KEYS.retrieve), this.t(PREVIEW_TOAST_KEYS.loaded));
      },
      error: () => {
        this.isLoading = false;
        this.loader.hide();
        this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.fetchFileFailed));
      }
    });
  }

  private renderPreview(blob: Blob, format: string): void {
    switch (format) {
      case PREVIEW_FORMAT_PDF:
        this.displayPdfBlob(blob);
        break;
      case PREVIEW_FORMAT_XLSX:
        this.displayXlsxBlob(blob);
        break;
      default:
        this.displayCsvBlob(blob);
    }
  }

  private displayPdfBlob(blob: Blob): void {
    this.destroyLuckysheet();
    this.revokeObjectUrl();

    const file = new Blob([blob], { type: 'application/pdf' });
    this.objectUrl = URL.createObjectURL(file);
    this.pdfPreviewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.objectUrl);
    this.previewMode = 'PDF';
  }

  private displayXlsxBlob(blob: Blob): void {
    this.pdfPreviewUrl = null;
    this.previewMode = 'SHEET';

    const file = new File([blob], PREVIEW_EXCEL_FILE_NAME);
    // luckysheet is a global script: load it on first use (it cannot come from angular.json inside a federated remote)
    this.luckysheetLoader.load().then(() => {
      LuckyExcel.transformExcelToLucky(file, (exportJson: any) => {
        if (!exportJson?.sheets?.length) {
          this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.excelReadFailed));
          return;
        }

        this.createLuckysheet(exportJson.sheets, exportJson.info?.name || this.t(PREVIEW_TOAST_KEYS.excelSheetName));
      });
    }).catch(() => {
      this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.excelReadFailed));
    });
  }

  private displayCsvBlob(blob: Blob): void {
    this.pdfPreviewUrl = null;
    this.previewMode = 'SHEET';

    const reader = new FileReader();
    reader.onload = () => {
      const csvText = reader.result as string;
      const lines = csvText.split(/\r?\n/).filter(line => line.trim().length > 0);

      if (!lines.length) {
        this.toaster.error(this.t(PREVIEW_TOAST_KEYS.previewFailed), this.t(PREVIEW_TOAST_KEYS.csvEmpty));
        return;
      }

      const parsedRows = lines.map(line => splitCsvLine(line));
      const maxCols = Math.max(...parsedRows.map(row => row.length));
      const normalized = parsedRows.map(row => {
        while (row.length < maxCols) {
          row.push('');
        }
        return row;
      });

      const csvSheetName = this.t(PREVIEW_TOAST_KEYS.csvSheetName);
      this.createLuckysheet([
        {
          name: csvSheetName,
          data: normalized.map(row =>
            row.map(cell => ({
              v: cell,
              m: cell
            }))
          )
        }
      ], csvSheetName);
    };
    reader.readAsText(blob);
  }

  private createLuckysheet(data: any[], title: string): void {
    const containerId = PREVIEW_CONTAINER_ID;
    this.clearSheetPoll();
    this.sheetPollTimer = setInterval(() => {
      const container = document.getElementById(containerId);
      const luckysheet = (window as LuckysheetWindow).luckysheet;

      if (luckysheet && container) {
        this.clearSheetPoll();
        this.destroyLuckysheet();
        container.innerHTML = '';
        luckysheet.create({
          container: containerId,
          data,
          title,
          lang: 'en',
          showtoolbar: true,
          showinfobar: false,
          allowEdit: false
        });
      }
    }, PREVIEW_POLL_MS);
  }

  private clearSheetPoll(): void {
    if (this.sheetPollTimer !== null) {
      clearInterval(this.sheetPollTimer);
      this.sheetPollTimer = null;
    }
  }

  private resolveFormat(data: ReportJobLog): string {
    return resolvePreviewFormat(data.reportFormat, this.getPreviewFileName(data));
  }

  private getPreviewFileName(data: ReportJobLog): string {
    if (this.resolveRawFormat(data) === PREVIEW_FORMAT_CSV) {
      return (data as any).csvFileName || data.fileName;
    }
    return data.fileName;
  }

  private getPreviewFilePath(data: ReportJobLog): string {
    if (this.resolveRawFormat(data) === PREVIEW_FORMAT_CSV) {
      return (data as any).csvFilePath || (data as any).csvPath || data.filePath;
    }
    return data.filePath;
  }

  private resolveRawFormat(data: ReportJobLog): string {
    return data.reportFormat?.toUpperCase() || '';
  }

  private revokeObjectUrl(): void {
    if (this.objectUrl) {
      URL.revokeObjectURL(this.objectUrl);
      this.objectUrl = null;
    }
  }

  private destroyLuckysheet(): void {
    const luckysheet = (window as LuckysheetWindow).luckysheet;
    if (luckysheet?.destroy) {
      try {
        luckysheet.destroy();
      } catch (error) {
        console.warn('Luckysheet destroy failed', error);
      }
    }
  }
}
