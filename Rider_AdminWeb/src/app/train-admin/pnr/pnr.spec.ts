import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CUSTOM_ELEMENTS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { SharedUiModule } from '../../shared/ui/shared-ui-module';
import { TrainAdminPnr } from './pnr';

describe('TrainAdminPnr', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      declarations: [TrainAdminPnr],
      imports: [ReactiveFormsModule, SharedUiModule, NoopAnimationsModule, TranslateModule.forRoot()],
      schemas: [CUSTOM_ELEMENTS_SCHEMA], // rou-page-header comes from SharedModule
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function create() {
    const fixture = TestBed.createComponent(TrainAdminPnr);
    fixture.detectChanges();
    return fixture;
  }

  it('does not call the API for an invalid PNR', () => {
    const fixture = create();
    fixture.componentInstance.form.setValue({ pnr: '123' });
    fixture.componentInstance.submit();
    http.expectNone(() => true);
    expect(fixture.componentInstance.loading).toBe(false);
  });

  it('shows the passengers of a successful lookup', () => {
    const fixture = create();
    fixture.componentInstance.form.setValue({ pnr: '1234567890' });
    fixture.componentInstance.submit();
    http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`).flush({
      success: true,
      responseObject: { pnrNumber: '1234567890', trainName: 'X', passengerList: [{ passengerSerialNumber: '1', currentStatus: 'CNF' }] },
    });
    fixture.detectChanges();
    expect(fixture.componentInstance.passengers.length).toBe(1);
    // rou-common-table is a custom element here (CUSTOM_ELEMENTS_SCHEMA), so assert it is rendered, not its rows.
    expect((fixture.nativeElement as HTMLElement).querySelector('rou-common-table')).not.toBeNull();
    expect(fixture.componentInstance.passengerColumns.length).toBe(5);
  });

  it('shows the not-permitted message on a 403', () => {
    const fixture = create();
    fixture.componentInstance.form.setValue({ pnr: '1234567890' });
    fixture.componentInstance.submit();
    http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`).flush({ message: 'Forbidden' }, { status: 403, statusText: 'Forbidden' });
    // Without loaded translations ngx-translate returns the key.
    expect(fixture.componentInstance.errorMessage).toBe('adminTrainPnr.errors.notPermitted');
    expect(fixture.componentInstance.result).toBeNull();
  });
  it('formats station and berth text', () => {
    const c = create().componentInstance;
    expect(c.station('Pune', 'PUN')).toBe('Pune (PUN)');
    expect(c.station('PUN', 'PUN')).toBe('PUN');
    expect(c.station('Pune', undefined)).toBe('Pune');
    expect(c.station(undefined, 'PUN')).toBe('PUN');
    expect(c.station(undefined, undefined)).toBe('');
    expect(c.berth('S1', '12', 'LB')).toBe('S1 / 12 / LB');
    expect(c.berth('S1', undefined, '')).toBe('S1');
  });

  it('renders passenger cells with fallbacks', () => {
    const c = create().componentInstance;
    const render = (key: string, p: object) => c.passengerColumns.find((col) => col.key === key)!.render!(p);
    const full = { passengerSerialNumber: '1', bookingStatus: 'CNF', currentStatus: 'RAC', bookingCoachId: 'S1', bookingBerthNo: '3', bookingBerthCode: 'LB', currentCoachId: 'S2', currentBerthNo: '4', currentBerthCode: 'UB' };
    expect(render('passengerSerialNumber', full)).toBe('1');
    expect(render('bookingStatus', full)).toBe('CNF');
    expect(render('currentStatus', full)).toBe('RAC');
    expect(render('bookingBerth', full)).toBe('S1 / 3 / LB');
    expect(render('currentBerth', full)).toBe('S2 / 4 / UB');
    expect(render('passengerSerialNumber', {})).toBe('');
    expect(render('bookingStatus', {})).toBe('');
    expect(render('currentStatus', {})).toBe('');
    expect(render('bookingBerth', {})).toBe('adminShared.fields.none');
    expect(render('currentBerth', {})).toBe('adminShared.fields.none');
  });

  it('treats an empty response as an empty result with no passengers', () => {
    const fixture = create();
    fixture.componentInstance.form.setValue({ pnr: '1234567890' });
    fixture.componentInstance.submit();
    http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`).flush({ success: true, responseObject: null });
    expect(fixture.componentInstance.result).toEqual({});
    expect(fixture.componentInstance.passengers).toEqual([]);
    expect(fixture.componentInstance.loading).toBe(false);
  });

  it('falls back to the generic message on an unmapped error', () => {
    const fixture = create();
    fixture.componentInstance.form.setValue({ pnr: '1234567890' });
    fixture.componentInstance.submit();
    http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`).flush({}, { status: 500, statusText: 'Server Error' });
    expect(fixture.componentInstance.errorMessage).not.toBe('');
    expect(fixture.componentInstance.loading).toBe(false);
  });

  it('drops an in-flight lookup when a new one starts and when destroyed', () => {
    const fixture = create();
    const c = fixture.componentInstance;
    c.form.setValue({ pnr: '1234567890' });
    c.submit();
    const first = http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`);
    c.submit();
    expect(first.cancelled).toBe(true);
    const second = http.expectOne(`${TRAIN_ADMIN_URL}/pnr/1234567890`);
    c.ngOnDestroy();
    expect(second.cancelled).toBe(true);
  });
});
