import { TestBed } from '@angular/core/testing';
import { environment } from '../../environments/environment';
import { partial } from '../../testing/component-test.helpers';
import { Driver, DriverDetail } from './drivers.models';
import { DRIVER_NO_VALUE } from './drivers.constants';
import { DriversViewService } from './drivers-view.service';

describe('DriversViewService', () => {
  let view: DriversViewService;

  beforeEach(() => {
    view = TestBed.inject(DriversViewService);
  });

  it('picks the first available value for each display field', () => {
    expect(view.name(partial<Driver>({ name: 'N' }))).toBe('N');
    expect(view.name(partial<Driver>({ fullName: 'F', name: 'N' }))).toBe('F');
    expect(view.name(null)).toBe(DRIVER_NO_VALUE);
    expect(view.phone(partial<Driver>({ phone: '3' }))).toBe('3');
    expect(view.phone(partial<Driver>({ phone_number: '2', phone: '3' }))).toBe('2');
    expect(view.phone(partial<Driver>({ phoneNumber: '1', phone_number: '2' }))).toBe('1');
    expect(view.phone(undefined)).toBe(DRIVER_NO_VALUE);
    expect(view.vehicleType(partial<Driver>({ vehicle_type: 'sedan' }))).toBe('sedan');
    expect(view.vehicleType(partial<Driver>({ preferredVehicleType: 'suv', vehicle_type: 'sedan' }))).toBe('suv');
    expect(view.vehicleNumber(partial<Driver>({ currentVehicleId: 'v9' }))).toBe('v9');
    expect(view.vehicleNumber(partial<Driver>({ vehicle_number: 'KA01', currentVehicleId: 'v9' }))).toBe('KA01');
    expect(view.vehicleNumber(null)).toBe(DRIVER_NO_VALUE);
    expect(view.vendor(partial<Driver>({ vendorId: 'a' }))).toBe('a');
    expect(view.vendor(partial<Driver>({ vendor_id: 'b', vendorId: 'a' }))).toBe('b');
    expect(view.vendor(partial<Driver>({ vendorName: 'c', vendor_id: 'b' }))).toBe('c');
    expect(view.vendor(partial<Driver>({ vendor_name: 'd', vendorName: 'c' }))).toBe('d');
    expect(view.vendor(null)).toBe(DRIVER_NO_VALUE);
  });

  it('builds initials', () => {
    expect(view.initials(null)).toBe('?');
    expect(view.initials(partial<Driver>({ fullName: 'asha' }))).toBe('A');
    expect(view.initials(partial<Driver>({ fullName: ' asha  devi rao ' }))).toBe('AR');
  });

  it('maps status, background-check and document codes to keys and tones', () => {
    expect(view.statusKey('active')).toBeTruthy();
    expect(view.statusKey('nope')).toBeNull();
    expect(view.statusKey(undefined)).toBeNull();
    expect(view.formatStatus('UNDER_REVIEW')).toBe('under review');
    expect(view.formatStatus(undefined)).toBe(DRIVER_NO_VALUE);
    expect(view.tone('active')).toBeTruthy();
    expect(view.tone(null)).toBeTruthy();
    expect(view.bgvKey('cleared')).toBeTruthy();
    expect(view.bgvKey(undefined)).toBe(view.bgvKey('pending'));
    expect(view.bgvKey('zzz')).toBeNull();
    expect(view.bgvTone('CLEARED')).toBe('success');
    expect(view.bgvTone(undefined)).toBe('warning');
    expect(view.bgvKey('completed')).toBe('adminDrivers.bgv.completed');
    expect(view.bgvTone('completed')).toBe('success');
    expect(view.bgvKey('UNKNOWN')).toBe('adminDrivers.bgv.unknown');
    expect(view.bgvTone('unknown')).toBe('neutral');
    expect(view.bgvTone('pending')).toBe('warning');
    expect(view.docStatusKey(undefined)).toBe(view.docStatusKey('pending'));
    expect(view.docStatusKey('zzz')).toBeNull();
    expect(view.docTypeKey('zzz')).toBeNull();
    expect(view.docTypeKey(' Aadhaar-Card ')).toBe(view.docTypeKey('aadhaar_card'));
    expect(view.formatDocLabel('driving_licence')).toBe('driving licence');
  });

  it('formats dates with a fallback', () => {
    expect(view.formatDate(null)).toBe(DRIVER_NO_VALUE);
    expect(view.formatDate('2026-10-01T10:00:00Z')).not.toBe(DRIVER_NO_VALUE);
  });

  it('builds the profile, vehicle and stat rows from driver and detail', () => {
    const driver = partial<Driver>({ id: 'd1', fullName: 'Asha', phone: '90', email: 'a@x', city: 'BLR', status: 'ACTIVE', totalRides: 3, rating: 4.5, createdAt: '2026-10-01T10:00:00Z' });
    const detail = partial<DriverDetail>({ kyc_status: 'VERIFIED', vehicle_type: 'suv', vehicle_number: 'KA02' });
    const profile = view.profileItems(driver, detail);
    expect(profile.find((r) => r.labelKey?.endsWith('kycStatus'))?.value).toBe('VERIFIED');
    expect(profile.find((r) => r.labelKey?.endsWith('driverId'))?.value).toBe('d1');
    expect(view.profileItems(partial<Driver>({ status: 'ACTIVE', driver_id: 'x' }), null).find((r) => r.labelKey?.endsWith('kycStatus'))?.value).toBe('ACTIVE');
    const vehicle = view.vehicleItems(driver, detail);
    expect(vehicle[0].value).toBe('suv');
    expect(vehicle[1].value).toBe('KA02');
    expect(view.vehicleItems(partial<Driver>({ vehicle_type: 'x', vehicle_number: 'y' }), null).map((r) => r.value).slice(0, 2)).toEqual(['x', 'y']);
    expect(view.statItems(driver).map((r) => r.value).slice(0, 2)).toEqual([3, 4.5]);
    expect(view.statItems(null)[2].value).toBe(DRIVER_NO_VALUE);
  });

  it('normalizes drivers and flat or nested details', () => {
    const d = view.normalizeDriver(partial<Driver>({ vendorId: 'v', vendorName: 'V', status: 'active' }));
    expect(d).toMatchObject({ vendor_id: 'v', vendor_name: 'V', status: 'ACTIVE' });
    expect(view.normalizeDriver(partial<Driver>({})).status).toBe('');

    const nested = view.normalizeDriverDetail(partial<DriverDetail>({ driver: partial<Driver>({ status: 'active', documents: { rc: { uploaded: true } } as never }) }));
    expect(nested.driver?.status).toBe('ACTIVE');
    expect(Object.keys(nested.documents ?? {})).toEqual(['rc']);
    const nestedWithDocs = view.normalizeDriverDetail(partial<DriverDetail>({ driver: partial<Driver>({}), documents: { pan: { uploaded: true, url: 'https://x/y' } } as never }));
    expect(nestedWithDocs.documents?.['pan'].url).toBe('https://x/y');

    const flat = view.normalizeDriverDetail(partial<Driver>({ status: 'under_review', kyc_status: '', phone: '90', vehicle_type: 'sedan' }));
    expect(flat.kyc_status).toBe('UNDER_REVIEW');
    expect(flat.phone_number).toBe('90');
    expect(flat.vehicle_type).toBe('sedan');
    expect(flat.documents).toEqual({});
  });

  it('normalizes documents given as a list or a map, resolving urls', () => {
    const list = view.normalizeDocuments([
      { documentType: 'AADHAAR_FRONT', status: 'APPROVED', documentUrl: '/documents/a.png' },
      { doc_type: 'licence_book', url: 'documents/b.png', preview_url: 'https://p/b' },
      {},
    ]);
    expect(Object.keys(list)).toEqual(['aadhaar', 'licence', 'document']);
    expect(list['aadhaar'].url).toBe(`${environment.apiUrl}/documents/a.png`);
    expect(list['licence'].url).toBe(`${environment.apiUrl}/documents/b.png`);
    expect(list['licence'].preview_url).toBe('https://p/b');
    expect(list['document'].status).toBe('uploaded');

    const map = view.normalizeDocuments({ rc: { uploaded: true, url: 'blob:abc', preview_url: '', storage_url: undefined } });
    expect(map['rc'].url).toBe('blob:abc');
    expect(map['rc'].storage_url).toBe('');
    expect(view.normalizeDocuments(null)).toEqual({});
  });
});
