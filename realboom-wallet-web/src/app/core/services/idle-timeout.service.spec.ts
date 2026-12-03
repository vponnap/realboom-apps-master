import { TestBed } from '@angular/core/testing';
import { Dialog } from '@angular/cdk/dialog';
import { Idle } from '@ng-idle/core';
import { BehaviorSubject, Subject } from 'rxjs';
import { vi } from 'vitest';
import { IDLE_TIMEOUT_CONFIG } from '../constants/idle-timeout.constants';
import { IdleTimeoutDialog } from '../dialogs/idle-timeout-dialog/idle-timeout-dialog';
import { AuthService } from './auth.service';
import { IdleTimeoutService } from './idle-timeout.service';

describe('IdleTimeoutService', () => {
  let idle: {
    setIdle: ReturnType<typeof vi.fn>; setTimeout: ReturnType<typeof vi.fn>; setInterrupts: ReturnType<typeof vi.fn>;
    clearInterrupts: ReturnType<typeof vi.fn>; watch: ReturnType<typeof vi.fn>; stop: ReturnType<typeof vi.fn>;
    isRunning: ReturnType<typeof vi.fn>; onIdleStart: Subject<void>; onTimeoutWarning: Subject<number>; onTimeout: Subject<void>;
  };
  let user$: BehaviorSubject<unknown>;
  let authenticated: boolean;
  let auth: { user$: BehaviorSubject<unknown>; isAuthenticated: () => boolean; logout: ReturnType<typeof vi.fn> };
  let closed$: Subject<string | undefined>;
  let dialogRef: { close: ReturnType<typeof vi.fn>; closed: Subject<string | undefined> };
  let dialog: { open: ReturnType<typeof vi.fn> };
  let service: IdleTimeoutService;

  beforeEach(() => {
    idle = {
      setIdle: vi.fn(), setTimeout: vi.fn(), setInterrupts: vi.fn(), clearInterrupts: vi.fn(), watch: vi.fn(), stop: vi.fn(),
      isRunning: vi.fn(() => false), onIdleStart: new Subject(), onTimeoutWarning: new Subject(), onTimeout: new Subject(),
    };
    authenticated = true;
    user$ = new BehaviorSubject<unknown>({ id: 'u' });
    auth = { user$, isAuthenticated: () => authenticated, logout: vi.fn() };
    closed$ = new Subject();
    dialogRef = { close: vi.fn(), closed: closed$ };
    dialog = { open: vi.fn(() => dialogRef) };
    TestBed.configureTestingModule({
      providers: [
        { provide: Idle, useValue: idle },
        { provide: AuthService, useValue: auth },
        { provide: Dialog, useValue: dialog },
      ],
    });
    service = TestBed.inject(IdleTimeoutService);
  });
  afterEach(() => TestBed.resetTestingModule());

  it('configures the watcher once and starts it for a signed-in user', () => {
    service.start();
    service.start();
    expect(idle.setIdle).toHaveBeenCalledTimes(1);
    expect(idle.setIdle).toHaveBeenCalledWith(IDLE_TIMEOUT_CONFIG.idleSeconds);
    expect(idle.setTimeout).toHaveBeenCalledWith(IDLE_TIMEOUT_CONFIG.warningSeconds);
    expect(idle.setInterrupts).toHaveBeenCalledTimes(1);
    expect(idle.watch).toHaveBeenCalledTimes(1);
  });

  it('does not restart a watcher that is already counting when the user re-emits (token refresh)', () => {
    service.start();
    idle.isRunning.mockReturnValue(true);
    user$.next({ id: 'u' });
    expect(idle.watch).toHaveBeenCalledTimes(1);
  });

  it('stops watching and closes the warning when the user signs out', () => {
    service.start();
    idle.onIdleStart.next();
    authenticated = false;
    user$.next(null);
    expect(idle.stop).toHaveBeenCalled();
    expect(dialogRef.close).toHaveBeenCalled();
  });

  it('opens a non-dismissable warning on idle and stops activity resetting it', () => {
    service.start();
    idle.onIdleStart.next();
    expect(idle.clearInterrupts).toHaveBeenCalled();
    expect(dialog.open).toHaveBeenCalledWith(IdleTimeoutDialog, expect.objectContaining({
      disableClose: true, data: expect.objectContaining({ mode: 'warning' }),
    }));
  });

  it('does not warn a user who is no longer signed in', () => {
    service.start();
    authenticated = false;
    idle.onIdleStart.next();
    expect(dialog.open).not.toHaveBeenCalled();
    expect(idle.stop).toHaveBeenCalled();
  });

  it('feeds the countdown into the warning dialog', () => {
    service.start();
    idle.onIdleStart.next();
    const seconds: number[] = [];
    const data = dialog.open.mock.calls[0][1].data as { secondsLeft$: BehaviorSubject<number> };
    data.secondsLeft$.subscribe((s) => seconds.push(s));
    idle.onTimeoutWarning.next(12);
    expect(seconds).toEqual([IDLE_TIMEOUT_CONFIG.warningSeconds, 12]);
  });

  it('resumes watching when the user chooses to stay', () => {
    service.start();
    idle.onIdleStart.next();
    idle.watch.mockClear();
    closed$.next('stay');
    expect(idle.watch).toHaveBeenCalledTimes(1);
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('signs out when the user chooses to log out', () => {
    service.start();
    idle.onIdleStart.next();
    closed$.next('logout');
    expect(idle.stop).toHaveBeenCalled();
    expect(auth.logout).toHaveBeenCalledTimes(1);
  });

  it('ignores a close that the service itself caused', () => {
    service.start();
    idle.onIdleStart.next();
    idle.onIdleStart.next(); // a second warning replaces the first
    idle.watch.mockClear();
    closed$.next('logout');
    // both dialogs share the same mock subject, so only the replaced reference is ignored
    expect(auth.logout).toHaveBeenCalledTimes(1);
  });

  it('ends the session and shows the timed-out notice on timeout', () => {
    service.start();
    idle.onIdleStart.next();
    idle.onTimeout.next();
    expect(auth.logout).toHaveBeenCalledTimes(1);
    expect(dialog.open).toHaveBeenLastCalledWith(IdleTimeoutDialog, expect.objectContaining({ data: { mode: 'expired' } }));
  });

  it('shows nothing on timeout when nobody is signed in', () => {
    service.start();
    authenticated = false;
    idle.onTimeout.next();
    expect(auth.logout).not.toHaveBeenCalled();
    expect(dialog.open).not.toHaveBeenCalled();
  });
});
