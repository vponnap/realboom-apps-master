import { buildAuditDetailCards, auditDetailLabel } from './audit-events.detail';
import {
  auditActor,
  auditBodyView,
  auditCellRaw,
  auditDetail,
  auditHeaderEntries,
  auditHeaderLines,
  auditHumanize,
  auditLabelKey,
  auditPayloadView,
  auditPrettyBody,
  auditResultNote,
  auditRowModel,
  auditShortId,
  auditSortByTime,
  auditSource,
  auditSummary,
} from './audit-events.format';
import { AuditColumn, AuditEvent } from './audit-events.models';

const ev = (over: Partial<AuditEvent> = {}): AuditEvent => ({ id: 1, eventType: 'DOMAIN', occurredAt: '2026-01-01T00:00:00Z', ...over });

describe('audit-events format helpers', () => {
  it('reads the first non-empty detail', () => {
    expect(auditDetail(ev({ details: { a: '', b: 'x' } }), 'a', 'b')).toBe('x');
    expect(auditDetail(ev(), 'a')).toBe('');
  });

  it('humanises keys', () => {
    expect(auditHumanize('failureReason')).toBe('Failure reason');
    expect(auditHumanize('SUPER_ADMIN')).toBe('Super admin');
    expect(auditHumanize('HTTPServer')).toBe('Http server');
    expect(auditHumanize(null)).toBe('');
  });

  it('shortens ids', () => {
    expect(auditShortId('abcdefghijkl')).toBe('abcdefgh');
    expect(auditShortId(undefined)).toBe('');
  });

  it('names the actor: system, staff with and without role, other types', () => {
    expect(auditActor(ev()).labelKey).toBe('adminAuditEvents.userTypes.SYSTEM');
    expect(auditActor(ev({ userType: 'service' })).labelKey).toBe('adminAuditEvents.userTypes.SYSTEM');
    expect(auditActor(ev({ userId: 'u1', role: 'SUPER_ADMIN' }))).toMatchObject({ labelKey: null, text: 'Super admin', fullId: 'u1' });
    expect(auditActor(ev({ userId: 'u1', userType: 'STAFF', roles: ['MANAGER'] })).text).toBe('Manager');
    expect(auditActor(ev({ userId: 'u1', userType: 'STAFF' })).labelKey).toBe('adminAuditEvents.userTypes.STAFF');
    expect(auditActor(ev({ userId: 'u1', userType: 'driver' })).labelKey).toBe('adminAuditEvents.userTypes.DRIVER');
    expect(auditActor(ev({ userId: 'u1', userType: 'ALIEN_KIND' }))).toMatchObject({ labelKey: null, text: 'Alien kind' });
    expect(auditActor(ev({ userType: 'CUSTOMER' })).labelKey).toBe('adminAuditEvents.userTypes.CUSTOMER');
  });

  it('picks the source from channel, service or nothing', () => {
    expect(auditSource(ev({ appChannel: 'WEB' })).labelKey).toBe('adminAuditEvents.channels.WEB');
    expect(auditSource(ev({ appChannel: 'OTHER' })).text).toBe('OTHER');
    expect(auditSource(ev({ sourceService: 'nms' })).text).toBe('nms');
    expect(auditSource(ev())).toEqual({ labelKey: null, text: '' });
  });

  it('summarises each event type', () => {
    expect(auditSummary(ev({ eventType: 'ACCESS', method: 'GET', path: '/x', feature: 'f' }))).toEqual({ method: 'GET', primary: '/x', secondary: 'f', mono: true });
    expect(auditSummary(ev({ eventType: 'ACCESS' }))).toMatchObject({ method: '', primary: '', secondary: '' });
    expect(auditSummary(ev({ eventType: 'COMMUNICATION', details: { eventCode: 'E', notificationChannel: 'sms', provider: 'p' } }))).toMatchObject({ primary: 'E', secondary: 'sms · p' });
    expect(auditSummary(ev({ eventType: 'COMMUNICATION' })).primary).toBe('Communication');
    expect(auditSummary(ev({ eventType: 'PAYMENT_GATEWAY', details: { gateway: 'g', operation: 'o', paymentId: 'p1' } }))).toMatchObject({ primary: 'g · o', secondary: 'p1', mono: false });
    expect(auditSummary(ev({ eventType: 'PAYMENT_GATEWAY' })).primary).toBe('Payment gateway');
    expect(auditSummary(ev({ eventType: 'SCREEN_VIEW', screenKey: 'k', module: 'm' }))).toMatchObject({ primary: 'k', secondary: 'm' });
    expect(auditSummary(ev({ eventType: 'SCREEN_VIEW' })).primary).toBe('');
    expect(auditSummary(ev({ details: { action: 'approve' }, method: 'POST' }))).toMatchObject({ primary: 'approve', method: 'POST' });
    expect(auditSummary(ev({ path: '/p' })).primary).toBe('/p');
    expect(auditSummary(ev({ screenKey: 's' })).primary).toBe('s');
    expect(auditSummary(ev()).primary).toBe('Domain');
  });

  it('derives the result note', () => {
    expect(auditResultNote(ev({ eventType: 'ACCESS', statusCode: 404 }))).toBe('404');
    expect(auditResultNote(ev({ eventType: 'ACCESS' }))).toBe('');
    expect(auditResultNote(ev())).toBe('');
    expect(auditResultNote(ev({ outcome: 'SUCCESS' }))).toBe('');
    expect(auditResultNote(ev({ outcome: 'FAILURE', details: { failureReason: 'boom' } }))).toBe('boom');
    expect(auditResultNote(ev({ outcome: 'DENIED', statusCode: 403 }))).toBe('403');
    expect(auditResultNote(ev({ outcome: 'FAILURE' }))).toBe('');
  });

  it('builds a row model with the failed flag', () => {
    expect(auditRowModel(ev({ outcome: 'FAILURE' })).failed).toBe(true);
    expect(auditRowModel(ev({ outcome: 'DENIED' })).failed).toBe(false);
  });

  it('reads raw cell values from event or details, skipping empties and joining arrays', () => {
    const col = (source: 'event' | 'details', keys: string[]): AuditColumn => ({ id: 'x', labelKey: 'l', source, keys, type: 'text' });
    expect(auditCellRaw(ev({ details: { a: '', b: 'B' } }), col('details', ['a', 'b']))).toBe('B');
    expect(auditCellRaw(ev({ roles: ['A', 'B'] }), col('event', ['roles']))).toBe('A, B');
    expect(auditCellRaw(ev({ roles: [], role: 'R' }), col('event', ['roles', 'role']))).toBe('R');
    expect(auditCellRaw(ev({ statusCode: 200 }), col('event', ['missing', 'statusCode']))).toBe('200');
    expect(auditCellRaw(ev(), col('details', ['a']))).toBe('');
  });

  it('looks up label keys only for known codes', () => {
    expect(auditLabelKey({ A: 'k' }, 'A')).toBe('k');
    expect(auditLabelKey({ A: 'k' }, 'toString')).toBeNull();
    expect(auditLabelKey({ A: 'k' }, null)).toBeNull();
  });

  it('pretty-prints bodies and headers', () => {
    expect(auditPrettyBody('{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(auditPrettyBody('{cut')).toBe('{cut');
    expect(auditPrettyBody(null)).toBe('');
    expect(auditHeaderLines({ A: '1', B: '2' })).toBe('A: 1\nB: 2');
    expect(auditHeaderLines(null)).toBe('');
    expect(auditHeaderEntries(undefined)).toEqual([]);
    expect(auditHeaderEntries({ A: '1' })).toEqual([['A', '1']]);
  });

  it('sorts by time without mutating', () => {
    const list = [ev({ id: 1, occurredAt: '2026-01-02T00:00:00Z' }), ev({ id: 2, occurredAt: '2026-01-01T00:00:00Z' })];
    expect(auditSortByTime(list, 'asc').map((e) => e.id)).toEqual([2, 1]);
    expect(auditSortByTime(list, 'desc').map((e) => e.id)).toEqual([1, 2]);
    expect(list.map((e) => e.id)).toEqual([1, 2]);
  });

  it('marks long bodies and keeps the truncation flag and size', () => {
    expect(auditBodyView(null, false, undefined)).toMatchObject({ text: '', long: false, truncated: false, size: null });
    expect(auditBodyView('x'.repeat(1300), true, 5)).toMatchObject({ long: true, truncated: true, size: 5 });
    expect(auditBodyView(JSON.stringify(Array.from({ length: 30 }, (_, i) => i)), false, 0).long).toBe(true);
    expect(auditBodyView('short', undefined as unknown as boolean, null).truncated).toBe(false);
  });

  it('shapes a payload for display with defaults', () => {
    const view = auditPayloadView({ requestBodyTruncated: false, responseBodyTruncated: false });
    expect(view.contentType).toBe('');
    expect(view.requestHeaders).toEqual([]);
    expect(view.responseBody.text).toBe('');
    const full = auditPayloadView({ bodyContentType: 'json', requestHeaders: { A: '1' }, responseHeaders: { B: '2' }, requestBody: '{}', responseBody: '[]', requestBodyTruncated: true, responseBodyTruncated: false, requestBodySize: 2, responseBodySize: 2 });
    expect(full.contentType).toBe('json');
    expect(full.requestBody.truncated).toBe(true);
    expect(full.responseHeaders).toEqual([['B', '2']]);
  });
});

describe('audit-events detail cards', () => {
  it('labels known keys by translation key and unknown keys humanised', () => {
    expect(auditDetailLabel('provider')).toEqual({ labelKey: 'adminAuditEvents.detailKeys.provider', label: '' });
    expect(auditDetailLabel('someOddKey')).toEqual({ labelKey: null, label: 'Some odd key' });
    expect(auditDetailLabel('toString').labelKey).toBeNull();
  });

  it('builds access cards with caller, identifiers and chips', () => {
    const cards = buildAuditDetailCards(ev({
      eventType: 'ACCESS', method: 'GET', path: '/x', outcome: 'DENIED', durationMs: 12, userId: 'u1', userType: 'staff', privilegeIds: [1, 2], roles: ['A'],
      correlationId: 'c1', details: { denyReason: 'no', zzz: 'extra', empty: '' },
    }));
    expect(cards.map((c) => c.id)).toEqual(['request', 'caller', 'identifiers', 'additional']);
    const request = cards[0];
    expect(request.rows.find((r) => r.labelKey === 'adminAuditEvents.drawer.fields.outcome')).toMatchObject({ valueKey: 'adminAuditEvents.outcomes.DENIED', chipClass: 'wk-chip--warning' });
    expect(request.rows.find((r) => r.labelKey === 'adminAuditEvents.drawer.fields.privilegeIds')!.value).toBe('1, 2');
    expect(request.rows.find((r) => r.labelKey === 'adminAuditEvents.detailKeys.denyReason')!.value).toBe('no');
    expect(cards[1].rows.find((r) => r.labelKey === 'adminAuditEvents.drawer.fields.userType')).toMatchObject({ value: 'STAFF', valueKey: 'adminAuditEvents.userTypes.STAFF' });
    expect(cards[2].rows.find((r) => r.action === 'related')!.value).toBe('c1');
    expect(cards[3].rows).toEqual([{ labelKey: null, label: 'Zzz', value: 'extra', valueKey: null, type: 'text', chipClass: '', action: null }]);
  });

  it('shows outcomes without a label key as neutral chips', () => {
    const cards = buildAuditDetailCards(ev({ eventType: 'ACCESS', outcome: 'WEIRD' }));
    expect(cards[0].rows.find((r) => r.type === 'outcome')).toMatchObject({ valueKey: null, chipClass: 'wk-chip--neutral' });
  });

  it('system events with no user id read as System and humanise unknown user types', () => {
    const system = buildAuditDetailCards(ev({ eventType: 'SCREEN_VIEW', screenKey: 'k', userType: 'SERVICE' }));
    expect(system.find((c) => c.id === 'screen')).toBeDefined();
    expect(system.find((c) => c.id === 'caller')!.rows[0]).toMatchObject({ value: 'SYSTEM', valueKey: 'adminAuditEvents.userTypes.SYSTEM' });
    const alien = buildAuditDetailCards(ev({ userId: 'u', userType: 'ALIEN_KIND' }));
    expect(alien.find((c) => c.id === 'caller')!.rows[0]).toMatchObject({ value: 'Alien kind', valueKey: null });
    const missingType = buildAuditDetailCards(ev({ userId: 'u' }));
    expect(missingType.find((c) => c.id === 'caller')!.rows.find((r) => r.labelKey === 'adminAuditEvents.drawer.fields.userId')).toBeDefined();
  });

  it('highlights failure details on a failed communication and keeps them as rows otherwise', () => {
    const failed = buildAuditDetailCards(ev({ eventType: 'COMMUNICATION', outcome: 'FAILURE', details: { channel: 'sms', status: 'FAILED', failureReason: 'bounce', errorCode: 'E1' } }));
    const delivery = failed.find((c) => c.id === 'delivery')!;
    expect(delivery.note!.items.map((i) => i.value)).toEqual(['E1', 'bounce']);
    expect(delivery.note!.headingKey).toBe('adminAuditEvents.detail.cards.deliveryFailed');
    expect(delivery.rows.find((r) => r.type === 'status')).toMatchObject({ chipClass: 'wk-chip--danger' });
    const ok = buildAuditDetailCards(ev({ eventType: 'COMMUNICATION', outcome: 'SUCCESS', details: { status: 'weird', failureReason: 'r' } }));
    const okDelivery = ok.find((c) => c.id === 'delivery')!;
    expect(okDelivery.note).toBeNull();
    expect(okDelivery.rows.find((r) => r.type === 'status')!.chipClass).toBe('wk-chip--neutral');
    expect(ok.find((c) => c.id === 'caller')).toBeUndefined();
  });

  it('formats bool details for payment events and drops empty cards', () => {
    const yes = buildAuditDetailCards(ev({ eventType: 'PAYMENT_GATEWAY', details: { signatureValid: 'TRUE' } }));
    expect(yes.find((c) => c.id === 'gateway')!.rows[0]).toMatchObject({ valueKey: 'adminAuditEvents.detail.yes' });
    const no = buildAuditDetailCards(ev({ eventType: 'PAYMENT_GATEWAY', details: { signatureValid: 'false' } }));
    expect(no.find((c) => c.id === 'gateway')!.rows[0]).toMatchObject({ valueKey: 'adminAuditEvents.detail.no' });
    const empty = buildAuditDetailCards(ev({ eventType: 'PAYMENT_GATEWAY' }));
    expect(empty.find((c) => c.id === 'gateway')).toBeUndefined();
  });

  it('falls back to the domain cards for unknown event types', () => {
    const cards = buildAuditDetailCards(ev({ eventType: 'MYSTERY', method: 'POST' }));
    expect(cards.some((c) => c.id === 'action')).toBe(true);
  });

  it('shows a failure note even when only highlighted rows exist', () => {
    const cards = buildAuditDetailCards(ev({ eventType: 'PAYMENT_GATEWAY', outcome: 'FAILURE', details: { errorClass: 'X' } }));
    const gateway = cards.find((c) => c.id === 'gateway')!;
    expect(gateway.rows.every((r) => r.type !== 'text' || r.value !== 'X')).toBe(true);
    expect(gateway.note!.items[0].value).toBe('X');
  });
});
