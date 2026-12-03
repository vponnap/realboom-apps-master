import { ChangeDetectorRef, Component, Inject, OnInit } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { RouDocument } from 'rou-shared-lib';
import { NotificationService } from '../../shared/services/notification-service';
import { fleetStatusKey, fleetVehicleTypeKey } from '../fleet.constants';
import { VEHICLE_DOC_TYPES } from './vehicle-detail-dialog.constants';

export interface VehicleDocEntry {
  documentType: string;
  documentUrl?: string;
  expiryDate?: string | null;
  uploadedAt?: string | null;
}

export interface VehicleDetail {
  id: string;
  vehicleNumber?: string;
  vehicle_number?: string;
  vehicleType?: string;
  vehicle_type?: string;
  model?: string;
  vehicle_model?: string;
  vendorId?: string;
  vendor_id?: string;
  make?: string;
  year?: number;
  color?: string;
  status: string;
  city?: string;
  insuranceExpiry?: string | null;
  insurance_expiry?: string | null;
  fitnessExpiry?: string | null;
  fitness_expiry?: string | null;
  permitExpiry?: string | null;
  permit_expiry?: string | null;
  pollution_expiry?: string | null;
  last_maintenance?: string | null;
  driver_name: string | null;
  driver_phone: string | null;
  driver_id: string | null;
  created_at: string;
  updated_at: string;
  documents?: VehicleDocEntry[];
  alerts?: {
    insurance_expiring?: boolean;
    fitness_expiring?: boolean;
    permit_expiring?: boolean;
    pollution_expiring?: boolean;
  };
}

export interface VehicleDetailDialogData {
  vehicleId: string;
}

@Component({
  selector: 'app-vehicle-detail-dialog',
  templateUrl: './vehicle-detail-dialog.html',
  styleUrls: ['./vehicle-detail-dialog.scss'],
  standalone: false,
})
export class VehicleDetailDialog implements OnInit {
  vehicle: VehicleDetail | null = null;
  loading = false;
  actionLoading = false;

  readonly vehicleDocTypes = VEHICLE_DOC_TYPES;
  /** Documents found in Rider_DMS per doc type (filled by each card's <rou-doc-upload autoLoad>). */
  dmsDocs: Record<string, RouDocument | null> = {};

  constructor(
    public dialogRef: MatDialogRef<VehicleDetailDialog>,
    @Inject(MAT_DIALOG_DATA) public data: VehicleDetailDialogData,
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.loadVehicle();
  }

  loadVehicle(): void {
    this.loading = true;
    this.api.get<VehicleDetail>(`/admin/vehicles/${this.data.vehicleId}`).subscribe({
      next: (v) => {
        this.vehicle = this.normalizeVehicle(v);
        this.loading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.notify.error(this.translate.instant('fleet.vehicleDetail.messages.loadFailed'));
        this.loading = false;
        this.cdr.detectChanges();
        this.dialogRef.close();
      },
    });
  }

  activateVehicle(): void {
    if (!this.vehicle) return;
    this.appDialog.confirm({
      title: this.translate.instant('fleet.vehicleDetail.activateDialog.title'),
      message: this.translate.instant('fleet.vehicleDetail.activateDialog.message'),
      icon: 'bi-play-circle',
      confirmText: this.translate.instant('fleet.vehicleDetail.activateDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed || !this.vehicle) return;
      this.actionLoading = true;
      this.api.post<any>(`/admin/vehicles/${this.vehicle.id}/activate`).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('fleet.vehicleDetail.messages.activateSuccess'));
          this.actionLoading = false;
          this.cdr.detectChanges();
          this.loadVehicle();
        },
        error: (err) => {
          const msg = this.getErrorMessage(err, this.translate.instant('fleet.vehicleDetail.messages.activateFailed'));
          this.notify.error(msg);
          this.actionLoading = false;
          this.cdr.detectChanges();
        },
      });
    });
  }

  deactivateVehicle(): void {
    if (!this.vehicle) return;
    this.appDialog.confirm({
      title: this.translate.instant('fleet.vehicleDetail.deactivateDialog.title'),
      message: this.translate.instant('fleet.vehicleDetail.deactivateDialog.message', { number: this.vehicle.vehicle_number }),
      icon: 'bi-pause-circle',
      variant: 'warning',
      confirmText: this.translate.instant('fleet.vehicleDetail.deactivateDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed || !this.vehicle) return;
      this.actionLoading = true;
      this.api.post<any>(`/admin/vehicles/${this.vehicle.id}/deactivate`).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('fleet.vehicleDetail.messages.deactivateSuccess'));
          this.actionLoading = false;
          this.cdr.detectChanges();
          this.loadVehicle();
        },
        error: (err) => {
          const msg = this.getErrorMessage(err, this.translate.instant('fleet.vehicleDetail.messages.deactivateFailed'));
          this.notify.error(msg);
          this.actionLoading = false;
          this.cdr.detectChanges();
        },
      });
    });
  }

  close(): void {
    this.dialogRef.close();
  }

  getStatusBadgeClass(status: string): string {
    const map: Record<string, string> = {
      active: 'badge-status badge-active',
      available: 'badge-status badge-available',
      on_trip: 'badge-status badge-on-trip',
      maintenance: 'badge-status badge-maintenance',
      suspended: 'badge-status badge-suspended',
      inactive: 'badge-status badge-inactive',
    };
    return map[status?.toLowerCase()] || 'badge-status badge-inactive';
  }

  /** Translation key (or raw value for unknown codes) for a vehicle status badge. */
  statusKey(status: string): string {
    return fleetStatusKey(status);
  }

  /** Translation key (or raw value for unknown codes) for a vehicle type. */
  typeKey(type: string | undefined): string {
    return fleetVehicleTypeKey(type);
  }

  isInactive(status: string): boolean {
    const normalized = status?.toLowerCase();
    return normalized === 'suspended' || normalized === 'inactive';
  }

  get uploadedDocCount(): number {
    return this.vehicleDocTypes.filter((d) => !!this.dmsDocs[d.type]).length;
  }

  onDmsDoc(docType: string, doc: RouDocument | null): void {
    this.dmsDocs = { ...this.dmsDocs, [docType]: doc };
    this.cdr.detectChanges();
  }

  isDocUploaded(docType: string): boolean {
    return !!this.dmsDocs[docType];
  }

  getDocExpiry(docType: string): string | null {
    const field = this.vehicleDocTypes.find((d) => d.type === docType)?.expiryField;
    return field ? ((this.vehicle as any)?.[field] ?? null) : null;
  }

  isExpiryAlert(docType: string): boolean {
    const expiry = this.getDocExpiry(docType);
    if (!expiry) return false;
    const days = (new Date(expiry).getTime() - Date.now()) / 86400000;
    return days <= 30;
  }

  private normalizeVehicle(vehicle: VehicleDetail): VehicleDetail {
    return {
      ...vehicle,
      vehicle_number: vehicle.vehicle_number || vehicle.vehicleNumber || '',
      vehicle_type: vehicle.vehicle_type || vehicle.vehicleType || '',
      vehicle_model: vehicle.vehicle_model || vehicle.model || '',
      vendor_id: vehicle.vendor_id || vehicle.vendorId || '',
      insurance_expiry: vehicle.insurance_expiry || vehicle.insuranceExpiry || null,
      fitness_expiry: vehicle.fitness_expiry || vehicle.fitnessExpiry || null,
      permit_expiry: vehicle.permit_expiry || vehicle.permitExpiry || null,
    };
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
