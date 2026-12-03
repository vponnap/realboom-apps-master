import { Component, ChangeDetectorRef, HostListener, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { filter } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { RouDocument } from 'rou-shared-lib';
import { NotificationService } from '../../shared/services/notification-service';
import { fleetVehicleTypeKey } from '../fleet.constants';
import { STEP_META, VEHICLE_DOCS, VEHICLE_TYPE_OPTIONS } from './vehicle-create-dialog.constants';

@Component({
  selector: 'app-vehicle-create-dialog',
  templateUrl: './vehicle-create-dialog.html',
  styleUrls: ['./vehicle-create-dialog.scss'],
  standalone: false,
})
export class VehicleCreateDialog implements OnInit {
  step = 1;
  loading = false;
  vehicleId = '';

  form!: FormGroup;

  uploadedDocs: Record<string, { uploaded: boolean }> = {};

  /** Step-1 form value as first built -- drives the "Unsaved changes" pill / discard prompt.
   *  Once the vehicle is created (step 2+) everything is persisted, so nothing is "unsaved". */
  private formSnapshot = '';
  private confirmingClose = false;

  readonly stepMeta = STEP_META;
  readonly vehicleDocs = VEHICLE_DOCS;
  readonly vehicleTypes = VEHICLE_TYPE_OPTIONS;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private appDialog: AppDialogService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    public dialogRef: MatDialogRef<VehicleCreateDialog>,
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      vehicleNumber: ['', [Validators.required]],
      vehicleType: ['CAB_ECONOMY', [Validators.required]],
      model: ['', [Validators.required]],
      vendorId: [''],
      make: [''],
      year: [''],
      color: [''],
    });
    this.formSnapshot = JSON.stringify(this.form.getRawValue());

    // Route Esc / backdrop clicks through cancel() so they get the same discard prompt as the X button.
    this.dialogRef.disableClose = true;
    this.dialogRef.backdropClick().subscribe(() => this.cancel());
    this.dialogRef.keydownEvents()
      .pipe(filter((e) => e.key === 'Escape'))
      .subscribe(() => this.cancel());
  }

  get hasChanges(): boolean {
    return this.step === 1 && !!this.form && JSON.stringify(this.form.getRawValue()) !== this.formSnapshot;
  }

  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent): void {
    if (!this.hasChanges) return;
    event.preventDefault();
    event.returnValue = '';
  }

  get uploadedCount(): number {
    return Object.values(this.uploadedDocs).filter(d => d.uploaded).length;
  }

  get progress(): number {
    return Math.round((this.uploadedCount / VEHICLE_DOCS.length) * 100);
  }

  getStepClass(id: number): string {
    if (this.step > id) return 'step-complete';
    if (this.step === id) return 'step-active';
    return 'step-inactive';
  }

  getStepIcon(meta: { id: number; icon: string }): string {
    return this.step > meta.id ? 'bi-check-circle-fill' : meta.icon;
  }

  getStepLabelClass(id: number): string {
    if (this.step > id) return 'text-success';
    if (this.step === id) return 'text-primary-wizard';
    return 'text-muted';
  }

  isDocUploaded(key: string): boolean {
    return Boolean(this.uploadedDocs[key]?.uploaded);
  }

  hasError(field: string, error: string): boolean {
    const ctrl = this.form.get(field);
    return !!(ctrl && ctrl.touched && ctrl.hasError(error));
  }

  cancel(): void {
    if (!this.hasChanges) {
      this.dialogRef.close(this.vehicleId ? true : false);
      return;
    }
    if (this.confirmingClose) return;
    this.confirmingClose = true;
    this.appDialog.confirm({
      title: this.translate.instant('fleet.vehicleCreate.discardDialog.title'),
      message: this.translate.instant('fleet.vehicleCreate.discardDialog.message'),
      icon: 'bi-exclamation-triangle',
      variant: 'warning',
      confirmText: this.translate.instant('fleet.vehicleCreate.discardDialog.confirm'),
      cancelText: this.translate.instant('fleet.vehicleCreate.discardDialog.cancel'),
    }).subscribe((confirmed) => {
      this.confirmingClose = false;
      if (confirmed) this.dialogRef.close(false);
    });
  }

  submitDetails(): void {
    if (this.form.invalid || this.loading) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;
    const v = this.form.value;
    const payload = {
      vehicleNumber: v.vehicleNumber.trim().toUpperCase(),
      vehicleType: v.vehicleType,
      model: v.model.trim(),
      vendorId: v.vendorId?.trim() || null,
      make: v.make?.trim() || null,
      year: this.toYear(v.year),
      color: v.color?.trim() || null,
    };

    this.api.post<any>('/admin/vehicles', payload).subscribe({
      next: (vehicle) => {
        this.vehicleId = vehicle?.id ?? '';
        this.notify.success(this.translate.instant('fleet.vehicleCreate.messages.created'));
        this.step = 2;
        this.loading = false;
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.notify.error(this.getErrorMessage(err, this.translate.instant('fleet.vehicleCreate.messages.createFailed')));
        this.loading = false;
        this.cdr.detectChanges();
      },
    });
  }

  /** DMS category for a vehicle document (filed under the vehicle id by <rou-doc-upload>). */
  docCategory(docKey: string): string {
    return `vehicle-${docKey}`;
  }

  onDocChange(docKey: string, doc: RouDocument | null): void {
    const updated = { ...this.uploadedDocs };
    if (doc) updated[docKey] = { uploaded: true };
    else delete updated[docKey];
    this.uploadedDocs = updated;
    this.cdr.detectChanges();
  }

  onDocRejected(message: string): void {
    this.notify.error(message);
  }

  finishDocuments(): void {
    this.step = 3;
  }

  getDocLabel(key: string): string {
    const doc = VEHICLE_DOCS.find(d => d.key === key);
    return doc ? this.translate.instant(doc.labelKey) : key;
  }

  /** Translation key (or raw value for unknown codes) for a vehicle type. */
  typeKey(type: string | undefined): string {
    return fleetVehicleTypeKey(type);
  }

  private toYear(value: string | number | null | undefined): number {
    const parsed = Number(value);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
