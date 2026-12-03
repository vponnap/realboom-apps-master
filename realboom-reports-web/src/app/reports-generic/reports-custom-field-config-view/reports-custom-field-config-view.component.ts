import { Component, Inject, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { ToastService } from '../../shared/service/toast.service';
import { CollectionGroup, customeFieldConfig } from '../../shared/model';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { CUSTOM_FIELD_FORM_ROUTE_PREFIX, CUSTOM_FIELD_TOAST_KEYS } from '../reports-custom-fields-new/reports-custom-fields-new.constants';

@Component({
  selector: 'app-reports-custom-field-config-view',
  templateUrl: './reports-custom-field-config-view.component.html',
  styleUrl: './reports-custom-field-config-view.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class ReportsCustomFieldConfigViewComponent implements OnInit {
  customfieldsConfig = new customeFieldConfig();
  rows: any[] = [];
  isLoading!: boolean;
  CollectionDataSource!: Array<any>;
  FieldsDataSource!: Array<any>;
  /** Privilege codes the dialog reads (the Edit button opens the form, which saves with the update entry). */
  readonly privileges = REPORTS_PRIVILEGES;
  private readonly translate = inject(TranslateService);
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: any, private postService: PostService, private router: Router,
    private dialogRef: RptDialogRef<ReportsCustomFieldConfigViewComponent>, private toaster: ToastService) {

  }
  ngOnInit(): void {
    if (this.dialogData) {
      let modelkey = this.dialogData.element.id;
      this.view(modelkey);
    }
  }
  view(modelkey: string) {
    this.isLoading = true;
    this.postService.doPostInq(APIPath.REPORT_CUSTOMFIELDS_INQ, modelkey).subscribe((res: any) => {
      this.isLoading = false;
      if (res.success) {
        this.customfieldsConfig = res.responseObject;
        this.CollectionDataSource =
          this.customfieldsConfig.customFieldConfigData ?? [];
        this.FieldsDataSource = this.buildFieldsDataSource(this.CollectionDataSource);
        // this.rows = this.convertToGroupedRows(res.responseObject);
        this.toaster.success(this.translate.instant(CUSTOM_FIELD_TOAST_KEYS.retrieve), res.message.toString());
      } else {
        this.toaster.error(this.translate.instant(CUSTOM_FIELD_TOAST_KEYS.apiFailed), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.translate.instant(CUSTOM_FIELD_TOAST_KEYS.apiFailed), err.errorMessage.toString());
    })
  }
  convertToGroupedRows(config: any): CollectionGroup[] {
    const result: CollectionGroup[] = [];
    if (!config || !config.customFieldConfigData) {
      return result;
    }
    config.customFieldConfigData.forEach((entry: any) => {
      const group: CollectionGroup = {
        collection: entry.sourceCollection,
        data: []
      };
      Object.entries(entry.fields).forEach(([key, value]) => {
        group.data.push({
          keyValue: key,
          displayValue: value as string
        });
      });
      result.push(group);
    });

    return result;
  }
  cancel() {
    this.dialogRef.close();
  }
  edit() {
    this.dialogRef.close();
    this.router.navigate([CUSTOM_FIELD_FORM_ROUTE_PREFIX + this.customfieldsConfig.id]);
  }
  private buildFieldsDataSource(collections: any[]) {
    return collections.map(col =>
      (col.fields || []).map((f: any) => ({
        key: f.fieldName,
        value: f.headerName,
        dataType: f.dataType,
        sensitive: f.sensitive,
        amountGroup: f.amountGroup,
        dateGroup: f.dateGroup
      }))
    );
  }
}
