import { describe, expect, it } from 'vitest';
import { AuditEvent } from '../audit-events/audit-events.models';
import {
  actionFilter,
  actionOf,
  headerRows,
  payloadStateForStatus,
  prettyBody,
  resultOf,
  toAuditLog,
  withPayload,
} from './audit-event.mapper';

const access: AuditEvent = {
  id: 7,
  eventId: 'evt-7',
  eventType: 'ACCESS',
  occurredAt: '2026-10-07T01:36:03Z',
  sourceService: 'api-gateway',
  userId: 'b7ddf33d-8312-4e17-9a03-f03274ebe31b',
  userType: 'STAFF',
  role: 'SUPER_ADMIN',
  feature: 'nms',
  method: 'POST',
  path: '/api/v1/nms/notify',
  statusCode: 500,
  outcome: 'FAILURE',
  durationMs: 41,
  correlationId: 'corr-1',
  ipAddress: '10.0.0.0',
  appChannel: 'ADMIN_WEB',
};

const documentEvent: AuditEvent = {
  id: 301,
  eventType: 'DOMAIN',
  occurredAt: '2026-10-07T02:00:00Z',
  sourceService: 'rider-dms',
  feature: 'dms',
  module: 'DOCUMENTS',
  outcome: 'FAILURE',
  subjectType: 'DOCUMENT',
  subjectId: 'doc-1',
  reasonCode: 'FILE_TOO_LARGE',
  details: { action: 'UPLOAD_REJECTED', documentType: 'PAN_CARD', storageProvider: 'S3' },
};

const communication: AuditEvent = {
  id: 231,
  eventType: 'COMMUNICATION',
  occurredAt: '2026-10-07T01:36:20Z',
  sourceService: 'rider-nms',
  userType: 'ANONYMOUS',
  outcome: 'FAILURE',
  details: { channel: 'FCM_PUSH', templateCode: 'TEST_NOTIFICATION', errorCode: 'CIRCUIT_OPEN', failureReason: 'Provider circuit open' },
};

describe('audit event mapper', () => {
  it('maps an access event onto the classic log columns', () => {
    const log = toAuditLog(access);
    expect(log.id).toBe('7');
    expect(log.action).toBe('create · nms');
    expect(log.httpMethod).toBe('POST');
    expect(log.endpoint).toBe('/api/v1/nms/notify');
    expect(log.adminRole).toBe('SUPER_ADMIN');
    expect(log.adminUserId).toBe('b7ddf33d-8312-4e17-9a03-f03274ebe31b');
    expect(log.result).toBe('failed');
    expect(log.success).toBe(false);
    expect(log.errorCode).toBe('500');
    expect(log.payloadState).toBe('loading');
  });

  it('shows a system event as having no actor and no payload to load', () => {
    const log = toAuditLog(communication);
    expect(log.adminUserId).toBeNull();
    expect(log.action).toBe('notify · FCM_PUSH · TEST_NOTIFICATION');
    expect(log.errorCode).toBe('CIRCUIT_OPEN');
    expect(log.payloadState).toBe('unsupported');
  });

  it('derives the result badge from the outcome', () => {
    expect(resultOf({ ...access, outcome: 'SUCCESS' })).toBe('success');
    expect(resultOf({ ...access, outcome: 'DENIED' })).toBe('denied');
    expect(resultOf({ ...access, outcome: null })).toBe('success');
  });

  it('labels each event type', () => {
    expect(actionOf({ ...access, method: 'GET', feature: 'dms' })).toBe('view · dms');
    expect(actionOf({ ...access, method: 'DELETE', feature: undefined })).toBe('delete');
    expect(actionOf({ id: 1, eventType: 'PAYMENT_GATEWAY', occurredAt: 'x', details: { gateway: 'RAZORPAY', operation: 'REFUND' } }))
      .toBe('payment · RAZORPAY REFUND');
    expect(actionOf({ id: 2, eventType: 'SCREEN_VIEW', occurredAt: 'x', screenKey: 'rides.active' })).toBe('screen · rides.active');
  });

  it('maps the action dropdown to a method or a path fragment', () => {
    expect(actionFilter('create')).toEqual({ method: 'POST', path: '' });
    expect(actionFilter('delete')).toEqual({ method: 'DELETE', path: '' });
    expect(actionFilter('login')).toEqual({ method: '', path: 'login' });
    expect(actionFilter('')).toEqual({ method: '', path: '' });
  });

  it('copies a stored payload onto the log and marks it loaded', () => {
    const log = withPayload(toAuditLog(access), {
      requestHeaders: { 'content-type': 'application/json', authorization: '***' },
      responseHeaders: { 'content-type': 'application/json' },
      requestBody: '{"a":1}',
      responseBody: '{"ok":false}',
      requestBodyTruncated: false,
      responseBodyTruncated: true,
      bodyContentType: 'application/json',
    });
    expect(log.payloadState).toBe('loaded');
    expect(log.requestHeaders?.['authorization']).toBe('***');
    expect(log.responseBodyTruncated).toBe(true);
  });

  it('maps a failed payload call to the section state', () => {
    expect(payloadStateForStatus(403)).toBe('forbidden');
    expect(payloadStateForStatus(401)).toBe('forbidden');
    expect(payloadStateForStatus(404)).toBe('none');
    expect(payloadStateForStatus(500)).toBe('error');
    expect(payloadStateForStatus(0)).toBe('error');
  });

  it('pretty-prints JSON bodies and leaves other text alone', () => {
    expect(prettyBody('{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(prettyBody('plain text')).toBe('plain text');
    expect(prettyBody(null)).toBe('');
  });

  it('lists headers sorted by name', () => {
    expect(headerRows({ b: '2', a: '1' })).toEqual([{ name: 'a', value: '1' }, { name: 'b', value: '2' }]);
    expect(headerRows(null)).toEqual([]);
  });

  it('shows a document event by its action, document type, subject id and reason code', () => {
    const log = toAuditLog(documentEvent);
    expect(log.action).toBe('UPLOAD_REJECTED');
    expect(log.resourceType).toBe('PAN_CARD');
    expect(log.resourceId).toBe('doc-1');
    expect(log.errorCode).toBe('FILE_TOO_LARGE');
    expect(log.result).toBe('failed');
  });
});
