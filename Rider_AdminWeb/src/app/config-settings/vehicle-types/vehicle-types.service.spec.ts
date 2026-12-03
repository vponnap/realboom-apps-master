import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CONFIG_VEHICLE_TYPES_URL } from '../../shared/constants/service-urls.constants';
import { CitySwitchView, CreateVehicleTypeRequest, VehicleTypeView } from './vehicle-types.models';
import { ConfigVehicleTypesService } from './vehicle-types.service';

const TYPE = { code: 'CAB_XL', name: 'Cab XL', active: false } as VehicleTypeView;

describe('ConfigVehicleTypesService', () => {
  let service: ConfigVehicleTypesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ConfigVehicleTypesService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the types as a plain array and sends the city and availableOnly only when set', async () => {
    const all = new Promise<VehicleTypeView[]>((resolve) => service.list().subscribe(resolve));
    const req = http.expectOne((r) => r.url === CONFIG_VEHICLE_TYPES_URL);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.has('cityCode')).toBe(false);
    expect(req.request.params.has('availableOnly')).toBe(false);
    req.flush({ success: true, responseObject: [TYPE] });
    expect(await all).toEqual([TYPE]);

    const inCity = new Promise<VehicleTypeView[]>((resolve) => service.list('BLR', true).subscribe(resolve));
    const req2 = http.expectOne((r) => r.url === CONFIG_VEHICLE_TYPES_URL);
    expect(req2.request.params.get('cityCode')).toBe('BLR');
    expect(req2.request.params.get('availableOnly')).toBe('true');
    req2.flush({ success: true, responseObject: [] });
    expect(await inCity).toEqual([]);
  });

  it('creates with an upper-case code, trimmed text and no empty icon', async () => {
    const request: CreateVehicleTypeRequest = {
      code: ' cab_xl ',
      name: '  Cab XL ',
      category: 'FOUR_WHEELER',
      passengerCapacity: 6,
      airConditioned: true,
      icon: '   ',
      sortOrder: 80,
      active: false,
    };
    const done = new Promise<VehicleTypeView>((resolve) => service.create(request).subscribe(resolve));
    const req = http.expectOne(CONFIG_VEHICLE_TYPES_URL);
    expect(req.request.method).toBe('POST');
    const sent = JSON.stringify(req.request.body);
    expect(sent).toContain('"code":"CAB_XL"');
    expect(sent).toContain('"name":"Cab XL"');
    expect(sent).toContain('"passengerCapacity":6');
    expect(sent).toContain('"icon":null');
    req.flush({ success: true, responseObject: TYPE });
    expect(await done).toEqual(TYPE);
  });

  it('patches, deactivates and activates by encoded code', async () => {
    const patched = new Promise<VehicleTypeView>((resolve) => service.update('CAB_XL', { passengerCapacity: 7 }).subscribe(resolve));
    const patch = http.expectOne(`${CONFIG_VEHICLE_TYPES_URL}/CAB_XL`);
    expect(patch.request.method).toBe('PATCH');
    expect(JSON.stringify(patch.request.body)).toContain('"passengerCapacity":7');
    patch.flush({ success: true, responseObject: TYPE });
    await patched;

    const off = new Promise<VehicleTypeView>((resolve) => service.deactivate('CAB_XL').subscribe(resolve));
    const deactivate = http.expectOne(`${CONFIG_VEHICLE_TYPES_URL}/CAB_XL/deactivate`);
    expect(deactivate.request.method).toBe('PATCH');
    deactivate.flush({ success: true, responseObject: TYPE });
    await off;

    const on = new Promise<VehicleTypeView>((resolve) => service.activate('CAB XL').subscribe(resolve));
    const activate = http.expectOne(`${CONFIG_VEHICLE_TYPES_URL}/CAB%20XL`);
    expect(activate.request.method).toBe('PATCH');
    expect(JSON.stringify(activate.request.body)).toContain('"active":true');
    activate.flush({ success: true, responseObject: TYPE });
    await on;
  });

  it('reads and sets the city switches', async () => {
    const sw: CitySwitchView = { cityCode: 'BLR', enabled: true, updatedBy: null, updatedAt: '2026-01-01T00:00:00Z' };
    const list = new Promise<CitySwitchView[]>((resolve) => service.citySwitches('CAB_XL').subscribe(resolve));
    const read = http.expectOne(`${CONFIG_VEHICLE_TYPES_URL}/CAB_XL/cities`);
    expect(read.request.method).toBe('GET');
    read.flush({ success: true, responseObject: [sw] });
    expect(await list).toEqual([sw]);

    const set = new Promise<CitySwitchView>((resolve) => service.setCitySwitch('CAB_XL', 'BLR', true).subscribe(resolve));
    const put = http.expectOne(`${CONFIG_VEHICLE_TYPES_URL}/CAB_XL/cities/BLR`);
    expect(put.request.method).toBe('PUT');
    expect(JSON.stringify(put.request.body)).toContain('"enabled":true');
    put.flush({ success: true, responseObject: sw });
    expect(await set).toEqual(sw);
  });
});
