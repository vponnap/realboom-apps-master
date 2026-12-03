import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { AuditLog } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AuditLogPage } from './audit-log';
import { AUDIT_ACTION_LABEL_KEYS, AUDIT_LOG_I18N, buildAuditLogColumns } from './audit-log.constants';

const LOG = {
  id: 'a1',
  action: 'PROFILE_APPROVED',
  entityType: 'PROFILE',
  entityId: 'p1',
  actorEmail: 'ops@x.com',
  details: 'ok',
  createdAt: '2026-01-05T15:20:00',
} as AuditLog;

describe('AuditLogPage', () => {
  let get: ReturnType<typeof vi.fn>;
  let fixture: ComponentFixture<AuditLogPage>;
  let page: AuditLogPage;
  let translate: TranslateService;

  beforeEach(() => {
    get = vi.fn().mockReturnValue(of({ content: [LOG], last: false, totalElements: 41 }));
    TestBed.configureTestingModule({
      declarations: [AuditLogPage],
      imports: [TranslateModule.forRoot()],
      providers: [{ provide: ApiService, useValue: { get } }],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    fixture = TestBed.createComponent(AuditLogPage);
    page = fixture.componentInstance;
  });

  it('loads the first page on init and exposes paging state', () => {
    fixture.detectChanges();
    expect(get).toHaveBeenCalledWith('/ops/audit-logs', { page: 0, size: 20 });
    expect(page.logs).toEqual([LOG]);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(41);
    expect(page.loading).toBe(false);
    expect(page.columns.map((c) => c.key)).toEqual(['action', 'entityType', 'actorEmail', 'details', 'createdAt']);
  });

  it('pages and resizes (size change goes back to the first page)', () => {
    fixture.detectChanges();
    page.goToPage(2);
    expect(get).toHaveBeenLastCalledWith('/ops/audit-logs', { page: 2, size: 20 });
    page.changeSize(50);
    expect(get).toHaveBeenLastCalledWith('/ops/audit-logs', { page: 0, size: 50 });
  });

  it('shows a translated error when the load fails', () => {
    get.mockReturnValue(throwError(() => new Error('down')));
    fixture.detectChanges();
    expect(page.errorMessage).toBe(`${AUDIT_LOG_I18N}errors.load`);
    expect(page.loading).toBe(false);
  });

  it('rebuilds column headings when the language changes and stops listening on destroy', () => {
    translate.setTranslation('en', { matrimonyOps: { auditLog: { columns: { action: 'Action' } } } });
    translate.use('en');
    fixture.detectChanges();
    expect(page.columns[0].label).toBe('Action');
    translate.setTranslation('en', { matrimonyOps: { auditLog: { columns: { action: 'Act' } } } });
    expect(page.columns[0].label).toBe('Act');
    fixture.destroy();
    translate.setTranslation('en', { matrimonyOps: { auditLog: { columns: { action: 'Later' } } } });
    expect(page.columns[0].label).toBe('Act');
  });
});

describe('audit log columns', () => {
  const t = (key: string) => `t(${key})`;
  const columns = buildAuditLogColumns(t);

  it('translates known action codes and shows unknown ones raw', () => {
    const render = columns[0].render!;
    expect(render(LOG)).toBe(`t(${AUDIT_ACTION_LABEL_KEYS['PROFILE_APPROVED']})`);
    expect(render({ ...LOG, action: 'SOMETHING_NEW' as never })).toBe('SOMETHING_NEW');
  });

  it('combines entity type and id, and formats the time', () => {
    expect(columns[1].render!(LOG)).toBe('PROFILE · p1');
    expect(columns[4].render!(LOG)).toBe('Jan 5, 2026, 3:20 PM');
  });
});
