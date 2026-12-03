import { Component, ChangeDetectorRef, Inject, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { CreateItemRequest, Item, UpdateItemRequest } from '../../shared/models/models';
import {
  HAZMAT_CLASSES, HazmatClass, ITEM_TYPES, ItemType, TEMPERATURE_BANDS, TemperatureBand,
  TRACKING_MODES, TrackingMode,
} from '../../shared/models/enums';

export interface ItemFormDialogData {
  item?: Item;
}

@Component({
  selector: 'app-item-form-dialog',
  templateUrl: './item-form-dialog.html',
  styleUrls: ['./item-form-dialog.scss'],
  standalone: false,
})
export class ItemFormDialog implements OnInit {
  loading = false;
  form!: FormGroup;

  readonly itemTypes = ITEM_TYPES;
  readonly trackingModes = TRACKING_MODES;
  readonly hazmatClasses = HAZMAT_CLASSES;
  readonly temperatureBands = TEMPERATURE_BANDS;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    public dialogRef: MatDialogRef<ItemFormDialog>,
    @Inject(MAT_DIALOG_DATA) public data: ItemFormDialogData,
  ) {}

  get isEditMode(): boolean {
    return Boolean(this.data?.item);
  }

  get dialogTitle(): string {
    return this.isEditMode ? 'Edit Item' : 'New Item';
  }

  ngOnInit(): void {
    const item = this.data?.item;
    const perishable = item?.perishable ?? false;
    this.form = this.fb.group({
      sku: [{ value: item?.sku ?? '', disabled: this.isEditMode }, this.isEditMode ? [] : [Validators.required]],
      description: [item?.description ?? '', [Validators.required]],
      itemType: [{ value: (item?.itemType ?? 'STOCKED') as ItemType, disabled: this.isEditMode }, [Validators.required]],
      baseUom: [item?.baseUom ?? '', [Validators.required]],
      trackingMode: [(item?.trackingMode ?? 'NONE') as TrackingMode, [Validators.required]],
      perishable: [perishable],
      shelfLifeDays: [{ value: item?.shelfLifeDays ?? null, disabled: !perishable }],
      categoryId: [item?.categoryId ?? ''],
      hazmatClass: [(item?.hazmatClass ?? 'NONE') as HazmatClass, [Validators.required]],
      temperatureBand: [(item?.temperatureBand ?? 'AMBIENT') as TemperatureBand, [Validators.required]],
    });

    this.form.get('perishable')!.valueChanges.subscribe((checked: boolean) => {
      const shelfLifeCtrl = this.form.get('shelfLifeDays')!;
      if (checked) {
        shelfLifeCtrl.enable();
      } else {
        shelfLifeCtrl.setValue(null);
        shelfLifeCtrl.disable();
      }
    });
  }

  hasError(field: string, error: string): boolean {
    const ctrl = this.form.get(field);
    return !!(ctrl && ctrl.touched && ctrl.hasError(error));
  }

  cancel(): void {
    this.dialogRef.close(false);
  }

  submit(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;
    const v = this.form.getRawValue();
    const shelfLifeDays = v.perishable ? this.toNumberOrNull(v.shelfLifeDays) : null;

    if (this.isEditMode) {
      const payload: UpdateItemRequest = {
        description: v.description.trim(),
        baseUom: v.baseUom.trim(),
        trackingMode: v.trackingMode,
        perishable: v.perishable,
        shelfLifeDays,
        categoryId: v.categoryId?.trim() || null,
        hazmatClass: v.hazmatClass,
        temperatureBand: v.temperatureBand,
      };
      this.api.put<Item>(`/v1/items/${this.data.item!.id}`, payload).subscribe({
        next: () => {
          this.notify.success('Item updated');
          this.finishSubmit(true);
        },
        error: (err) => {
          this.notify.error(this.getErrorMessage(err, 'Failed to update item'));
          this.finishSubmit(false);
        },
      });
    } else {
      const payload: CreateItemRequest = {
        sku: v.sku.trim(),
        description: v.description.trim(),
        itemType: v.itemType,
        baseUom: v.baseUom.trim(),
        trackingMode: v.trackingMode,
        perishable: v.perishable,
        shelfLifeDays,
        categoryId: v.categoryId?.trim() || null,
        hazmatClass: v.hazmatClass,
        temperatureBand: v.temperatureBand,
      };
      this.api.post<Item>('/v1/items', payload).subscribe({
        next: () => {
          this.notify.success('Item created');
          this.finishSubmit(true);
        },
        error: (err) => {
          this.notify.error(this.getErrorMessage(err, 'Failed to create item'));
          this.finishSubmit(false);
        },
      });
    }
  }

  private toNumberOrNull(value: any): number | null {
    if (value === null || value === undefined || value === '') return null;
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }

  private finishSubmit(success: boolean): void {
    this.loading = false;
    this.cdr.detectChanges();
    if (success) {
      this.dialogRef.close(true);
    }
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.title || fallback;
  }
}
