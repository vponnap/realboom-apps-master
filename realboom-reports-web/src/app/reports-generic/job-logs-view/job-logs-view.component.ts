import { Component, Inject, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { ReportJobLog } from '../../shared/model';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateService } from '@ngx-translate/core';
import { ToastService } from '../../shared/service/toast.service';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { JOB_LOG_TOAST_KEYS } from './job-logs-view.constants';

@Component({
  selector: 'app-job-logs-view',
  templateUrl: './job-logs-view.component.html',
  styleUrl: './job-logs-view.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class JobLogsViewComponent implements OnInit {

  isLoading!: boolean;
  reportsmetadata = new ReportJobLog();
  reqHeader!: any;
  respHeader!: any;
  private readonly translate = inject(TranslateService);
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: any,
    private dialogRef: RptDialogRef<JobLogsViewComponent>,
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
    this.postService.doPostInq(APIPath.JOBLOGS_INQ, modelkey).subscribe((res) => {
      this.isLoading = false;
      if (res.success) {
        this.reportsmetadata = res.responseObject;
        this.toaster.success(this.translate.instant(JOB_LOG_TOAST_KEYS.retrieve), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.translate.instant(JOB_LOG_TOAST_KEYS.apiFailed), err.errorMessage.toString());
    })
  }
  cancel() {
    this.dialogRef.close();
  }
}
