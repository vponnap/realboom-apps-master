import { Component, Inject, OnInit, inject } from '@angular/core';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { ReportConfiguration } from '../../shared/model';
import { ToastService } from '../../shared/service/toast.service';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { RC_REPORT_FORMATS, RC_TOAST_KEYS as T } from '../reports-configuration-new/reports-configuration-new.constants';
import { REPORTS_ROUTES } from '../select-product/select-product.constants';
import { selectedColumnsOf, totalColumnsOf } from './report-configuration-view.helpers';

/** Read-only dialog showing one report configuration (opened from the list's view action). */
@Component({
  selector: 'app-report-configuration-view',
  templateUrl: './report-configuration-view.component.html',
  styleUrl: './report-configuration-view.component.scss',
  standalone: false
})
export class ReportConfigurationViewComponent implements OnInit {
  private readonly translate = inject(TranslateService);
  /** Privilege codes the template wraps its actions with. */
  readonly privileges = REPORTS_PRIVILEGES;
  config = new ReportConfiguration();
  sourceCollections!: Array<string>;
  selectedReportFormat: string[] = [];
  isReportFormat: boolean[] = [];
  selectedSchedulesCron: string[] = [];
  isScheduleCron: boolean[] = [];
  isDeliveryOptions: boolean[] = [];
  selectedDeliveryOption: string[] = [];
  selectedReportType: string[] = [];
  isReportType: boolean[] = [];
  isliveReport: boolean[] = [];
  enableCollection!: boolean;
  enableFields!: boolean;
  customizedFieldNames!: Array<string>;
  fieldNames!: Array<string>;
  ruleAdded: boolean[] = [];
  rules: any[] = [];
  transactionRules: any[] = [];
  reportFormats = RC_REPORT_FORMATS;
  activeReportIndex: number = 0;
  activeReportSpec: any = null;
  isLoading!: boolean;
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: any, private postService: PostService, private router: Router,
    private dialogRef: RptDialogRef<ReportConfigurationViewComponent>, private toaster: ToastService) {

  }
  ngOnInit(): void {
    if (this.dialogData) {
      let modelkey = this.dialogData.element.id;
      this.view(modelkey);
    }
  }

  view(id: any) {
    this.isLoading = true;
    this.postService.doPostInq(APIPath.REPORTS_CONFIGURATION_INQ, id).subscribe((res: any) => {
      this.isLoading = false;
      if (res.success) {
        this.config = res.responseObject;
        this.getsourceCollections(this.config.productName);
        this.config.reportSpecifications.forEach((ele, i) => {
          this.isReportFormat[i] = false;
          this.isDeliveryOptions[i] = false;
          this.isReportType[i] = false;
          this.isScheduleCron[i] = false;
          this.isSelected(ele.reportFormat);
          if (ele.customizedColumns) {
            this.customColumns();
            this.getFieldNames(ele.sourceCollection, i);
          } else {
            this.getFieldNames(ele.sourceCollection, i);
          }
          const customizedMap = ele.customizedHeaderColumns;
          if (customizedMap && typeof customizedMap === 'object') {
            this.config.reportSpecifications[i].customizedHeaderColumns = Object.keys(customizedMap);
          }
          this.selectedReportType[i] = this.config.reportSpecifications[i].reportType;
          this.selectedReportFormat[i] = this.config.reportSpecifications[i].reportFormat;
          this.selectedSchedulesCron[i] = this.config.reportSpecifications[i].cronScheduleType;
          this.selectedDeliveryOption[i] = this.config.reportSpecifications[i].deliveryChannel;
          this.changeTonextReportSpec(0);
        });
        this.toaster.success(this.tr(T.retrieve), res.message.toString());
      } else {
        this.toaster.error(this.tr(T.apiFailed), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.tr(T.apiFailed), err.errorMessage.toString());
    })
  }
  getsourceCollections(productName: string) {
    this.isLoading = true;
    this.postService.doPostTestConnection(APIPath.MONGO_TESTCONNECTION, productName, '', "COLLECTIONS").subscribe((response: any) => {
      this.isLoading = false;
      if (response.success) {
        this.sourceCollections = response.responseObject.collections;
        this.enableCollection = true;
        this.toaster.success(this.tr(T.retrieve), response.message.toString());
      } else {
        this.toaster.error(this.tr(T.apiFailed), response.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.tr(T.apiFailed), err.errorMessage.toString());
    })
  }
  isSelected(key: string) {
    return this.reportFormats.some(p => p.key === key);
  }
  customColumns() {
    this.isLoading = true;
    this.postService.doPostTestCustomFields(APIPath.CUSTOMIZED_COLLLECTIONS, this.config.productName, '').subscribe((response: any) => {
      this.isLoading = false;
      if (response.success) {
        this.sourceCollections = response.responseObject.collections;
        this.enableCollection = true
        this.toaster.success(this.tr(T.retrieve), response.message.toString());
      } else {
        this.toaster.error(this.tr(T.apiFailed), response.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.tr(T.apiFailed), err.errorMessage.toString());
    })
  }
  customFields(collectionName: string, index: number) {
    this.isLoading = true;
    this.postService.doPostTestCustomFields(APIPath.CUSTOMIZED_FIELDS, this.config.productName, collectionName).subscribe((response: any) => {
      this.isLoading = false;
      if (response.success) {
        this.customizedFieldNames = this.customizedFieldNames || [];
        this.customizedFieldNames[index] = response.responseObject.fields;
        this.enableCollection = true
        this.toaster.success(this.tr(T.retrieve), response.message.toString());
      } else {
        this.toaster.error(this.tr(T.apiFailed), response.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.tr(T.apiFailed), err.errorMessage.toString());
    })
  }
  getFieldNames(sourceCollection: string, index: number) {
    if (this.config.reportSpecifications[index].customizedColumns) {
      return this.customFields(sourceCollection, index);
    }
    this.isLoading = true;
    this.postService.doPostTestConnection(APIPath.MONGO_TESTCONNECTION, this.config.productName, sourceCollection, "FIELDS").subscribe((response: any) => {
      this.isLoading = false;
      if (response.success) {
        this.fieldNames = response.responseObject.fields;
        this.enableFields = true;
        this.toaster.success(this.tr(T.retrieve), response.message.toString());
      } else {
        this.toaster.error(this.tr(T.apiFailed), response.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.tr(T.error), err.errorMessage.toString());
    })
  }
  changeTonextReportSpec(index: number) {
    this.activeReportIndex = index;
    this.activeReportSpec = this.config.reportSpecifications[index];
  }
  cancel() {
    this.dialogRef.close();
  }
  edit() {
    this.dialogRef.close();
    this.router.navigate([REPORTS_ROUTES.editConfigurationPrefix + this.config.id]);
  }
  get totalColumns(): number {
    return totalColumnsOf(this.activeReportSpec);
  }
  get selectedColumns(): string[] {
    return selectedColumnsOf(this.activeReportSpec);
  }

  /** Translates a key at call time (toast titles). */
  private tr(key: string): string {
    return this.translate.instant(key);
  }
}
