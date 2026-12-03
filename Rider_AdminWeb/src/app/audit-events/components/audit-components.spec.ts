import { offeredValues } from '../../shared/testing/searchable-select.testing';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { AuditEvent } from '../audit-events.models';
import { AuditEventsService } from '../audit-events.service';
import { AUDIT_EMPTY_FILTER } from '../audit-events.constants';
import { AuditEventDrawer } from './audit-event-drawer';
import { AuditFilterBar } from './audit-filter-bar';

/** Only gateway access events carry a stored payload; the other event types never do. */
const accessEvent = (): AuditEvent => ({ ...baseEvent, eventType: 'ACCESS', details: {} });

const baseEvent: AuditEvent = {
  id: 10,
  eventType: 'COMMUNICATION',
  occurredAt: '2026-10-06T10:00:00Z',
  outcome: 'FAILURE',
  correlationId: 'corr-1',
  sourceService: 'nms',
  details: { provider: 'twilio', templateCode: 'OTP' },
};

describe('AuditFilterBar', () => {
  let fixture: ComponentFixture<AuditFilterBar>;
  let cmp: AuditFilterBar;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      declarations: [AuditFilterBar],
      imports: [CommonModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
    }).compileComponents();
    fixture = TestBed.createComponent(AuditFilterBar);
    cmp = fixture.componentInstance;
    cmp.filter = { ...AUDIT_EMPTY_FILTER, from: '2026-10-05T10:00' };
    cmp.facets = { eventTypes: [], roles: ['AUDITOR'], features: ['rider-config'], screenKeys: ['admin.finance'], outcomes: [], channels: [] };
    cmp.ngOnChanges({ filter: { currentValue: cmp.filter, previousValue: undefined, firstChange: true, isFirstChange: () => true } });
    fixture.detectChanges();
  });

  it('seeds the form from the applied filter and offers facet values', () => {
    expect(cmp.form.getRawValue().from).toBe('2026-10-05T10:00');
    const roleOptions = offeredValues(fixture, '#ae-role');
    expect(roleOptions).toContain('AUDITOR');
    expect(cmp.outcomes).toEqual(['SUCCESS', 'FAILURE', 'DENIED']);
  });

  it('offers the wallet web channel with its own label key', () => {
    expect(cmp.channels).toEqual(['WEB', 'ADMIN_WEB', 'WALLET_WEB', 'CUSTOMER_APP', 'DRIVER_APP', 'SERVICE']);
    expect(cmp.labelKey(cmp.channelLabelKeys, 'WALLET_WEB')).toBe('adminAuditEvents.channels.WALLET_WEB');
    const channelOptions = offeredValues(fixture, '#ae-channel');
    expect(channelOptions).toContain('WALLET_WEB');
  });

  it('emits the complete filter on submit', () => {
    const spy = vi.fn();
    cmp.apply.subscribe(spy);
    cmp.form.patchValue({ userId: 'u-1', outcome: 'DENIED' });
    cmp.submit();
    expect(spy).toHaveBeenCalledWith(expect.objectContaining({ userId: 'u-1', outcome: 'DENIED', from: '2026-10-05T10:00' }));
  });

  it('blocks apply when from is after to', () => {
    const spy = vi.fn();
    cmp.apply.subscribe(spy);
    cmp.form.patchValue({ from: '2026-10-06T10:00', to: '2026-10-05T10:00' });
    expect(cmp.rangeInvalid).toBe(true);
    cmp.submit();
    expect(spy).not.toHaveBeenCalled();
  });

  it('emits reset', () => {
    const spy = vi.fn();
    cmp.reset.subscribe(spy);
    cmp.clear();
    expect(spy).toHaveBeenCalled();
  });
});

describe('AuditEventDrawer', () => {
  let fixture: ComponentFixture<AuditEventDrawer>;
  let cmp: AuditEventDrawer;
  let service: {
    getPayload: ReturnType<typeof vi.fn>;
    getByCorrelation: ReturnType<typeof vi.fn>;
    classifyError: (e: unknown) => string;
    classifyPayloadError: (e: unknown) => string;
  };

  function create(canViewPayload: boolean, event: AuditEvent = baseEvent): void {
    fixture = TestBed.createComponent(AuditEventDrawer);
    cmp = fixture.componentInstance;
    cmp.event = event;
    cmp.canViewPayload = canViewPayload;
    fixture.detectChanges();
  }

  beforeEach(async () => {
    service = {
      getPayload: vi.fn().mockReturnValue(
        of({ requestBody: '{"a":1}', responseBody: 'x', requestBodyTruncated: true, responseBodyTruncated: false, requestBodySize: 99, requestHeaders: { A: 'b' } }),
      ),
      getByCorrelation: vi.fn().mockReturnValue(
        of([
          { ...baseEvent, id: 11, occurredAt: '2026-10-06T10:00:05Z' },
          { ...baseEvent, id: 10 },
        ]),
      ),
      classifyError: (e: unknown) => (e instanceof HttpErrorResponse && e.status === 403 ? 'forbidden' : 'failed'),
      classifyPayloadError: (e: unknown) =>
        e instanceof HttpErrorResponse && e.status === 403 ? 'forbidden' : e instanceof HttpErrorResponse && e.status === 404 ? 'notFound' : 'failed',
    };
    await TestBed.configureTestingModule({
      declarations: [AuditEventDrawer],
      imports: [CommonModule, TranslateModule.forRoot(), RouSharedLibModule],
      providers: [{ provide: AuditEventsService, useValue: service }],
    }).compileComponents();
  });

  it('shows pretty-printed payload with the truncated flag when privileged', () => {
    create(true, accessEvent());
    expect(service.getPayload).toHaveBeenCalledWith(10);
    expect(cmp.payloadState).toBe('ready');
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('"a": 1');
    expect(text).toContain('adminAuditEvents.drawer.truncated');
  });

  it('never requests or renders the payload without the privilege', () => {
    create(false);
    expect(service.getPayload).not.toHaveBeenCalled();
    expect(cmp.payloadState).toBe('hidden');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('adminAuditEvents.drawer.payloadSection');
  });

  it('shows a forbidden note instead of the payload on a 403', () => {
    service.getPayload.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    create(true, accessEvent());
    expect(cmp.payloadState).toBe('forbidden');
    expect(cmp.payload).toBeNull();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('"a": 1');
  });

  it('does not ask for a payload of an event type that never stores one', () => {
    create(true);
    expect(service.getPayload).not.toHaveBeenCalled();
    expect(cmp.payloadState).toBe('notCaptured');
  });

  it('lists related events oldest first as a timeline for communication events', () => {
    create(false);
    expect(service.getByCorrelation).toHaveBeenCalledWith('corr-1');
    expect(cmp.isTimeline).toBe(true);
    expect(cmp.related.map((r) => r.event.id)).toEqual([10, 11]);
    expect(cmp.related[0]).toMatchObject({ current: true, origin: 'nms', destination: 'twilio' });
  });

  it('emits when a related event is chosen and when closed', () => {
    create(false);
    const selected = vi.fn();
    const closed = vi.fn();
    cmp.selectEvent.subscribe(selected);
    cmp.closed.subscribe(closed);
    const buttons = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.ae-timeline__btn');
    buttons[1].click();
    expect(selected).toHaveBeenCalledWith(expect.objectContaining({ id: 11 }));
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.ae-back')!.click();
    expect(closed).toHaveBeenCalled();
  });
});
