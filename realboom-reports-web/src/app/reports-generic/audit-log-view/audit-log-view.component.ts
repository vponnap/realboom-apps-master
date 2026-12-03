import { Component, Inject, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../../shared/service/post.service';
import { ToastService } from '../../shared/service/toast.service';
import { APIPath } from '../../shared/api-enum';
import { AuditLogEntry } from '../../shared/model';
import { AUDIT_LOG_DATE_FORMAT, AUDIT_LOG_TOAST_KEYS } from './audit-log-view.constants';
import { decodeBase64Body, stringifyHeaders } from './audit-log-view.helpers';

@Component({
  selector: 'app-audit-log-view',
  templateUrl: './audit-log-view.component.html',
  styleUrl: './audit-log-view.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class AuditLogViewComponent implements OnInit {
  isLoading!: boolean;
  auditLogEntry = new AuditLogEntry();
  reqHeader!: any;
  respHeader!: any;
  /** Display pattern of the log timestamp (rendered through rouDate). */
  readonly dateFormat = AUDIT_LOG_DATE_FORMAT;
  private readonly translate = inject(TranslateService);
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: any,
    private dialogRef: RptDialogRef<AuditLogViewComponent>,
    private postService: PostService,
    private toaster: ToastService,
  ) {
  }
  ngOnInit(): void {
    if (this.dialogData) {
      let modelkey = this.dialogData.element.id;
      this.view(modelkey);
    }
  }

  view(modelkey: string) {
    this.isLoading = true;
    this.postService.doPostInq(APIPath.TRACELOGS_INQ, modelkey).subscribe((res) => {
      this.isLoading = false;
      if (res.success) {
        this.auditLogEntry = res.responseObject;
        this.reqHeader = stringifyHeaders(res.responseObject.trace.requestHeaders);
        this.respHeader = stringifyHeaders(res.responseObject.trace.responseHeaders);
        this.auditLogEntry.requestBody = this.atob(res.responseObject.requestBody);
        this.auditLogEntry.responseBody = this.atob(res.responseObject.responseBody);
        this.toaster.success(this.translate.instant(AUDIT_LOG_TOAST_KEYS.retrieve), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.translate.instant(AUDIT_LOG_TOAST_KEYS.apiFailed), err.errorMessage.toString());
    })
  }
  atob(data: string) {
    return decodeBase64Body(data);
  }
  cancel() {
    this.dialogRef.close();
  }
}
