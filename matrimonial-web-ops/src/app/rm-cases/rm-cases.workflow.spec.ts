import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { RmAssignment } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { StaffDirectoryService } from '../shared/services/staff-directory-service';
import { ToastService } from '../shared/services/toast-service';
import { RmNotesDialog } from './rm-notes-dialog/rm-notes-dialog';
import { RmCases } from './rm-cases';
import { RM_AUTO_ALLOCATE, RM_CASES_TEXT_KEYS, createRmCasesColumns } from './rm-cases.constants';

const CASE = { profileId: 'p1', profileFullName: 'Asha', opsUserId: 'u1', assignedAt: '2026-01-05T10:00:00', updatedAt: '2026-01-06T11:30:00' } as RmAssignment;

describe('RmCases workflows', () => {
  let api: { get: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };
  let dialog: { open: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(): { page: RmCases; destroy: () => void } {
    TestBed.configureTestingModule({
      declarations: [RmCases],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: MatDialog, useValue: dialog },
        { provide: StaffDirectoryService, useValue: { byRole: vi.fn(() => of([{ id: 'u2', displayName: 'Ravi', email: 'r@x.com' }])) } },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(RmCases);
    fixture.detectChanges();
    return { page: fixture.componentInstance, destroy: () => fixture.destroy() };
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [CASE], last: false, totalElements: 14 })),
      put: vi.fn().mockReturnValue(of({})),
    };
    dialog = { open: vi.fn() };
    confirm = vi.fn().mockReturnValue(of(''));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads my cases and the staff picker for an assigner', () => {
    const { page } = create();
    expect(api.get).toHaveBeenCalledWith('/ops/rm-assignments/mine', { page: 0, size: 10 });
    expect(page.cases).toEqual([CASE]);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(14);
    expect(page.staff).toHaveLength(1);
    expect(page.columns).toHaveLength(3);
  });

  it('shows a translated error when the load fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const { page } = create();
    expect(page.errorMessage).toBe(RM_CASES_TEXT_KEYS.loadFailed);
    expect(page.loading).toBe(false);
  });

  it('pages and resizes', () => {
    const { page } = create();
    page.goToPage(2);
    expect(api.get).toHaveBeenLastCalledWith('/ops/rm-assignments/mine', { page: 2, size: 10 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/ops/rm-assignments/mine', { page: 0, size: 50 });
  });

  it('assigns to myself by default, with an empty body', () => {
    const { page } = create();
    page.assignProfileId = ' p9 ';
    page.assignProfile();
    expect(api.put).toHaveBeenCalledWith('/ops/profiles/p9/rm-assignment', {});
    expect(toast.success).toHaveBeenCalledWith(RM_CASES_TEXT_KEYS.assigned);
    expect(page.assignProfileId).toBe('');
    expect(page.assigning).toBe(false);
  });

  it('assigns to a chosen manager, and reports automatic allocation separately', () => {
    const { page } = create();
    page.assignProfileId = 'p9';
    page.assignToOpsUserId = 'u2';
    page.assignProfile();
    expect(api.put).toHaveBeenLastCalledWith('/ops/profiles/p9/rm-assignment', { opsUserId: 'u2' });
    page.assignProfileId = 'p9';
    page.assignToOpsUserId = RM_AUTO_ALLOCATE;
    page.assignProfile();
    expect(toast.success).toHaveBeenLastCalledWith(RM_CASES_TEXT_KEYS.autoRequested);
  });

  it('toasts when assigning fails and ignores a blank profile id', () => {
    const { page } = create();
    page.assignProfile();
    expect(api.put).not.toHaveBeenCalled();
    page.assignProfileId = 'p9';
    api.put.mockReturnValue(throwError(() => new Error('x')));
    page.assignProfile();
    expect(toast.error).toHaveBeenCalledWith(RM_CASES_TEXT_KEYS.assignFailed);
    expect(page.assigning).toBe(false);
  });

  it('reassigns after confirmation using the staff name', () => {
    const { page } = create();
    page.reassign(CASE, 'u2');
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ icon: 'bi-arrow-left-right' }));
    expect(api.put).toHaveBeenCalledWith('/ops/profiles/p1/rm-assignment', { opsUserId: 'u2' });
    expect(toast.success).toHaveBeenCalledWith(RM_CASES_TEXT_KEYS.reassigned);
    expect(page.reassigningProfileId).toBeNull();
  });

  it('does not reassign to the current manager, to nobody, when cancelled, or without privilege', () => {
    const { page } = create();
    page.reassign(CASE, 'u1');
    page.reassign(CASE, '');
    expect(confirm).not.toHaveBeenCalled();
    confirm.mockReturnValue(of(null));
    page.reassign(CASE, 'u2');
    expect(api.put).not.toHaveBeenCalled();
    privileges.granted = new Set();
    confirm.mockClear();
    page.reassign(CASE, 'u2');
    expect(confirm).not.toHaveBeenCalled();
  });

  it('toasts when reassigning fails', () => {
    const { page } = create();
    api.put.mockReturnValue(throwError(() => new Error('x')));
    page.reassign(CASE, 'u2');
    expect(toast.error).toHaveBeenCalledWith(RM_CASES_TEXT_KEYS.reassignFailed);
    expect(page.reassigningProfileId).toBeNull();
  });

  it('reassigns from the row picker and resets the picker', () => {
    const { page } = create();
    const select = { value: 'u2' } as HTMLSelectElement;
    page.onReassignPicked(CASE, { target: select } as unknown as Event);
    expect(select.value).toBe('');
    expect(api.put).toHaveBeenCalledWith('/ops/profiles/p1/rm-assignment', { opsUserId: 'u2' });
  });

  it('opens the notes dialog with the profile', () => {
    const { page } = create();
    page.openNotes(CASE);
    expect(dialog.open).toHaveBeenCalledWith(RmNotesDialog, expect.objectContaining({ data: { profileId: 'p1', profileFullName: 'Asha' } }));
  });

  it('rebuilds the headings on a language change and stops after destroy', () => {
    const { page, destroy } = create();
    translate.setTranslation('en', { matrimonyOps: { rmCases: { columns: { profile: 'Profile' } } } });
    expect(page.columns[0].label).toBe('Profile');
    destroy();
    translate.setTranslation('en', { matrimonyOps: { rmCases: { columns: { profile: 'Later' } } } });
    expect(page.columns[0].label).toBe('Profile');
  });
});

describe('rm case columns', () => {
  it('formats assigned date and last update', () => {
    const columns = createRmCasesColumns((key) => key);
    expect(columns[1].render!(CASE)).toBe('Jan 5, 2026');
    expect(columns[2].render!(CASE)).toBe('Jan 6, 2026, 11:30 AM');
  });
});
