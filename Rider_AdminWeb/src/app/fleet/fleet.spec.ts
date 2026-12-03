import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { fleetStatusKey, fleetVehicleTypeKey } from './fleet.constants';
import { Fleet, Vehicle } from './fleet';
import { VehicleCreateDialog } from './vehicle-create-dialog/vehicle-create-dialog';
import { VehicleDetailDialog } from './vehicle-detail-dialog/vehicle-detail-dialog';

const ALL = ['ADMIN_VEHICLE_CREATE', 'ADMIN_VEHICLE_VERIFY', 'ADMIN_VEHICLE_UPDATE_LOCATION', 'ADMIN_VEHICLE_ACTIVATE', 'ADMIN_VEHICLE_DEACTIVATE'];

const veh = (id: string, over: Partial<Vehicle> = {}): Vehicle => ({ id, status: 'ACTIVE', ...over });

describe('fleet constants helpers', () => {
  it('maps known codes to keys and echoes unknown or empty ones', () => {
    expect(fleetStatusKey('ON_TRIP')).toBe('fleet.status.onTrip');
    expect(fleetStatusKey('weird')).toBe('weird');
    expect(fleetStatusKey(null)).toBe('');
    expect(fleetVehicleTypeKey('cab_economy')).toBe('fleet.vehicleTypes.cabEconomy');
    expect(fleetVehicleTypeKey('x')).toBe('x');
    expect(fleetVehicleTypeKey(undefined)).toBe('');
  });
});

describe('Fleet screen', () => {
  const api = { get: vi.fn(), post: vi.fn() };
  const appDialog = { confirm: vi.fn(), form: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
  const matDialog = { open: vi.fn() };
  let closed: Subject<unknown>;
  let access: PrivilegeStub;
  let fixture: ComponentFixture<Fleet>;
  let c: Fleet;

  const page = (content: Vehicle[], totalElements = content.length) => of({ content, totalElements });

  beforeEach(async () => {
    access = new PrivilegeStub(ALL);
    closed = new Subject<unknown>();
    api.get.mockReset().mockImplementation((url: string) =>
      url.endsWith('maintenance-alerts')
        ? of({ alerts: [{ vehicle_id: '1', vehicle_number: 'KA1', alert_type: 'INSURANCE', expiry_date: 'x', days_remaining: 3 }] })
        : page([
            veh('aaa-1', { vehicleNumber: 'KA01', vehicleType: 'bike', model: 'M1', vendorId: 'ven-9', insuranceExpiry: '2030-05-06T00:00:00Z', status: 'PENDING_VERIFICATION' }),
            veh('bbb-2', { status: 'on_trip' }),
            veh('ccc-3', { status: 'suspended', vehicle_number: 'KA03' }),
          ], 45),
    );
    api.post.mockReset().mockReturnValue(of({}));
    appDialog.confirm.mockReset().mockReturnValue(of(true));
    appDialog.form.mockReset().mockReturnValue(of({ lat: '17.5', lng: '78.5' }));
    notify.success.mockClear();
    notify.error.mockClear();
    notify.info.mockClear();
    matDialog.open.mockReset().mockImplementation(() => ({ afterClosed: () => closed.asObservable() }));
    await TestBed.configureTestingModule({
      declarations: [Fleet],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: appDialog },
        { provide: NotificationService, useValue: notify },
        { provide: MatDialog, useValue: matDialog },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Fleet);
    c = fixture.componentInstance;
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads vehicles and maintenance alerts, normalizing snake and camel fields', () => {
    fixture.detectChanges();
    expect(api.get).toHaveBeenCalledWith('/admin/vehicles', { page: 0, size: 20 });
    expect(api.get).toHaveBeenCalledWith('/admin/vehicles/maintenance-alerts', { days: 30 });
    const first = c.vehicles[0];
    expect(first.vehicle_number).toBe('KA01');
    expect(first.vehicle_type).toBe('bike');
    expect(first.vehicle_model).toBe('M1');
    expect(first.vendor_id).toBe('ven-9');
    expect(first.insurance_expiry).toBe('2030-05-06T00:00:00Z');
    expect(first.fitness_expiry).toBeNull();
    expect(c.total).toBe(45);
    expect(c.totalPages).toBe(3);
    expect(c.maintenanceAlerts).toHaveLength(1);
    expect(c.activeVehicleCount).toBe(0);
    expect(c.onTripCount).toBe(1);
    expect(c.suspendedVehicleCount).toBe(1);
    expect(c.statCards.map((s) => s.value)).toEqual([45, 0, 1, 1]);
    expect(c.lastUpdated).not.toBeNull();
  });

  it('tolerates empty payloads and failures', () => {
    api.get.mockImplementation((url: string) => (url.endsWith('alerts') ? of({}) : of({})));
    fixture.detectChanges();
    expect(c.vehicles).toEqual([]);
    expect(c.total).toBe(0);
    expect(c.maintenanceAlerts).toEqual([]);
    api.get.mockImplementation(() => throwError(() => new Error('x')));
    c.fetchVehicles();
    c.fetchMaintenanceAlerts();
    expect(c.hasError).toBe(true);
    expect(c.vehicles).toEqual([]);
    expect(notify.error).toHaveBeenCalledWith('fleet.messages.loadFailed');
    expect(c.maintenanceAlerts).toEqual([]);
    expect(c.loading).toBe(false);
  });

  it('builds table cells', () => {
    fixture.detectChanges();
    const cell = (key: string, v: Vehicle) => c.columns.find((x) => x.key === key)!.render!(v);
    const v = c.vehicles[0];
    expect(cell('vehicle_number', v)).toBe('KA01 · aaa');
    expect(cell('vehicle_number', veh('z-1'))).toBe('fleet.na · z');
    expect(cell('vehicle_type', v)).toContain('· M1');
    expect(cell('vehicle_type', veh('z'))).not.toContain('·');
    expect(cell('vendor_id', v)).toBe('ven');
    expect(cell('vendor_id', veh('z'))).toBe('fleet.na');
    expect(cell('insurance_expiry', v)).toMatch(/2030/);
    expect(cell('fitness_expiry', v)).toBe('fleet.na');
    expect(cell('status', v)).toBe('fleet.status.pendingVerification');
  });

  it('searches, filters and pages with status messages', () => {
    fixture.detectChanges();
    c.search = 'KA';
    c.onSearch();
    expect(api.get).toHaveBeenLastCalledWith('/admin/vehicles', { page: 0, size: 20, search: 'KA' });
    expect(notify.success).toHaveBeenCalledWith('fleet.messages.loaded');
    c.setStatusFilter('on_trip');
    expect(api.get).toHaveBeenLastCalledWith('/admin/vehicles', { page: 0, size: 20, search: 'KA', status: 'on_trip' });
    api.get.mockImplementation(() => page([]));
    c.setStatusFilter('');
    expect(notify.info).toHaveBeenCalled();
    c.onPage(1);
    const calls = api.get.mock.calls.length;
    c.onPage(0);
    expect(api.get.mock.calls.length).toBe(calls);
    c.onPage(2);
    expect(c.page).toBe(2);
    c.onPageSize(50);
    expect(c.limit).toBe(50);
    expect(c.page).toBe(1);
  });

  it('opens the create dialog and refreshes only after a creation', () => {
    fixture.detectChanges();
    c.createVehicle();
    expect(matDialog.open).toHaveBeenCalledWith(VehicleCreateDialog, expect.objectContaining({ width: '720px' }));
    api.get.mockClear();
    closed.next(false);
    expect(api.get).not.toHaveBeenCalled();
    closed.next(true);
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  it('opens the detail dialog for a vehicle', () => {
    fixture.detectChanges();
    c.openDetail(veh('v1'));
    expect(matDialog.open).toHaveBeenCalledWith(VehicleDetailDialog, expect.objectContaining({ data: { vehicleId: 'v1' } }));
  });

  it('verifies a vehicle after confirmation', () => {
    fixture.detectChanges();
    appDialog.confirm.mockReturnValue(of(false));
    c.verifyVehicle(veh('v1'));
    expect(api.post).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.verifyVehicle(veh('v1', { vehicleNumber: 'KA9' }));
    expect(api.post).toHaveBeenCalledWith('/admin/vehicles/v1/verify');
    expect(notify.success).toHaveBeenCalledWith('fleet.messages.verifySuccess');
    api.post.mockReturnValue(throwError(() => ({ error: { detail: 'bad doc' } })));
    c.verifyVehicle(veh('v1'));
    expect(notify.error).toHaveBeenCalledWith('bad doc');
    api.post.mockReturnValue(throwError(() => ({ error: { message: 'm' } })));
    c.verifyVehicle(veh('v1'));
    expect(notify.error).toHaveBeenLastCalledWith('m');
    api.post.mockReturnValue(throwError(() => ({ message: 'plain' })));
    c.verifyVehicle(veh('v1'));
    expect(notify.error).toHaveBeenLastCalledWith('plain');
    api.post.mockReturnValue(throwError(() => ({})));
    c.verifyVehicle(veh('v1'));
    expect(notify.error).toHaveBeenLastCalledWith('fleet.messages.verifyFailed');
  });

  it('updates a vehicle location from the form dialog', () => {
    fixture.detectChanges();
    appDialog.form.mockReturnValue(of(null));
    c.updateVehicleLocation(veh('v1'));
    expect(api.post).not.toHaveBeenCalled();
    appDialog.form.mockReturnValue(of({ lat: '17.5', lng: '78.5' }));
    c.updateVehicleLocation(veh('v1', { vehicle_number: 'KA1' }));
    expect(api.post).toHaveBeenCalledWith('/admin/vehicles/v1/update-location', { lat: 17.5, lng: 78.5 });
    expect(notify.success).toHaveBeenCalledWith('fleet.messages.locationUpdated');
    api.post.mockReturnValue(throwError(() => ({})));
    c.updateVehicleLocation(veh('v1'));
    expect(notify.error).toHaveBeenCalledWith('fleet.messages.locationFailed');
    const config = appDialog.form.mock.calls[0][0] as { fields: { key: string }[] };
    expect(config.fields.map((f) => f.key)).toEqual(['lat', 'lng']);
  });

  it('activates and deactivates with confirmation and error handling', () => {
    fixture.detectChanges();
    appDialog.confirm.mockReturnValue(of(false));
    c.activateVehicle(veh('v1'));
    c.deactivateVehicle(veh('v1'));
    expect(api.post).not.toHaveBeenCalled();
    appDialog.confirm.mockReturnValue(of(true));
    c.activateVehicle(veh('v1'));
    expect(api.post).toHaveBeenLastCalledWith('/admin/vehicles/v1/activate');
    expect(notify.success).toHaveBeenCalledWith('fleet.messages.activateSuccess');
    expect(c.actionVehicleId).toBeNull();
    c.deactivateVehicle(veh('v2'));
    expect(api.post).toHaveBeenLastCalledWith('/admin/vehicles/v2/deactivate');
    expect(notify.success).toHaveBeenCalledWith('fleet.messages.deactivateSuccess');
    api.post.mockReturnValue(throwError(() => ({})));
    c.activateVehicle(veh('v1'));
    expect(notify.error).toHaveBeenLastCalledWith('fleet.messages.activateFailed');
    c.deactivateVehicle(veh('v1'));
    expect(notify.error).toHaveBeenLastCalledWith('fleet.messages.deactivateFailed');
    expect(c.actionVehicleId).toBeNull();
  });

  it('classifies inactive vehicles and shortens ids', () => {
    expect(c.isInactive(veh('1', { status: 'Suspended' }))).toBe(true);
    expect(c.isInactive(veh('1', { status: 'inactive' }))).toBe(true);
    expect(c.isInactive(veh('1', { status: 'active' }))).toBe(false);
    expect(c.getIdShort('abc-def')).toBe('abc');
    expect(c.getVendorShort(null)).toBe('fleet.na');
    expect(c.statusKey('active')).toBe('fleet.status.active');
    expect(c.typeKey('AUTO')).toBe('fleet.vehicleTypes.auto');
  });

  it('shows each action only with its privilege', () => {
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const has = (icon: string) => el.querySelector(`.row-action-btn .${icon}`) !== null;
    expect(has('bi-patch-check')).toBe(true);
    expect(has('bi-geo-alt')).toBe(true);
    expect(has('bi-power')).toBe(true);
    expect(has('bi-plug-fill')).toBe(true);
    const create = () => el.querySelector('button.btn-primary .bi-plus-lg');
    expect(create()).not.toBeNull();
    access.grant([]);
    redraw();
    expect(has('bi-patch-check')).toBe(false);
    expect(has('bi-geo-alt')).toBe(false);
    expect(has('bi-power')).toBe(false);
    expect(has('bi-plug-fill')).toBe(false);
    expect(has('bi-eye')).toBe(true);
    expect(create()).toBeNull();
    access.grant(['ADMIN_VEHICLE_DEACTIVATE']);
    redraw();
    expect(has('bi-plug-fill')).toBe(true);
    expect(has('bi-power')).toBe(false);
  });
});
