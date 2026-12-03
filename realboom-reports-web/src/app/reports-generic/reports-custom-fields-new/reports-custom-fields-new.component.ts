import { Component, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { PostService } from '../../shared/service/post.service';
import { ActivatedRoute } from '@angular/router';
import { APIPath } from '../../shared/api-enum';
import { Location } from '@angular/common';
import { CollectionGroup, customeFieldConfig } from '../../shared/model';
import { ToastService } from '../../shared/service/toast.service';
import { TranslateService } from '@ngx-translate/core';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { CUSTOM_FIELD_TOAST_KEYS } from './reports-custom-fields-new.constants';

@Component({
  selector: 'app-reports-custom-fields-new',
  templateUrl: './reports-custom-fields-new.component.html',
  styleUrl: './reports-custom-fields-new.component.scss',
  standalone: false
})
export class ReportsCustomFieldsNewComponent implements OnInit {
  isLoading!: boolean;
  editIndex!: number;
  removable = true;
  selectable = true;
  ccEmail!: string;
  toEmail!: string;
  modelkey: string | null = null;
  isEditMode!: boolean;
  enableFields!: boolean;
  customfieldsConfig = new customeFieldConfig();
  duplicateEntrySourceCollections!: boolean;
  duplicateEntryFieldNames: boolean[] = [];
  index!: number;
  CollectionDataSourceColumns: string[] = ['column'];
  FieldssColumns: string[] = ['column1'];
  CollectionDataSource!: Array<any>;
  FieldsDataSource!: Array<any>;
  Fieldsmap = new Map<string, string>();
  MapFieldsDataSource = new Array<any>();
  sourceCollections!: Array<string>;
  fieldNames: any[] = [];
  productNames!: Array<any>;
  rows: any[] = [];
  filteredCollections: string[][] = [];
  filteredFieldNames: any = {};
  private readonly translate = inject(TranslateService);
  private t(key: string): string {
    return this.translate.instant(key);
  }
  /** The privilege the save buttons need: the update entry once a configuration exists, else the create entry. */
  get savePrivilege(): string {
    return this.modelkey ? REPORTS_PRIVILEGES.customFieldSave : REPORTS_PRIVILEGES.customFieldCreate;
  }
  constructor(private postService: PostService, public route: ActivatedRoute, private location: Location,
    private toaster: ToastService
  ) {
  }
  ngOnInit(): void {
    this.getProductNames();
    this.modelkey = this.route.snapshot.paramMap.get('id');
    this.isEditMode = !!this.modelkey;
    if (this.modelkey) {
      this.reportConfigInq(this.modelkey);
      this.enableFields = true;
    } else {
      this.getProductNames();
    }
  }
  onCancel() {
    this.location.back();
  }
  save(event: boolean) {
    // 1️ Build customFieldConfigData payload
    const customFieldConfigData = this.CollectionDataSource.map(
      (collection: any, index: number) => {
        const fields = (this.FieldsDataSource[index] || []).map((f: any) => ({
          fieldName: f.key,
          headerName: f.value,
          dataType: f.dataType,
          sensitive: !!f.sensitive,
          // filterable: !!f.filterable
        }));
        return {
          sourceCollection: collection.sourceCollection,
          active: collection.active ?? true,
          fields
        };
      }
    );
    // 2️ Final payload
    const payload: any = {
      productName: this.customfieldsConfig.productName,
      customFieldConfigData
    };
    if (this.modelkey) {
      payload.id = this.customfieldsConfig.id;
    }
    // 3 Decide endpoint
    const isUpdate = !!this.modelkey;
    const endpoint = isUpdate
      ? APIPath.REPORT_CUSTOMFIELDS_UPD
      : APIPath.REPORT_CUSTOMFIELDS_CRE;
    this.isLoading = true;
    // 4️ API call
    this.postService.doPost(endpoint, payload).subscribe(
      (res: any) => {
        this.isLoading = false;
        if (res.success) {
          this.customfieldsConfig.id = res.responseObject.id;
          this.modelkey = 'true';
          if (event) {
            this.location.back();
          }
          this.toaster.success(
            this.t(isUpdate ? CUSTOM_FIELD_TOAST_KEYS.updateSuccessful : CUSTOM_FIELD_TOAST_KEYS.savedSuccessfully),
            res.message.toString()
          );
        } else {
          this.toaster.error(this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed), res.message.toString());
        }
      },
      err => {
        this.isLoading = false;
        this.toaster.error(this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed), err.errorMessage.toString());
      }
    );
  }
  reportConfigInq(id: any) {
    this.isLoading = true;
    this.postService
      .doPostInq(APIPath.REPORT_CUSTOMFIELDS_INQ, id)
      .subscribe(
        (res: any) => {
          this.isLoading = false;
          if (res.success) {
            // 1️ Assign full config
            this.customfieldsConfig = res.responseObject;
            // 2️ Assign collections
            this.CollectionDataSource =
              this.customfieldsConfig.customFieldConfigData ?? [];
            // 3️ Build UI-friendly FieldsDataSource
            this.FieldsDataSource =
              this.buildFieldsDataSource(this.CollectionDataSource);
            // 4️ Load source collections for autocomplete
            // this.getsourceCollections(this.customfieldsConfig.productName);
            // 5️ Load field names for each collection
            // this.CollectionDataSource.forEach(
            //   (element: any, index: number) => {
            //     if (element?.sourceCollection) {
            //       this.getFieldNames(
            //         element.sourceCollection,
            //         this.customfieldsConfig.productName,
            //         index
            //       );
            //     }
            //   }
            // );
            // 6️ Grouped rows (if used elsewhere)
            this.rows = this.convertToGroupedRows(this.customfieldsConfig);
            this.toaster.success(this.t(CUSTOM_FIELD_TOAST_KEYS.retrieve), res.message?.toString());
          } else {
            this.toaster.error(this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed), res.message?.toString());
          }
        },
        err => {
          this.isLoading = false;
          this.toaster.error(this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed), err.errorMessage?.toString());
        }
      );
  }
  private buildFieldsDataSource(collections: any[]) {
    return collections.map(col =>
      (col.fields || []).map((f: any) => ({
        key: f.fieldName,
        value: f.headerName,
        dataType: f.dataType,
        sensitive: f.sensitive,
        // filterable: f.filterable,
        amountGroup: f.amountGroup,
        dateGroup: f.dateGroup
      }))
    );
  }
  private convertObjectToArray(data: any): any[] {
    return Object.keys(data).map(key => ({
      key, value: data[key]
    }));
  }
  Addcollection() {
    if (!this.CollectionDataSource) this.CollectionDataSource = [];
    if (!this.FieldsDataSource) this.FieldsDataSource = [];
    let collection = new Array<object>();
    const newFields = new Array<object>();
    this.CollectionDataSource.push(collection);
    this.CollectionDataSource.forEach((element, index) => {
      this.saveEdit(index);
      if (this.index == index) {
        if (!this.FieldsDataSource[index]) {
          this.FieldsDataSource[index] = [];
        }
        this.FieldsDataSource[index].push(newFields);
      }
    });
    this.index += 1;
    this.CollectionDataSource = [...this.CollectionDataSource];
  }

  AddFields(pindex: number) {
    this.editIndex = pindex;
    const newFields = new Array<object>();
    if (!this.FieldsDataSource[pindex]) {
      this.FieldsDataSource[pindex] = [];
    }
    this.FieldsDataSource[pindex].push(newFields);
    if (!this.duplicateEntryFieldNames[pindex]) {
      this.duplicateEntryFieldNames = [];
    }
    this.duplicateEntryFieldNames.push(false);
    this.FieldsDataSource[pindex] = [...this.FieldsDataSource[pindex]]
  }
  deleteFields(ip: number, removeindex: number) {
    for (let i = 0; i < this.FieldsDataSource[ip]?.length; i++) {
      if (removeindex == +i) {
        this.FieldsDataSource[ip]?.splice(removeindex, 1);
        this.duplicateEntryFieldNames.splice(removeindex, 1);
      }
    }
    this.FieldsDataSource[ip] = [...this.FieldsDataSource[ip]];
  }
  deletecollection(removeindex: number) {
    for (let i = 0; i < this.CollectionDataSource?.length; i++) {
      if (removeindex == +i) {
        this.CollectionDataSource?.splice(removeindex, 1);
      }
    }
    this.FieldsDataSource.splice(removeindex, 1);
    this.CollectionDataSource = [...this.CollectionDataSource];
    this.FieldsDataSource = [...this.FieldsDataSource];
  }
  checkDupSourceCollections() {
    this.duplicateEntrySourceCollections = false;
    for (let i = 0; i < this.CollectionDataSource?.length; i++) {
      const elementi = this.CollectionDataSource[i];
      for (let j = 0; j < this.CollectionDataSource.length; j++) {
        const elementJ = this.CollectionDataSource[j];
        if (i !== j) {
          if (elementi?.sourceCollection === elementJ?.sourceCollection
          ) {
            this.duplicateEntrySourceCollections = true;
            break;
          } else {
            this.duplicateEntrySourceCollections = false;
          }
        }
      }
      if (this.duplicateEntrySourceCollections) {
        return;
      }
    }
  }
  checkDupFieldNames(pindex: number) {
    this.duplicateEntryFieldNames[pindex] = false;
    for (let i = 0; i < this.FieldsDataSource[pindex]?.length; i++) {
      const elementi = this.FieldsDataSource[pindex][i];
      for (let j = 0; j < this.FieldsDataSource[pindex]?.length; j++) {
        const elementJ = this.FieldsDataSource[pindex][j];
        if (i !== j) {
          if (elementi?.key === elementJ?.key
          ) {
            this.duplicateEntryFieldNames[pindex] = true;
            break;
          } else {
            this.duplicateEntryFieldNames[pindex] = false;
          }
        }
      }
      if (this.duplicateEntryFieldNames[pindex]) {
        return;
      }
    }
  }
  strMapToObj(strMap: any) {
    if (!strMap) {
      return null;
    }
    const obj = Object.create(strMap);
    for (const [k, v] of strMap) {
      obj[k] = v;
    }
    return obj;
  }
  trackBy = (_index: number, item: any) => {
    return item.Id;
  }
  trackByReason = (_index: number, item: any) => {
    return item.Id;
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
              this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
              response?.message ?? this.t(CUSTOM_FIELD_TOAST_KEYS.productNamesFailed)
            );
            return;
          }
          this.productNames = response.responseObject;
          this.toaster.success(this.t(CUSTOM_FIELD_TOAST_KEYS.retrieve), response.message?.toString());
        },
        error: (err: any) => {
          this.isLoading = false;
          this.toaster.error(
            this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
            err?.errorMessage ?? this.t(CUSTOM_FIELD_TOAST_KEYS.unexpectedError)
          );
        }
      });
  }
  getsourceCollections(productName: string): void {
    if (!productName) {
      return;
    }
    this.isLoading = true;
    this.postService
      .doPostTestConnection(
        APIPath.MONGO_TESTCONNECTION,
        productName,
        '',
        'COLLECTIONS'
      )
      .subscribe({
        next: (response: any) => {
          this.isLoading = false;
          if (!response?.success || !response?.responseObject?.collections) {
            this.toaster.error(
              this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
              response?.message ?? this.t(CUSTOM_FIELD_TOAST_KEYS.collectionsFailed)
            );
            return;
          }
          this.sourceCollections = response.responseObject.collections;
          // Ensure at least one row exists
          if (!this.CollectionDataSource?.length) {
            this.Addcollection();
          }
          this.toaster.success(this.t(CUSTOM_FIELD_TOAST_KEYS.retrieve), response.message?.toString());
        },
        error: (err: any) => {
          this.isLoading = false;
          this.toaster.error(
            this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
            err?.errorMessage ?? this.t(CUSTOM_FIELD_TOAST_KEYS.unexpectedError)
          );
        }
      });
  }
  getFieldNames(
    sourceCollection: string,
    productName: string,
    index: number
  ): void {
    // Basic guards
    if (!sourceCollection || !productName) {
      return;
    }
    // Duplicate source collection check
    this.checkDupSourceCollections();
    if (this.duplicateEntrySourceCollections) {
      return;
    }
    // Safe initialization
    if (!this.fieldNames) {
      this.fieldNames = [];
    }
    if (!this.fieldNames[index]) {
      this.fieldNames[index] = [];
    }
    this.isLoading = true;
    this.postService
      .doPostTestConnection(
        APIPath.MONGO_TESTCONNECTION,
        productName,
        sourceCollection,
        'FIELDS'
      )
      .subscribe({
        next: (response: any) => {
          this.isLoading = false;
          if (!response?.success || !response?.responseObject?.fields) {
            this.toaster.error(
              this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
              response?.message ?? this.t(CUSTOM_FIELD_TOAST_KEYS.fieldsFailed)
            );
            return;
          }
          // Assign fields
          this.fieldNames[index] = response.responseObject.fields;
          this.enableFields = true;
          // Add first field row only if not present
          if (!this.FieldsDataSource[index]) {
            this.AddFields(index);
          }
          this.toaster.success(
            this.t(CUSTOM_FIELD_TOAST_KEYS.retrieve),
            response.message?.toString() ?? this.t(CUSTOM_FIELD_TOAST_KEYS.fieldsRetrieved)
          );
        },
        error: (err: any) => {
          this.isLoading = false;
          this.toaster.error(
            this.t(CUSTOM_FIELD_TOAST_KEYS.apiFailed),
            err?.errorMessage ?? this.t(CUSTOM_FIELD_TOAST_KEYS.unexpectedError)
          );
        }
      });
  }

  resetProduct() {
    this.customfieldsConfig.productName = '';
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
  startEdit(i: number) {
    this.editIndex = i;
  }
  saveEdit(i: number) {
    this.editIndex = i;
  }
  cancelEdit() {
    this.save(false);
  }
  cancel() {
    this.location.back();
  }
  filterCollections(value: string, index: number) {
    const filterValue = (value || '').toLowerCase();
    const selectedCollections = this.getSelectedCollections(index);
    this.filteredCollections[index] = this.sourceCollections.filter(option =>
      option.toLowerCase().includes(filterValue) &&
      !selectedCollections.includes(option)
    );
  }
  private getSelectedCollections(excludeIndex?: number): string[] {
    return this.CollectionDataSource
      .map((c, i) => i !== excludeIndex ? c.sourceCollection : null)
      .filter(Boolean);
  }
  filterFields(value: string, i: number, j: number) {
    const filterValue = (value || '').toLowerCase();
    const selectedFields = this.getSelectedFields(i, j);
    this.filteredFieldNames[i] = this.fieldNames[i].filter((option: any) =>
      option.toLowerCase().includes(filterValue) &&
      !selectedFields.includes(option)
    );
  }
  private getSelectedFields(i: number, excludeJ?: number): string[] {
    return this.FieldsDataSource[i]
      ?.map((f: any, j: number) => (j !== excludeJ ? f.key : null))
      .filter(Boolean) || [];
  }
  validateCollection(index: number, control: any) {
    const value = this.CollectionDataSource[index].sourceCollection;
    if (!value) return;
    const isValid = this.sourceCollections.includes(value);
    if (!isValid) {
      control.control.setErrors({ invalidCollection: true });
    } else {
      control.control.setErrors(null);
    }
  }
  validateFieldName(index: number, control: any) {
    const value = this.fieldNames[index] ? control.value : null;
    if (!value) return;
    const isValid = this.fieldNames[index].includes(value);
    if (!isValid) {
      control.control.setErrors({ invalidField: true });
    } else {
      control.control.setErrors(null);
    }
  }
  onSensitiveChange(field: any) {
    if (field.sensitive) {
      // field.filterable = false;
    }
  }
  onFilterChange(field: any) {
    if (field.filterable) {
      // field.sensitive = false;
    }
  }
}

// reports-custom-fields/
//  ├── reports-custom-fields-new.component.ts
//  ├── services/
//  │    ├── custom-fields-api.service.ts
//  │    ├── custom-fields-mapper.service.ts
//  │    └── custom-fields-validation.service.ts
