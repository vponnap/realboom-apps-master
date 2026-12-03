import { CommonModule } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { environment } from '../../environments/environment';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { StationQueueComponent } from './station-queue.component';

const ALL = ['BOOKINGS_STATION_CREATE', 'BOOKINGS_STATION_QUEUE_LEAVE', 'BOOKINGS_STATION_UPDATE', 'BOOKINGS_STATION_DELETE'];
const BASE = environment.bookingApiUrl.replace(/\/booking\/?$/, '');

const minsAgo = (m: number) => new Date(Date.now() - m * 60000).toISOString();

describe('StationQueueComponent', () => {
  let access: PrivilegeStub;
  let fixture: ComponentFixture<StationQueueComponent>;
  let c: StationQueueComponent;
  let http: HttpTestingController;

  const stationsPayload = () => [
    {
      stationCode: 'AAA', stationName: 'Alpha', stationLat: 1, stationLng: 2,
      entries: [
        { driverId: 'd1', vehicleType: 'auto', joinedAt: minsAgo(0) },
        { driverId: 'd2', vehicleType: '', joinedAt: minsAgo(30) },
      ],
    },
    { stationCode: 'BBB', stationName: 'Beta', stationLat: 3, stationLng: 4 },
  ];

  const flush = (payload: object | null = stationsPayload()) => {
    http.expectOne(`${BASE}/station/list`).flush(payload);
  };

  beforeEach(async () => {
    access = new PrivilegeStub(ALL);
    await TestBed.configureTestingModule({
      declarations: [StationQueueComponent],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: RouPrivilegeAccessService, useValue: access }],
    }).compileComponents();
    fixture = TestBed.createComponent(StationQueueComponent);
    c = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  const redraw = () => {
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  };

  it('loads stations on init, normalizing missing entries, and builds columns and stat cards', () => {
    fixture.detectChanges();
    expect(c.loading).toBe(true);
    flush();
    expect(c.loading).toBe(false);
    expect(c.stations).toHaveLength(2);
    expect(c.stations[1].entries).toEqual([]);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.totalDrivers).toBe(2);
    expect(c.activeQueues).toBe(1);
    expect(c.statCards.map((s) => s.value)).toEqual([2, '1 / 2', 2, 3]);
    expect(c.columns.map((x) => x.key)).toEqual(['stationName', 'position', 'driverId', 'vehicleType', 'joinedAt']);
  });

  it('accepts several response shapes and ignores non-arrays', () => {
    const one = [{ stationCode: 'X', stationName: 'X', stationLat: 0, stationLng: 0, entries: [] }];
    const shapes: object[] = [one, { data: one }, { stations: one }, { object: { stations: one } }, { object: one }];
    for (const s of shapes) {
      c.loadStations();
      flush(s);
      expect(c.stations).toHaveLength(1);
    }
    c.loadStations();
    flush({ object: 'nope' });
    expect(c.stations).toEqual([]);
    c.loadStations();
    flush(null);
    expect(c.stations).toEqual([]);
  });

  it('reports load errors with the best available message', () => {
    c.loadStations();
    http.expectOne(`${BASE}/station/list`).flush({ message: 'boom' }, { status: 500, statusText: 'x' });
    expect(c.error).toBe('boom');
    c.refreshQueue();
    http.expectOne(`${BASE}/station/list`).error(new ProgressEvent('error'));
    expect(c.error).toBeTruthy();
    expect(c.loading).toBe(false);
  });

  it('renders cells for rows, including the empty placeholder row', () => {
    fixture.detectChanges();
    flush();
    const cell = (key: string, i: number) => c.columns.find((x) => x.key === key)!.render!(c.flatEntries[i]);
    expect(cell('stationName', 0)).toBe('Alpha · AAA');
    expect(cell('position', 0)).toBe('1 · stationQueue.next');
    expect(cell('position', 1)).toBe('2');
    expect(cell('position', 2)).toBe('—');
    expect(cell('driverId', 0)).toBe('d1');
    expect(cell('driverId', 2)).toBe('stationQueue.emptyQueue');
    expect(cell('vehicleType', 0)).toBe('auto');
    expect(cell('vehicleType', 1)).toBe('—');
    expect(cell('joinedAt', 0)).toBe('stationQueue.justNow');
    expect(cell('joinedAt', 2)).toBe('—');
  });

  it('filters by search text and queue state, and builds placeholder rows', () => {
    fixture.detectChanges();
    flush();
    expect(c.flatEntries).toHaveLength(3);
    c.searchQuery = '  beta ';
    expect(c.flatEntries.map((e) => e.stationCode)).toEqual(['BBB']);
    expect(c.emptyMessage).toBe('stationQueue.emptyState.noResults');
    c.searchQuery = 'aaa';
    expect(c.flatEntries).toHaveLength(2);
    c.searchQuery = '';
    expect(c.emptyMessage).toBe('stationQueue.emptyState.hint');
    c.setQueueFilter('active');
    expect(c.flatEntries.map((e) => e.stationCode)).toEqual(['AAA', 'AAA']);
    c.setQueueFilter('empty');
    expect(c.flatEntries).toHaveLength(1);
    expect(c.flatEntries[0].position).toBe(0);
    expect(c.page).toBe(1);
  });

  it('paginates', () => {
    fixture.detectChanges();
    flush();
    c.onPageSize(2);
    expect(c.totalPages).toBe(2);
    expect(c.paginatedEntries).toHaveLength(2);
    c.onPage(2);
    expect(c.page).toBe(2);
    expect(c.paginatedEntries).toHaveLength(1);
    c.onPage(3);
    c.onPage(0);
    expect(c.page).toBe(2);
    c.onSearchChange();
    expect(c.page).toBe(1);
  });

  it('formats wait times', () => {
    expect(c.getWaitTime('')).toBe('—');
    expect(c.getWaitTime(minsAgo(0))).toBe('stationQueue.justNow');
    expect(c.getWaitTime(minsAgo(5))).toBe('stationQueue.minsAgo');
    expect(c.getWaitTime(minsAgo(65))).toBe('stationQueue.hoursMinsAgo');
    expect(c.getWaitTime(minsAgo(120))).toBe('stationQueue.hoursAgo');
  });

  it('escapes html', () => {
    expect(c.escapeHtml('<a href="x">&\'</a>')).toBe('&lt;a href=&quot;x&quot;&gt;&amp;&#39;&lt;/a&gt;');
    expect(c.escapeHtml(null as unknown as string)).toBe('');
  });

  it('removes a driver and reloads, or reports the failure', () => {
    fixture.detectChanges();
    flush();
    c.removeDriver('AAA', 'd1');
    expect(c.removingDriverId).toBe('d1');
    const req = http.expectOne((r) => r.url === `${BASE}/station/AAA/queue/leave`);
    expect(req.request.method).toBe('DELETE');
    expect(req.request.params.get('driverId')).toBe('d1');
    req.flush({});
    expect(c.removingDriverId).toBeNull();
    flush();
    c.removeDriver('AAA', 'd2');
    http.expectOne((r) => r.url.includes('/queue/leave')).flush({ message: 'nope' }, { status: 500, statusText: 'x' });
    expect(c.error).toBe('nope');
    expect(c.removingDriverId).toBeNull();
  });

  it('clears a station queue after confirmation', () => {
    vi.useFakeTimers();
    fixture.detectChanges();
    flush();
    c.requestClearStation(c.stations[1]);
    expect(c.confirmClearStation).toBeNull();
    c.requestClearStation(c.stations[0]);
    expect(c.confirmClearStation).toBe(c.stations[0]);
    c.cancelClear();
    expect(c.confirmClearStation).toBeNull();
    c.confirmClear();
    http.expectNone((r) => r.url.includes('/queue/leave'));
    c.requestClearStation(c.stations[0]);
    c.confirmClear();
    const reqs = http.match((r) => r.url === `${BASE}/station/AAA/queue/leave`);
    expect(reqs.map((r) => r.request.params.get('driverId'))).toEqual(['d1', 'd2']);
    reqs.forEach((r) => r.flush({}));
    vi.advanceTimersByTime(700);
    flush();
    expect(c.confirmClearStation).toBeNull();
  });

  it('opens, validates and submits the create dialog', () => {
    fixture.detectChanges();
    flush();
    c.openCreateDialog();
    expect(c.showStationDialog).toBe(true);
    expect(c.editingStation).toBeNull();
    c.submitStation();
    expect(c.stationError).toBe('stationQueue.stationModal.errors.required');
    c.stationForm = { stationCode: 'ccc', stationName: ' Gamma ', stationLat: null, stationLng: 5 };
    c.submitStation();
    expect(c.stationError).toBe('stationQueue.stationModal.errors.latLngRequired');
    c.stationForm.stationLat = 9;
    c.submitStation();
    expect(c.stationSubmitting).toBe(true);
    const req = http.expectOne(`${BASE}/station`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ stationCode: 'CCC', stationName: 'Gamma', stationLat: 9, stationLng: 5 });
    req.flush({});
    expect(c.showStationDialog).toBe(false);
    expect(c.stationSubmitting).toBe(false);
    flush();
  });

  it('edits a station with PUT and surfaces save errors', () => {
    fixture.detectChanges();
    flush();
    c.openEditDialog(c.stations[0]);
    expect(c.editingStation).toBe(c.stations[0]);
    expect(c.stationForm.stationName).toBe('Alpha');
    c.submitStation();
    const req = http.expectOne(`${BASE}/station/AAA`);
    expect(req.request.method).toBe('PUT');
    req.flush({ errorMsg: 'dup' }, { status: 400, statusText: 'x' });
    expect(c.stationError).toBe('dup');
    expect(c.showStationDialog).toBe(true);
    c.submitStation();
    http.expectOne(`${BASE}/station/AAA`).flush({ message: 'm' }, { status: 400, statusText: 'x' });
    expect(c.stationError).toBe('m');
    c.submitStation();
    http.expectOne(`${BASE}/station/AAA`).flush({}, { status: 400, statusText: 'x' });
    expect(c.stationError).toBe('stationQueue.stationModal.errors.saveFailed');
    c.closeStationDialog();
    expect(c.showStationDialog).toBe(false);
    expect(c.editingStation).toBeNull();
    c.openEditDialog({ stationCode: 'Z', stationName: 'Z' } as never);
    expect(c.stationForm.stationLat).toBeNull();
  });

  it('deactivates a station only when confirmed', () => {
    fixture.detectChanges();
    flush();
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    c.deactivateStation(c.stations[0]);
    http.expectNone(`${BASE}/station/AAA`);
    confirmSpy.mockReturnValue(true);
    c.deactivateStation(c.stations[0]);
    const req = http.expectOne(`${BASE}/station/AAA`);
    expect(req.request.method).toBe('DELETE');
    req.flush({});
    flush();
    c.deactivateStation(c.stations[0]);
    http.expectOne(`${BASE}/station/AAA`).flush({ message: 'x' }, { status: 500, statusText: 'x' });
    expect(c.error).toBe('x');
    c.deactivateStation(c.stations[0]);
    http.expectOne(`${BASE}/station/AAA`).flush(null, { status: 500, statusText: 'x' });
    expect(c.error).toBe('stationQueue.messages.deactivateFailed');
  });

  it('shows row actions only with their privileges', () => {
    fixture.detectChanges();
    flush();
    redraw();
    const el: HTMLElement = fixture.nativeElement;
    const count = (sel: string) => el.querySelectorAll(sel).length;
    const withAll = count('button');
    access.grant([]);
    redraw();
    expect(count('button')).toBeLessThan(withAll);
    const none = count('button');
    access.grant(['BOOKINGS_STATION_UPDATE']);
    redraw();
    expect(count('button')).toBeGreaterThanOrEqual(none);
    expect(count('button')).toBeLessThan(withAll);
  });
});
