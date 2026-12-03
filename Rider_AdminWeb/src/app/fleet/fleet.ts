import { ChangeDetectorRef, Component, LOCALE_ID, OnInit, inject } from '@angular/core';

import { MatDialog } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { VehicleCreateDialog } from './vehicle-create-dialog/vehicle-create-dialog';
import { VehicleDetailDialog } from './vehicle-detail-dialog/vehicle-detail-dialog';
import {
  FLEET_EXPIRY_DATE_FORMAT,
  FLEET_PAGE_SIZE_OPTIONS,
  FLEET_STAT_CARDS,
  FLEET_STATUS_FILTERS,
  FLEET_TABLE_COLUMNS,
  FleetStatField,
  FleetStatusFilter,
  fleetStatusKey,
  fleetVehicleTypeKey,
} from './fleet.constants';

export interface Vehicle {
  id: string;
  vehicleNumber?: string;
  vehicle_number?: string;
  vehicleType?: string;
  vehicle_type?: string;
  model?: string;
  vehicle_model?: string;
  vendorId?: string;
  vendor_id?: string;
  insuranceExpiry?: string | null;
  insurance_expiry?: string | null;
  fitnessExpiry?: string | null;
  fitness_expiry?: string | null;
  permitExpiry?: string | null;
  permit_expiry?: string | null;
  status: string;
  alerts?: {
    insurance_expiring?: boolean;
    fitness_expiring?: boolean;
  };
}

export interface MaintenanceAlert {
  vehicle_id: string;
  vehicle_number: string;
  alert_type: string;
  expiry_date: string;
  days_remaining: number;
}

interface VehiclesResponse {
  content: Vehicle[];
  totalElements: number;
}

interface AlertsResponse {
  alerts: MaintenanceAlert[];
}

@Component({
  selector: 'app-fleet',
  templateUrl: './fleet.html',
  styleUrls: ['./fleet.scss'],
  standalone: false,
})
export class Fleet implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  vehicles: Vehicle[] = [];
  total = 0;
  loading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  actionVehicleId: string | null = null;
  search = '';
  statusFilter = '';
  page = 1;
  limit = 20;
  maintenanceAlerts: MaintenanceAlert[] = [];

  readonly pageSizeOptions: number[] = [...FLEET_PAGE_SIZE_OPTIONS];
  columns: RouCommonTableColumn<Vehicle>[] = [];
  private readonly locale = inject(LOCALE_ID);

  get activeVehicleCount(): number {
    return this.vehicles.filter(v => v.status?.toLowerCase() === 'active').length;
  }
  get onTripCount(): number {
    return this.vehicles.filter(v => v.status?.toLowerCase() === 'on_trip').length;
  }
  get suspendedVehicleCount(): number {
    return this.vehicles.filter(v => ['suspended', 'inactive'].includes(v.status?.toLowerCase())).length;
  }

  /** Headline tiles: the overall fleet size from the server plus counts of the page on screen. */
  get statCards(): RouStatCardItem[] {
    const values: Record<FleetStatField, number> = {
      total: this.total,
      active: this.activeVehicleCount,
      onTrip: this.onTripCount,
      maintenance: this.maintenanceAlerts.length,
    };
    return FLEET_STAT_CARDS.map(card => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.field],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.total / this.limit));
  }

  readonly statusFilters: readonly FleetStatusFilter[] = FLEET_STATUS_FILTERS;

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.fetchVehicles();
    this.fetchMaintenanceAlerts();
  }

  /** Column headings and the plain-text cell renderers of the vehicle table. */
  private buildColumns(): RouCommonTableColumn<Vehicle>[] {
    const renderers: Record<string, (v: Vehicle) => string> = {
      vehicle_number: v => `${v.vehicle_number || this.translate.instant('fleet.na')} · ${this.getIdShort(v.id)}`,
      vehicle_type: v => {
        const typeKey = this.typeKey(v.vehicle_type);
        const type = this.translate.instant(typeKey || 'fleet.na');
        return v.vehicle_model ? `${type} · ${v.vehicle_model}` : type;
      },
      vendor_id: v => this.getVendorShort(v.vendor_id),
      insurance_expiry: v => this.formatExpiry(v.insurance_expiry),
      fitness_expiry: v => this.formatExpiry(v.fitness_expiry),
      status: v => this.translate.instant(this.statusKey(v.status)),
    };
    return FLEET_TABLE_COLUMNS.map(col => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  private formatExpiry(value: string | null | undefined): string {
    return value ? this.rouTimezone.formatDateTime(value, FLEET_EXPIRY_DATE_FORMAT, this.locale) : this.translate.instant('fleet.na');
  }

  fetchVehicles(showSnackbar = false): void {
    this.loading = true;
    const params: Record<string, any> = {
      page: this.page - 1,
      size: this.limit,
    };
    if (this.search) params['search'] = this.search;
    if (this.statusFilter) params['status'] = this.statusFilter;

    this.api.get<VehiclesResponse>('/admin/vehicles', params)
      .pipe(finalize(() => this.finishLoading()))
      .subscribe({
      next: (data) => {
        this.hasError = false;
        this.vehicles = (data.content || []).map((vehicle) => this.normalizeVehicle(vehicle));
        this.total = data.totalElements || 0;
        this.lastUpdated = new Date();
        if (showSnackbar) {
          this.showFleetLoadMessage();
        }
      },
      error: () => {
        this.hasError = true;
        this.notify.error(this.translate.instant('fleet.messages.loadFailed'));
        this.vehicles = [];
      },
    });
  }

  fetchMaintenanceAlerts(): void {
    this.api.get<AlertsResponse>('/admin/vehicles/maintenance-alerts', { days: 30 }).subscribe({
      next: (data) => {
        this.maintenanceAlerts = data.alerts || [];
        this.cdr.detectChanges();
      },
      error: () => {
        this.maintenanceAlerts = [];
        this.cdr.detectChanges();
      },
    });
  }

  createVehicle(): void {
    const dialogRef = this.dialog.open(VehicleCreateDialog, {
      width: '720px',
      maxWidth: '96vw',
      panelClass: 'vehicle-detail-panel',
      autoFocus: false,
    });

    dialogRef.afterClosed().subscribe((created) => {
      if (created) {
        this.fetchVehicles();
        this.fetchMaintenanceAlerts();
      }
    });
  }

  verifyVehicle(vehicle: Vehicle): void {
    this.appDialog.confirm({
      title: this.translate.instant('fleet.verifyDialog.title'),
      message: this.translate.instant('fleet.verifyDialog.message', { number: vehicle.vehicle_number || vehicle.vehicleNumber }),
      icon: 'bi-patch-check',
      confirmText: this.translate.instant('fleet.verifyDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.api.post<any>(`/admin/vehicles/${vehicle.id}/verify`).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('fleet.messages.verifySuccess'));
          this.fetchVehicles();
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, this.translate.instant('fleet.messages.verifyFailed'))),
      });
    });
  }

  updateVehicleLocation(vehicle: Vehicle): void {
    this.appDialog.form({
      title: this.translate.instant('fleet.locationDialog.title'),
      message: this.translate.instant('fleet.locationDialog.message', {
        number: vehicle.vehicle_number || vehicle.vehicleNumber || this.translate.instant('fleet.locationDialog.thisVehicle'),
      }),
      icon: 'bi-geo-alt',
      confirmText: this.translate.instant('fleet.locationDialog.confirm'),
      fields: [
        { key: 'lat', label: this.translate.instant('fleet.locationDialog.latLabel'), type: 'number', required: true, placeholder: '17.3850', helperText: this.translate.instant('fleet.locationDialog.latHelper'), min: -90, max: 90 },
        { key: 'lng', label: this.translate.instant('fleet.locationDialog.lngLabel'), type: 'number', required: true, placeholder: '78.4867', helperText: this.translate.instant('fleet.locationDialog.lngHelper'), min: -180, max: 180 },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.api.post<any>(`/admin/vehicles/${vehicle.id}/update-location`, {
        lat: parseFloat(result['lat']),
        lng: parseFloat(result['lng']),
      }).subscribe({
        next: () => this.notify.success(this.translate.instant('fleet.messages.locationUpdated')),
        error: (err) => this.notify.error(this.getErrorMessage(err, this.translate.instant('fleet.messages.locationFailed'))),
      });
    });
  }

  onSearch(): void {
    this.page = 1;
    this.fetchVehicles(true);
  }

  setStatusFilter(value: string): void {
    this.statusFilter = value;
    this.page = 1;
    this.fetchVehicles(true);
  }

  /** Footer page change (1-based). */
  onPage(page: number): void {
    if (page === this.page || page < 1) return;
    this.page = page;
    this.fetchVehicles(true);
  }

  onPageSize(size: number): void {
    this.limit = size;
    this.page = 1;
    this.fetchVehicles(true);
  }

  openDetail(vehicle: Vehicle): void {
    this.dialog.open(VehicleDetailDialog, {
      width: '640px',
      data: { vehicleId: vehicle.id },
      panelClass: 'vehicle-detail-panel',
    });
  }

  activateVehicle(vehicle: Vehicle): void {
    this.appDialog.confirm({
      title: this.translate.instant('fleet.activateDialog.title'),
      message: this.translate.instant('fleet.activateDialog.message', { number: vehicle.vehicle_number || vehicle.vehicleNumber }),
      icon: 'bi-play-circle',
      confirmText: this.translate.instant('fleet.activateDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.actionVehicleId = vehicle.id;
      this.api.post<any>(`/admin/vehicles/${vehicle.id}/activate`).pipe(finalize(() => this.finishAction())).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('fleet.messages.activateSuccess'));
          this.fetchVehicles();
        },
        error: (err) => {
          const msg = this.getErrorMessage(err, this.translate.instant('fleet.messages.activateFailed'));
          this.notify.error(msg);
        },
      });
    });
  }

  deactivateVehicle(vehicle: Vehicle): void {
    this.appDialog.confirm({
      title: this.translate.instant('fleet.deactivateDialog.title'),
      message: this.translate.instant('fleet.deactivateDialog.message', { number: vehicle.vehicle_number || vehicle.vehicleNumber }),
      icon: 'bi-pause-circle',
      variant: 'warning',
      confirmText: this.translate.instant('fleet.deactivateDialog.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.actionVehicleId = vehicle.id;
      this.api.post<any>(`/admin/vehicles/${vehicle.id}/deactivate`).pipe(finalize(() => this.finishAction())).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('fleet.messages.deactivateSuccess'));
          this.fetchVehicles();
        },
        error: (err) => {
          const msg = this.getErrorMessage(err, this.translate.instant('fleet.messages.deactivateFailed'));
          this.notify.error(msg);
        },
      });
    });
  }

  /** Translation key (or raw value for unknown codes) for a vehicle status badge. */
  statusKey(status: string): string {
    return fleetStatusKey(status);
  }

  /** Translation key (or raw value for unknown codes) for a vehicle type. */
  typeKey(type: string | undefined): string {
    return fleetVehicleTypeKey(type);
  }

  isInactive(vehicle: Vehicle): boolean {
    const status = vehicle.status?.toLowerCase();
    return status === 'suspended' || status === 'inactive';
  }

  getVendorShort(vendorId: string | null | undefined): string {
    if (!vendorId) return this.translate.instant('fleet.na');
    return vendorId.split('-')[0];
  }

  getIdShort(id: string): string {
    return id.split('-')[0];
  }

  private normalizeVehicle(vehicle: Vehicle): Vehicle {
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

  private showFleetLoadMessage(): void {
    const filter = this.statusFilters.find((f) => f.value === this.statusFilter);
    const label = (filter ? this.translate.instant(filter.labelKey) : this.translate.instant('fleet.pageHeader.kicker')).toLowerCase();
    if (this.vehicles.length === 0) {
      this.notify.info(this.translate.instant('fleet.messages.noneFound', { label }));
      return;
    }
    this.notify.success(this.translate.instant('fleet.messages.loaded', { count: this.vehicles.length, label }));
  }

  private finishLoading(): void {
    this.loading = false;
    this.cdr.detectChanges();
  }

  private finishAction(): void {
    this.actionVehicleId = null;
    this.cdr.detectChanges();
  }
}
