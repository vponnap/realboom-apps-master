import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouDocument, RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial, ROU_DOC_UPLOAD_TEST_PROVIDERS } from '../../../testing/component-test.helpers';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { VehicleDetail, VehicleDetailDialog } from './vehicle-detail-dialog';

const detail = (over: Partial<VehicleDetail> = {}): VehicleDetail =>
  partial<VehicleDetail>({ id: 'v1', vehicleNumber: 'KA01', vehicleType: 'AUTO', model: 'Z', vendorId: 'ven', status: 'ACTIVE', insuranceExpiry: '2030-01-01', ...over });

describe('VehicleDetailDialog', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const appDialog = { confirm: vi.fn() };
  const ref = { close: vi.fn() };
  let access: PrivilegeStub;
  let fixture: ComponentFixture<VehicleDetailDialog>;
  let c: VehicleDetailDialog;

  beforeEach(async () => {
    access = new PrivilegeStub(['ADMIN_VEHICLE_ACTIVATE', 'ADMIN_VEHICLE_DEACTIVATE']);
    api.get.mockReset().mockReturnValue(of(detail()));
    api.post.mockReset().mockReturnValue(of({}));
    notify.success.mockClear();
    notify.error.mockClear();
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    ref.close.mockClear();
    await TestBed.configureTestingModule({
      declarations: [VehicleDetailDialog],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: NotificationService, useValue: notify },
        { provide: AppDialogService, useValue: appDialog },
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: { vehicleId: 'v1' } },
        { provide: RouPrivilegeAccessService, useValue: access },
        ...ROU_DOC_UPLOAD_TEST_PROVIDERS,
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(VehicleDetailDialog);
    c = fixture.componentInstance;
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads and normalizes the vehicle', () => {
    fixture.detectChanges();
    expect(api.get).toHaveBeenCalledWith('/admin/vehicles/v1');
    expect(c.vehicle?.vehicle_number).toBe('KA01');
    expect(c.vehicle?.vehicle_type).toBe('AUTO');
    expect(c.vehicle?.vehicle_model).toBe('Z');
    expect(c.vehicle?.vendor_id).toBe('ven');
    expect(c.vehicle?.insurance_expiry).toBe('2030-01-01');
    expect(c.vehicle?.fitness_expiry).toBeNull();
    expect(c.loading).toBe(false);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('KA01');
  });

  it('keeps snake-case fields and defaults missing ones', () => {
    api.get.mockReturnValue(of(detail({ vehicleNumber: undefined, vehicle_number: 'SN', vehicleType: undefined, vehicle_type: 'BIKE', model: undefined, vehicle_model: 'VM', vendorId: undefined, vendor_id: 'VI', insuranceExpiry: undefined, insurance_expiry: 'I', fitness_expiry: 'F', permit_expiry: 'P' })));
    fixture.detectChanges();
    expect(c.vehicle).toMatchObject({ vehicle_number: 'SN', vehicle_type: 'BIKE', vehicle_model: 'VM', vendor_id: 'VI', insurance_expiry: 'I', fitness_expiry: 'F', permit_expiry: 'P' });
    api.get.mockReturnValue(of(partial<VehicleDetail>({ id: 'v1', status: 'x' })));
    c.loadVehicle();
    expect(c.vehicle).toMatchObject({ vehicle_number: '', vehicle_type: '', vehicle_model: '', vendor_id: '', insurance_expiry: null, permit_expiry: null });
  });

  it('toasts and closes when the vehicle cannot be loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    fixture.detectChanges();
    expect(notify.error).toHaveBeenCalledWith('fleet.vehicleDetail.messages.loadFailed');
    expect(ref.close).toHaveBeenCalled();
    expect(c.loading).toBe(false);
  });

  it('deactivates an active vehicle after confirmation and reloads', () => {
    fixture.detectChanges();
    appDialog.confirm.mockReturnValue(of(false));
    c.deactivateVehicle();
    expect(api.post).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    api.get.mockClear();
    c.deactivateVehicle();
    expect(api.post).toHaveBeenCalledWith('/admin/vehicles/v1/deactivate');
    expect(notify.success).toHaveBeenCalledWith('fleet.vehicleDetail.messages.deactivateSuccess');
    expect(api.get).toHaveBeenCalledTimes(1);
    expect(c.actionLoading).toBe(false);
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'no' } })));
    c.deactivateVehicle();
    expect(notify.error).toHaveBeenCalledWith('no');
    expect(c.actionLoading).toBe(false);
  });

  it('activates an inactive vehicle and reports failures', () => {
    api.get.mockReturnValue(of(detail({ status: 'suspended' })));
    fixture.detectChanges();
    c.activateVehicle();
    expect(api.post).toHaveBeenCalledWith('/admin/vehicles/v1/activate');
    expect(notify.success).toHaveBeenCalledWith('fleet.vehicleDetail.messages.activateSuccess');
    appDialog.confirm.mockReturnValue(of(false));
    api.post.mockClear();
    c.activateVehicle();
    expect(api.post).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    api.post.mockReturnValue(throwError(() => ({})));
    c.activateVehicle();
    expect(notify.error).toHaveBeenCalledWith('fleet.vehicleDetail.messages.activateFailed');
  });

  it('does nothing without a loaded vehicle', () => {
    c.activateVehicle();
    c.deactivateVehicle();
    expect(appDialog.confirm).not.toHaveBeenCalled();
    c.close();
    expect(ref.close).toHaveBeenCalled();
  });

  it('skips the call when the vehicle disappears while the dialog is open', () => {
    fixture.detectChanges();
    appDialog.confirm.mockImplementation(() => {
      c.vehicle = null;
      return of(true);
    });
    c.activateVehicle();
    c.vehicle = detail();
    c.deactivateVehicle();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('maps status badges, keys and inactivity', () => {
    expect(c.getStatusBadgeClass('ACTIVE')).toBe('badge-status badge-active');
    expect(c.getStatusBadgeClass('on_trip')).toBe('badge-status badge-on-trip');
    expect(c.getStatusBadgeClass('???')).toBe('badge-status badge-inactive');
    expect(c.statusKey('active')).toBe('fleet.status.active');
    expect(c.typeKey('AUTO')).toBe('fleet.vehicleTypes.auto');
    expect(c.isInactive('Suspended')).toBe(true);
    expect(c.isInactive('active')).toBe(false);
  });

  it('tracks DMS documents and expiry alerts', () => {
    fixture.detectChanges();
    expect(c.uploadedDocCount).toBe(0);
    c.onDmsDoc('INSURANCE', partial<RouDocument>({ id: 'd' }));
    expect(c.isDocUploaded('INSURANCE')).toBe(true);
    expect(c.uploadedDocCount).toBe(1);
    c.onDmsDoc('INSURANCE', null);
    expect(c.isDocUploaded('INSURANCE')).toBe(false);
    expect(c.getDocExpiry('RC_BOOK')).toBeNull();
    expect(c.getDocExpiry('NOPE')).toBeNull();
    expect(c.getDocExpiry('INSURANCE')).toBe('2030-01-01');
    expect(c.isExpiryAlert('RC_BOOK')).toBe(false);
    expect(c.isExpiryAlert('INSURANCE')).toBe(false);
    c.vehicle = detail({ insurance_expiry: new Date(Date.now() + 5 * 86400000).toISOString() });
    expect(c.isExpiryAlert('INSURANCE')).toBe(true);
    c.vehicle = null;
    expect(c.getDocExpiry('INSURANCE')).toBeNull();
  });

  it('shows activate or deactivate by status and privilege', () => {
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('button.btn-danger')).not.toBeNull();
    expect(el.querySelector('button.btn-success')).toBeNull();
    access.grant([]);
    redraw();
    expect(el.querySelector('button.btn-danger')).toBeNull();
    access.grant(['ADMIN_VEHICLE_ACTIVATE']);
    c.vehicle = detail({ status: 'inactive' });
    redraw();
    expect(el.querySelector('button.btn-success')).not.toBeNull();
    expect(el.querySelector('button.btn-danger')).toBeNull();
  });
});
