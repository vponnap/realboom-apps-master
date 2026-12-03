import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { of, Subject, throwError } from 'rxjs';
import { partial, pageOf } from '../../testing/component-test.helpers';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { Sos } from './sos';
import { SOS_POLL_MS, sosMapUrl } from './sos.constants';
import { SosAlert } from './sos.models';
import { SosService } from './sos.service';

const alert = (id: string, over: Partial<SosAlert> = {}): SosAlert =>
  partial<SosAlert>({
    id, rideId: 'r1', userId: 'u1', userType: 'DRIVER', lat: 12.5, lng: 77.5, message: 'help', status: 'NEW',
    createdAt: '2026-10-01T10:00:00Z', escalatedAt: null, handledBy: null, handledAt: null, resolutionNote: null, ...over,
  });

describe('Sos', () => {
  const service = { search: vi.fn(), updateStatus: vi.fn() };
  const errors = { messageFor: vi.fn(), notify: vi.fn() };
  const notifier = { success: vi.fn() };
  const tz = { formatDateTime: vi.fn() };

  beforeEach(() => {
    vi.useFakeTimers();
    service.search.mockReset().mockReturnValue(of(pageOf([alert('a'), alert('b', { status: 'RESOLVED' })], 30)));
    service.updateStatus.mockReset().mockReturnValue(of(alert('a')));
    errors.messageFor.mockReset().mockReturnValue('boom');
    errors.notify.mockReset();
    notifier.success.mockReset();
    tz.formatDateTime.mockReset().mockImplementation((iso: string, fmt: string) => `${fmt}:${iso}`);
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: SosService, useValue: service },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notifier },
        { provide: RouTimezoneService, useValue: tz },
        { provide: LOCALE_ID, useValue: 'en-IN' },
      ],
    });
  });
  afterEach(() => vi.useRealTimers());

  function create(): Sos {
    const c = TestBed.runInInjectionContext(() => new Sos());
    c.ngOnInit();
    return c;
  }

  it('loads the first page on init', () => {
    const c = create();
    expect(service.search).toHaveBeenCalledWith(1, c.pageSize, '', '');
    expect(c.rows.map((r) => r.id)).toEqual(['a', 'b']);
    expect(c.total).toBe(30);
    expect(c.loading).toBe(false);
    expect(c.lastUpdated).toBeInstanceOf(Date);
    c.ngOnDestroy();
  });

  it('polls silently, but not while a confirmation is open or a save is running', () => {
    const c = create();
    service.search.mockClear();
    vi.advanceTimersByTime(SOS_POLL_MS);
    expect(service.search).toHaveBeenCalledTimes(1);
    c.ask(c.rows[0], 'RESOLVED');
    vi.advanceTimersByTime(SOS_POLL_MS);
    expect(service.search).toHaveBeenCalledTimes(1);
    c.cancelAsk();
    c.saving = true;
    vi.advanceTimersByTime(SOS_POLL_MS);
    expect(service.search).toHaveBeenCalledTimes(1);
    c.saving = false;
    c.ngOnDestroy();
    vi.advanceTimersByTime(SOS_POLL_MS * 2);
    expect(service.search).toHaveBeenCalledTimes(1);
  });

  it('shows the error message when loading fails, and a silent load keeps the list state flag', () => {
    service.search.mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.errorMessage).toBe('boom');
    expect(errors.messageFor).toHaveBeenCalledWith(expect.any(Error), 'adminSos.loadError');
    expect(c.loading).toBe(false);
    c.loading = false;
    c.load(true);
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('cancels an in-flight request when a new load starts', () => {
    const first = new Subject<ReturnType<typeof pageOf<SosAlert>>>();
    service.search.mockReturnValueOnce(first);
    const c = create();
    service.search.mockReturnValue(of(pageOf([alert('z')])));
    c.load();
    first.next(pageOf([alert('stale')]));
    expect(c.rows.map((r) => r.id)).toEqual(['z']);
    c.ngOnDestroy();
  });

  it('filters reset to page 1 and drop a pending confirmation; paging and sizing reload', () => {
    const c = create();
    c.page = 3;
    c.status = 'NEW';
    c.userType = 'DRIVER';
    c.ask(c.rows[0], 'ACKNOWLEDGED');
    c.onFilter();
    expect(c.page).toBe(1);
    expect(c.pending).toBeNull();
    expect(service.search).toHaveBeenLastCalledWith(1, c.pageSize, 'NEW', 'DRIVER');
    c.onPage(2);
    expect(service.search).toHaveBeenLastCalledWith(2, c.pageSize, 'NEW', 'DRIVER');
    c.onPageSize(50);
    expect(c.page).toBe(1);
    expect(service.search).toHaveBeenLastCalledWith(1, 50, 'NEW', 'DRIVER');
    c.ngOnDestroy();
  });

  it('allows acknowledge and resolve only from the right statuses', () => {
    const c = create();
    expect(c.canAcknowledge(alert('a', { status: 'NEW' }))).toBe(true);
    expect(c.canAcknowledge(alert('a', { status: 'ACKNOWLEDGED' }))).toBe(false);
    expect(c.canResolve(alert('a', { status: 'ACKNOWLEDGED' }))).toBe(true);
    expect(c.canResolve(alert('a', { status: 'RESOLVED' }))).toBe(false);
    c.ngOnDestroy();
  });

  it('confirm does nothing without a pending alert', () => {
    const c = create();
    c.confirm('note');
    expect(service.updateStatus).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('acknowledges with a note, notifies and reloads', () => {
    const c = create();
    c.ask(c.rows[0], 'ACKNOWLEDGED');
    c.confirm('on it');
    expect(service.updateStatus).toHaveBeenCalledWith('a', { status: 'ACKNOWLEDGED', note: 'on it' });
    expect(notifier.success).toHaveBeenCalledWith('adminSos.toast.acknowledged');
    expect(c.pending).toBeNull();
    expect(c.saving).toBe(false);
    c.ngOnDestroy();
  });

  it('resolves without a note', () => {
    const c = create();
    c.ask(c.rows[0], 'RESOLVED');
    c.confirm('');
    expect(service.updateStatus).toHaveBeenCalledWith('a', { status: 'RESOLVED' });
    expect(notifier.success).toHaveBeenCalledWith('adminSos.toast.resolved');
    c.ngOnDestroy();
  });

  it('reports an update failure, keeps the confirmation and reloads', () => {
    service.updateStatus.mockReturnValue(throwError(() => new Error('nope')));
    const c = create();
    service.search.mockClear();
    c.ask(c.rows[0], 'RESOLVED');
    c.confirm('x');
    expect(errors.notify).toHaveBeenCalledWith(expect.any(Error), 'adminSos.errors.update');
    expect(c.saving).toBe(false);
    expect(c.pending).not.toBeNull();
    expect(service.search).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('labels statuses and user types, falling back to the raw code', () => {
    const c = create();
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { adminSos: { status: { NEW: 'New' }, userType: { DRIVER: 'Driver' } } });
    translate.use('en');
    expect(c.statusLabel('NEW')).toBe('New');
    expect(c.statusLabel('ACKNOWLEDGED')).toBe('ACKNOWLEDGED');
    expect(c.statusLabel('MYSTERY')).toBe('MYSTERY');
    expect(c.userTypeLabel('DRIVER')).toBe('Driver');
    expect(c.userTypeLabel('OTHER')).toBe('OTHER');
    expect(c.userTypeLabel(null)).toBe('');
    c.ngOnDestroy();
  });

  it('builds a map link only when both coordinates exist', () => {
    const c = create();
    expect(c.mapUrl(alert('a'))).toBe(sosMapUrl(12.5, 77.5));
    expect(c.mapUrl(alert('a', { lat: null }))).toBeNull();
    expect(c.mapUrl(alert('a', { lng: null }))).toBeNull();
    c.ngOnDestroy();
  });

  describe('column renderers', () => {
    const render = (c: Sos, key: keyof SosAlert, a: SosAlert) => c.columns.find((col) => col.key === key)!.render!(a);

    it('formats full rows', () => {
      const c = create();
      const full = alert('a', { escalatedAt: '2026-10-01T11:00:00Z', handledAt: '2026-10-01T12:00:00Z', handledBy: 'ops', resolutionNote: 'ok' });
      expect(c.columns).toHaveLength(7);
      expect(render(c, 'createdAt', full)).toBe('medium:2026-10-01T10:00:00Z');
      expect(render(c, 'rideId', full)).toBe('r1');
      expect(render(c, 'userType', full)).toContain('u1');
      expect(render(c, 'lat', full)).toBe('12.5, 77.5');
      expect(render(c, 'message', full)).toBe('help');
      expect(render(c, 'status', full)).toContain('adminSos.escalatedAt');
      expect(render(c, 'handledAt', full)).toBe('short:2026-10-01T12:00:00Z · ops · ok');
      c.ngOnDestroy();
    });

    it('falls back to the "none" text for empty values', () => {
      const c = create();
      const empty = alert('a', { createdAt: null, rideId: null, userId: null, lat: null, message: null, handledAt: null });
      const none = 'adminShared.fields.none';
      expect(render(c, 'createdAt', empty)).toBe(none);
      expect(render(c, 'rideId', empty)).toBe(none);
      expect(render(c, 'userType', empty)).toContain(none);
      expect(render(c, 'lat', empty)).toBe(none);
      expect(render(c, 'message', empty)).toBe(none);
      expect(render(c, 'status', empty)).toBe('NEW');
      expect(render(c, 'handledAt', empty)).toBe(none);
      c.ngOnDestroy();
    });
  });
});
