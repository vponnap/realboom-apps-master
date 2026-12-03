import { CommonModule } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule, RouTimezoneService } from 'rou-shared-lib';
import { PrivilegeStub } from '../../testing/component-test.helpers';
import { environment } from '../../environments/environment';
import { ScheduledCabsComponent } from './scheduled-cabs.component';

const URL = `${environment.apiUrl}/admin/rides`;
const DAY = 24 * 3600 * 1000;

function cab(id: string, offsetMs: number, over: Record<string, unknown> = {}) {
  return {
    id,
    userId: `user-${id}-abcdefghijklmnop`,
    pnrNumber: `PNR${id}`,
    trainNumber: `T${id}`,
    arrivalStation: `Station ${id}`,
    dropLocation: `Drop ${id}`,
    vehicleType: 'SEDAN',
    paymentMethod: 'CASH',
    scheduledAt: new Date(Date.now() + offsetMs).toISOString(),
    createdAt: new Date(Date.now() - DAY).toISOString(),
    status: 'SCHEDULED',
    user: { id: `u${id}`, name: `Cust ${id}`, phone: `99${id}`, email: 'a@b.c' },
    ...over,
  };
}

describe('ScheduledCabsComponent', () => {
  let access: PrivilegeStub;
  let http: HttpTestingController;
  let fixture: ComponentFixture<ScheduledCabsComponent>;
  let c: ScheduledCabsComponent;

  beforeEach(async () => {
    access = new PrivilegeStub(['ADMIN_RIDE_CANCEL']);
    await TestBed.configureTestingModule({
      declarations: [ScheduledCabsComponent],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot(), RouSharedLibModule],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ScheduledCabsComponent);
    c = fixture.componentInstance;
  });

  afterEach(() => http.verify());

  function start(rides: unknown[] = [cab('1', DAY), cab('2', -DAY), cab('3', 60_000)], envelope = false): void {
    fixture.detectChanges();
    const req = http.expectOne((r) => r.url === URL);
    expect(req.request.params.get('status')).toBe('SCHEDULED');
    expect(req.request.params.get('size')).toBe('1000');
    req.flush(envelope ? { data: { content: rides } } : { content: rides });
  }

  it('loads rides, builds columns and stat cards', () => {
    start();
    expect(c.rides).toHaveLength(3);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).not.toBeNull();
    expect(c.columns.map((x) => x.key)).toContain('user.name');
    expect(c.statCards.map((s) => s.value)).toEqual([3, c.todayCount, c.upcomingCount, c.overdueCount]);
    expect(c.overdueCount).toBe(1);
    expect(c.upcomingCount).toBe(2);
  });

  it('unwraps the data envelope and tolerates a missing content list', () => {
    start([cab('1', DAY)], true);
    expect(c.rides).toHaveLength(1);
    c.load();
    http.expectOne((r) => r.url === URL).flush({});
    expect(c.rides).toEqual([]);
  });

  it('reports load errors with the server message or the fallback', () => {
    fixture.detectChanges();
    http.expectOne((r) => r.url === URL).flush({ message: 'nope' }, { status: 500, statusText: 'x' });
    expect(c.error).toBe('nope');
    c.load();
    http.expectOne((r) => r.url === URL).flush(null, { status: 500, statusText: 'x' });
    expect(c.error).toBe('scheduledCabs.messages.loadFailed');
    expect(c.loading).toBe(false);
  });

  it('renders cell text through the column renderers', () => {
    start();
    const render = (key: string, ride: ReturnType<typeof cab>) => c.columns.find((x) => x.key === key)!.render!(ride as never);
    const overdue = cab('2', -DAY);
    expect(render('scheduledAt', overdue)).toContain('scheduledCabs.statusChip.overdue');
    expect(render('scheduledAt', cab('1', DAY))).toContain('scheduledCabs.statusChip.scheduled');
    expect(render('pnrNumber', overdue)).toContain('PNR2');
    expect(render('pnrNumber', cab('9', 1, { pnrNumber: '', trainNumber: '' }))).toContain('—');
    expect(render('arrivalStation', overdue)).toBe('Station 2 · Drop 2');
    expect(render('arrivalStation', cab('9', 1, { arrivalStation: '', dropLocation: '' }))).toBe('—');
    expect(render('arrivalStation', cab('9', 1, { dropLocation: undefined }))).toBe('Station 9');
    expect(render('user.name', overdue)).toBe('Cust 2 · 992');
    expect(render('user.name', cab('9', 1, { user: { name: 'Solo', phone: '' } }))).toBe('Solo');
    expect(render('user.name', cab('9', 1, { user: undefined }))).toBe('user-9-abcde…');
    expect(render('user.name', cab('9', 1, { user: undefined, userId: undefined }))).toBe('…');
    expect(render('vehicleType', overdue)).toBe('SEDAN');
    expect(render('vehicleType', cab('9', 1, { vehicleType: '' }))).toBe('—');
    expect(render('paymentMethod', cab('9', 1, { paymentMethod: '' }))).toBe('—');
    expect(render('paymentMethod', overdue)).toBe('CASH');
    expect(render('createdAt', overdue)).toMatch(/20\d\d/);
  });

  it('formats dates with fallbacks', () => {
    expect(c.formatDate(null)).toBe('—');
    const svc = TestBed.inject(RouTimezoneService);
    const spy = vi.spyOn(svc, 'formatLocale').mockImplementation(() => {
      throw new Error('bad');
    });
    expect(c.formatDate('2026-01-01')).toBe('2026-01-01');
    spy.mockRestore();
  });

  it('filters by search text and tab, and picks the empty message', () => {
    start();
    expect(c.emptyMessage).toBe('scheduledCabs.emptyState.hint');
    c.searchQuery = ' cust 2 ';
    expect(c.filteredRides.map((r) => r.id)).toEqual(['2']);
    expect(c.emptyMessage).toBe('scheduledCabs.emptyState.noResults');
    for (const q of ['pnr1', 't3', 'station 1', 'drop 3', '991']) {
      c.searchQuery = q;
      expect(c.filteredRides.length).toBeGreaterThan(0);
    }
    c.searchQuery = '';
    c.setFilter('overdue');
    expect(c.filteredRides.map((r) => r.id)).toEqual(['2']);
    expect(c.emptyMessage).toBe('scheduledCabs.emptyState.noFilterMatch');
    c.setFilter('upcoming');
    expect(c.filteredRides.map((r) => r.id)).toEqual(['1', '3']);
    c.setFilter('today');
    expect(c.filteredRides.every((r) => new Date(r.scheduledAt).toDateString() === new Date().toDateString())).toBe(true);
    c.page = 4;
    c.onSearchChange();
    expect(c.page).toBe(1);
  });

  it('paginates and clamps page changes', () => {
    start(Array.from({ length: 25 }, (_, i) => cab(String(i), DAY)));
    expect(c.totalPages).toBe(2);
    expect(c.paginatedRides).toHaveLength(20);
    c.onPage(2);
    expect(c.paginatedRides).toHaveLength(5);
    c.onPage(9);
    c.onPage(0);
    expect(c.page).toBe(2);
    c.onPageSize(10);
    expect(c.page).toBe(1);
    expect(c.totalPages).toBe(3);
  });

  it('cancels a ride with the typed or default reason and reloads', () => {
    start();
    c.openCancelConfirm(c.rides[0]);
    expect(c.cancelConfirmRide).toBe(c.rides[0]);
    c.closeCancel();
    expect(c.cancelConfirmRide).toBeNull();
    c.confirmCancel();
    http.expectNone(`${URL}/1/cancel`);

    c.openCancelConfirm(c.rides[0]);
    c.confirmCancel();
    expect(c.cancellingId).toBe('1');
    const req = http.expectOne(`${URL}/1/cancel`);
    expect(req.request.body).toEqual({ reason: 'Admin cancellation' });
    req.flush({});
    expect(c.cancellingId).toBeNull();
    http.expectOne((r) => r.url === URL).flush({ content: [] });

    c.rides = [cab('5', DAY)];
    c.openCancelConfirm(c.rides[0]);
    c.cancelReason = 'customer asked';
    c.confirmCancel();
    const second = http.expectOne(`${URL}/5/cancel`);
    expect(second.request.body).toEqual({ reason: 'customer asked' });
    second.flush('x', { status: 500, statusText: 'x' });
    expect(c.cancellingId).toBeNull();
  });

  it('shows the cancel action only with the cancel privilege', () => {
    start();
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const hasCancel = () => !!el.querySelector('button.row-action-btn.danger');
    // rou-common-table is stubbed by NO_ERRORS_SCHEMA only when not declared; with the real module the row action renders
    const withPriv = hasCancel();
    access.grant([]);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(hasCancel()).toBe(false);
    access.grant(['ADMIN_RIDE_CANCEL']);
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    expect(hasCancel()).toBe(withPriv);
    expect(withPriv).toBe(true);
  });

  it('renders the cancel modal for the selected ride', () => {
    start();
    c.cancelConfirmRide = c.rides[1] as never;
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.sc-modal')?.textContent).toContain('PNR2');
    (el.querySelector('.btn-danger') as HTMLButtonElement).click();
    http.expectOne(`${URL}/2/cancel`).flush({});
    http.expectOne((r) => r.url === URL).flush({ content: [] });
  });
});
