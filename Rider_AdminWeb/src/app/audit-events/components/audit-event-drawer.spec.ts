import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { AuditBodyView, AuditEvent } from '../audit-events.models';
import { AuditEventsService } from '../audit-events.service';
import { AuditEventDrawer } from './audit-event-drawer';

const access = (over: Partial<AuditEvent> = {}): AuditEvent => ({ id: 1, eventType: 'ACCESS', occurredAt: '2026-01-01T00:00:00Z', correlationId: 'c1', ...over });

describe('AuditEventDrawer behaviour', () => {
  let fixture: ComponentFixture<AuditEventDrawer>;
  let cmp: AuditEventDrawer;
  const service = {
    getPayload: vi.fn(),
    getByCorrelation: vi.fn(),
    classifyError: vi.fn(),
    classifyPayloadError: vi.fn(),
  };

  const create = (event: AuditEvent | null, canViewPayload = true) => {
    fixture = TestBed.createComponent(AuditEventDrawer);
    cmp = fixture.componentInstance;
    cmp.event = event;
    cmp.canViewPayload = canViewPayload;
    fixture.detectChanges();
  };

  const body = (text: string): AuditBodyView => ({ text, truncated: false, size: null, long: false, expanded: false, copied: false });

  beforeEach(async () => {
    service.getPayload.mockReset().mockReturnValue(of({ requestBodyTruncated: false, responseBodyTruncated: false }));
    service.getByCorrelation.mockReset().mockReturnValue(of([]));
    service.classifyError.mockReset().mockReturnValue('failed');
    service.classifyPayloadError.mockReset().mockReturnValue('failed');
    await TestBed.configureTestingModule({
      declarations: [AuditEventDrawer],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      providers: [{ provide: AuditEventsService, useValue: service }],
    }).compileComponents();
  });

  afterEach(() => vi.restoreAllMocks());

  it('renders nothing for no event and skips both lookups', () => {
    create(null);
    expect(cmp.cards).toEqual([]);
    expect(cmp.payloadState).toBe('hidden');
    expect(cmp.relatedState).toBe('idle');
    expect(service.getByCorrelation).not.toHaveBeenCalled();
    cmp.showRelated();
    cmp.retryPayload();
    cmp.retryRelated();
  });

  it('marks a missing stored payload (empty answer) and a 404 as missing', () => {
    service.getPayload.mockReturnValue(of(null));
    create(access());
    expect(cmp.payloadState).toBe('missing');
    expect(cmp.payload).toBeNull();
    service.classifyPayloadError.mockReturnValue('notFound');
    service.getPayload.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    cmp.retryPayload();
    expect(cmp.payloadState).toBe('missing');
  });

  it('marks other payload failures as an error and retries successfully', () => {
    service.getPayload.mockReturnValue(throwError(() => new Error('x')));
    create(access());
    expect(cmp.payloadState).toBe('error');
    service.getPayload.mockReturnValue(of({ requestBodyTruncated: false, responseBodyTruncated: false, requestBody: '{}' }));
    cmp.retryPayload();
    expect(cmp.payloadState).toBe('ready');
    expect(cmp.payload!.requestBody.text).toBe('{}');
  });

  it('shows related events as a plain list for non-timeline types and builds origin/destination', () => {
    service.getByCorrelation.mockReturnValue(of([
      access({ id: 2, occurredAt: '2026-01-01T00:00:02Z', details: { originService: 'o', gateway: 'g' }, sourceService: 's' }),
      access({ id: 1, occurredAt: '2026-01-01T00:00:01Z', sourceService: 'svc', path: '/p' }),
      access({ id: 3, occurredAt: '2026-01-01T00:00:03Z', screenKey: 'scr', details: { channel: 'ch' } }),
      access({ id: 4, occurredAt: '2026-01-01T00:00:04Z' }),
    ]));
    create(access(), false);
    expect(cmp.isTimeline).toBe(false);
    expect(cmp.relatedState).toBe('ready');
    expect(cmp.related.map((r) => [r.event.id, r.current, r.origin, r.destination])).toEqual([
      [1, true, 'svc', '/p'],
      [2, false, 'o', 'g'],
      [3, false, '', 'ch'],
      [4, false, '', ''],
    ]);
  });

  it('hides related events on a forbidden answer and shows an error otherwise, then retries', () => {
    service.getByCorrelation.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    service.classifyError.mockReturnValue('forbidden');
    create(access(), false);
    expect(cmp.relatedState).toBe('hidden');
    service.classifyError.mockReturnValue('failed');
    cmp.retryRelated();
    expect(cmp.relatedState).toBe('error');
    service.getByCorrelation.mockReturnValue(of([access()]));
    cmp.retryRelated();
    expect(cmp.relatedState).toBe('ready');
  });

  it('skips related events when the event has no correlation id', () => {
    create(access({ correlationId: null }), false);
    expect(service.getByCorrelation).not.toHaveBeenCalled();
    expect(cmp.relatedState).toBe('idle');
    cmp.showRelated();
  });

  it('emits the correlation id for "view related"', () => {
    create(access(), false);
    const spy = vi.fn();
    cmp.viewRelated.subscribe(spy);
    cmp.showRelated();
    expect(spy).toHaveBeenCalledWith('c1');
  });

  it('refreshes and refocuses on a later event change but not on the first', () => {
    vi.useFakeTimers();
    try {
      create(access(), false);
      service.getByCorrelation.mockClear();
      cmp.ngOnChanges({ event: new SimpleChange(null, access(), true) });
      expect(service.getByCorrelation).not.toHaveBeenCalled();
      cmp.ngOnChanges({ other: new SimpleChange(1, 2, false) });
      expect(service.getByCorrelation).not.toHaveBeenCalled();
      cmp.event = access({ id: 7, correlationId: 'c7' });
      cmp.ngOnChanges({ event: new SimpleChange(null, cmp.event, false) });
      expect(service.getByCorrelation).toHaveBeenCalledWith('c7');
      vi.runAllTimers();
    } finally {
      vi.useRealTimers();
    }
  });

  it('toggles bodies and exposes tracking and label helpers', () => {
    create(access(), false);
    const b = body('x');
    cmp.toggleBody(b);
    expect(b.expanded).toBe(true);
    cmp.toggleBody(b);
    expect(b.expanded).toBe(false);
    expect(cmp.labelKey({ A: 'k' }, 'A')).toBe('k');
    expect(cmp.labelKey({ A: 'k' }, undefined)).toBeNull();
    expect(cmp.trackRow(0, { event: access({ id: 9 }), current: false, origin: '', destination: '' })).toBe(9);
    expect(cmp.trackCard(0, { id: 'card', titleKey: '', icon: '', rows: [], note: null })).toBe('card');
    const row = { labelKey: null, label: 'L', value: '', valueKey: null, type: 'text' as const, chipClass: '', action: null };
    expect(cmp.trackDetail(0, row)).toBe('L');
    expect(cmp.trackDetail(0, { ...row, labelKey: 'k' })).toBe('k');
  });

  it('copies body text, shows "copied" briefly, and ignores failures, empty text and no clipboard', async () => {
    vi.useFakeTimers();
    try {
      create(access(), false);
      const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
      const writeText = vi.fn().mockResolvedValue(undefined);
      Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
      const b = body('hello');
      cmp.copyBody(b);
      await vi.advanceTimersByTimeAsync(0);
      expect(writeText).toHaveBeenCalledWith('hello');
      expect(b.copied).toBe(true);
      await vi.advanceTimersByTimeAsync(2000);
      expect(b.copied).toBe(false);

      cmp.copyBody(body(''));
      expect(writeText).toHaveBeenCalledTimes(1);

      writeText.mockRejectedValue(new Error('denied'));
      const failed = body('z');
      cmp.copyBody(failed);
      await vi.advanceTimersByTimeAsync(0);
      expect(failed.copied).toBe(false);

      Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true });
      cmp.copyBody(body('q'));
      expect(writeText).toHaveBeenCalledTimes(2);

      const pending = body('p');
      Object.defineProperty(navigator, 'clipboard', { value: { writeText: vi.fn().mockResolvedValue(undefined) }, configurable: true });
      cmp.copyBody(pending);
      await vi.advanceTimersByTimeAsync(0);
      cmp.ngOnDestroy();
      await vi.advanceTimersByTimeAsync(2000);
      expect(pending.copied).toBe(true);

      if (original) Object.defineProperty(navigator, 'clipboard', original);
      else delete (navigator as unknown as Record<string, unknown>)['clipboard'];
    } finally {
      vi.useRealTimers();
    }
  });
});
