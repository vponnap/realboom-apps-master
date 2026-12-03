import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { Idle } from '@ng-idle/core';
import { BehaviorSubject, Subject } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { IDLE_TIMEOUT_CONFIG } from '../constants/idle-timeout.constants';
import { IdleTimeoutDialog } from '../dialogs/idle-timeout-dialog/idle-timeout-dialog';
import { AuthService } from './auth.service';
import { IdleTimeoutService } from './idle-timeout.service';

describe('IdleTimeoutService', () => {
  let onIdleStart: Subject<void>;
  let onTimeoutWarning: Subject<number>;
  let onTimeout: Subject<void>;
  let user$: BehaviorSubject<unknown>;
  let signedIn: boolean;
  let running: boolean;
  let closed: Subject<'stay' | 'logout' | undefined>;
  let ref: { afterClosed: () => unknown; close: ReturnType<typeof vi.fn> };
  const idle = {
    setIdle: vi.fn(),
    setTimeout: vi.fn(),
    setInterrupts: vi.fn(),
    clearInterrupts: vi.fn(),
    watch: vi.fn(),
    stop: vi.fn(),
    isRunning: () => running,
  } as Record<string, unknown>;
  const auth = { isAuthenticated: () => signedIn, logout: vi.fn(), user$: undefined as unknown };
  const dialog = { open: vi.fn() };
  let service: IdleTimeoutService;

  beforeEach(() => {
    for (const fn of Object.values(idle)) if (typeof fn === 'function' && 'mockClear' in fn) (fn as ReturnType<typeof vi.fn>).mockClear();
    auth.logout.mockClear();
    dialog.open.mockReset();
    onIdleStart = new Subject();
    onTimeoutWarning = new Subject();
    onTimeout = new Subject();
    user$ = new BehaviorSubject<unknown>(null);
    signedIn = false;
    running = false;
    closed = new Subject();
    ref = { afterClosed: () => closed.asObservable(), close: vi.fn() };
    dialog.open.mockReturnValue(ref);
    Object.assign(idle, { onIdleStart, onTimeoutWarning, onTimeout });
    auth.user$ = user$.asObservable();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: Idle, useValue: idle },
        { provide: AuthService, useValue: auth },
        { provide: MatDialog, useValue: dialog },
      ],
    });
    service = TestBed.inject(IdleTimeoutService);
  });

  function signIn(): void {
    signedIn = true;
    user$.next({ id: 'u' });
  }

  it('configures the idle and warning periods once', () => {
    service.start();
    service.start();
    expect(idle['setIdle']).toHaveBeenCalledTimes(1);
    expect(idle['setIdle']).toHaveBeenCalledWith(IDLE_TIMEOUT_CONFIG.idleSeconds);
    expect(idle['setTimeout']).toHaveBeenCalledWith(IDLE_TIMEOUT_CONFIG.warningSeconds);
  });

  it('watches while signed in, and not again when already running', () => {
    service.start();
    signIn();
    expect(idle['watch']).toHaveBeenCalledTimes(1);
    running = true;
    user$.next({ id: 'u' });
    expect(idle['watch']).toHaveBeenCalledTimes(1);
  });

  it('stops watching and closes a warning when the member signs out', () => {
    service.start();
    signIn();
    onIdleStart.next();
    signedIn = false;
    user$.next(null);
    expect(idle['stop']).toHaveBeenCalled();
    expect(ref.close).toHaveBeenCalled();
  });

  it('opens a non-dismissable warning with a countdown on idle start', () => {
    service.start();
    signIn();
    onIdleStart.next();
    expect(idle['clearInterrupts']).toHaveBeenCalled();
    const [component, config] = dialog.open.mock.calls[0];
    expect(component).toBe(IdleTimeoutDialog);
    expect(config.disableClose).toBe(true);
    expect(config.data.mode).toBe('warning');
    const seen: number[] = [];
    config.data.secondsLeft$.subscribe((s: number) => seen.push(s));
    onTimeoutWarning.next(12);
    expect(seen).toEqual([IDLE_TIMEOUT_CONFIG.warningSeconds, 12]);
  });

  it('does not open a warning for someone who is no longer signed in', () => {
    service.start();
    onIdleStart.next();
    expect(dialog.open).not.toHaveBeenCalled();
    expect(idle['stop']).toHaveBeenCalled();
  });

  it('keeps the member signed in and resumes watching when they choose to stay', () => {
    service.start();
    signIn();
    onIdleStart.next();
    (idle['watch'] as ReturnType<typeof vi.fn>).mockClear();
    closed.next('stay');
    expect(idle['watch']).toHaveBeenCalledTimes(1);
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('signs the member out when they choose to log out', () => {
    service.start();
    signIn();
    onIdleStart.next();
    closed.next('logout');
    expect(idle['stop']).toHaveBeenCalled();
    expect(auth.logout).toHaveBeenCalledTimes(1);
  });

  it('ignores a close that the service itself caused by replacing the warning', () => {
    service.start();
    signIn();
    onIdleStart.next();
    const firstClosed = closed;
    closed = new Subject();
    ref = { afterClosed: () => closed.asObservable(), close: vi.fn() };
    dialog.open.mockReturnValue(ref);
    onIdleStart.next();
    firstClosed.next('logout');
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('on timeout closes the warning, signs out and shows the timed-out notice', () => {
    service.start();
    signIn();
    onIdleStart.next();
    const warning = ref;
    onTimeout.next();
    expect(warning.close).toHaveBeenCalled();
    expect(auth.logout).toHaveBeenCalledTimes(1);
    const [, config] = dialog.open.mock.calls[1];
    expect(config.data).toEqual({ mode: 'expired' });
  });

  it('on timeout does nothing more when the member is already signed out', () => {
    service.start();
    onTimeout.next();
    expect(auth.logout).not.toHaveBeenCalled();
    expect(dialog.open).not.toHaveBeenCalled();
  });
});
