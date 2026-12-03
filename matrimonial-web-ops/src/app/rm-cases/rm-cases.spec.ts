import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { StaffDirectoryService } from '../shared/services/staff-directory-service';
import { ToastService } from '../shared/services/toast-service';
import { RmCases } from './rm-cases';
import { RM_AUTO_ALLOCATE, RM_CASES_PRIVILEGES, RM_STAFF_PICKER_LIMIT, RM_STAFF_ROLE_CODE } from './rm-cases.constants';

describe('RmCases privilege gating', () => {
  let granted: Set<string>;
  let api: { get: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };
  let dialog: { open: ReturnType<typeof vi.fn> };
  let directory: { byRole: ReturnType<typeof vi.fn> };

  function create(): RmCases {
    const access = {
      can: (codes: string | readonly string[]) =>
        (Array.isArray(codes) ? codes : [codes as string]).some((code) => granted.has(code)),
    };
    TestBed.configureTestingModule({
      declarations: [RmCases],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: MatDialog, useValue: dialog },
        { provide: StaffDirectoryService, useValue: directory },
        { provide: AppDialogService, useValue: { confirm: vi.fn(() => of(null)) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
        { provide: RouPrivilegeAccessService, useValue: access },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    return TestBed.createComponent(RmCases).componentInstance;
  }

  beforeEach(() => {
    granted = new Set();
    api = {
      get: vi.fn(() => of({ content: [], last: true, totalElements: 0 })),
      put: vi.fn(() => of(undefined)),
    };
    dialog = { open: vi.fn() };
    directory = { byRole: vi.fn(() => of([])) };
  });

  afterEach(() => TestBed.resetTestingModule());

  it('does not ask UAM for staff without any privilege', () => {
    create().ngOnInit();
    expect(directory.byRole).not.toHaveBeenCalled();
  });

  it('does not ask UAM for staff with the assign privilege but no staff-directory privilege', () => {
    granted.add(RM_CASES_PRIVILEGES.assign);
    create().ngOnInit();
    expect(directory.byRole).not.toHaveBeenCalled();
  });

  it('does not ask UAM for staff with the staff-directory privilege but no assign privilege', () => {
    granted.add(RM_CASES_PRIVILEGES.staffDirectory);
    create().ngOnInit();
    expect(directory.byRole).not.toHaveBeenCalled();
  });

  it('asks UAM for the relationship-manager role when the user can assign and look staff up', () => {
    granted.add(RM_CASES_PRIVILEGES.assign).add(RM_CASES_PRIVILEGES.staffDirectory);
    create().ngOnInit();
    expect(directory.byRole).toHaveBeenCalledWith(RM_STAFF_ROLE_CODE, null, RM_STAFF_PICKER_LIMIT);
  });

  it('never calls the removed matrimony ops-user endpoint', () => {
    granted.add(RM_CASES_PRIVILEGES.assign).add(RM_CASES_PRIVILEGES.staffDirectory);
    create().ngOnInit();
    expect(api.get).not.toHaveBeenCalledWith('/ops/users', expect.anything());
  });

  it('falls back to an empty picker and the raw id when UAM cannot be reached', () => {
    granted.add(RM_CASES_PRIVILEGES.assign).add(RM_CASES_PRIVILEGES.staffDirectory);
    directory.byRole.mockReturnValue(throwError(() => new Error('down')));
    const component = create();
    component.ngOnInit();
    expect(component.staff).toEqual([]);
    expect(component.staffName('user-9')).toBe('user-9');
  });

  it('shows a person by name, then email, then id', () => {
    granted.add(RM_CASES_PRIVILEGES.assign).add(RM_CASES_PRIVILEGES.staffDirectory);
    directory.byRole.mockReturnValue(of([
      { id: 'u1', displayName: 'Asha Rao', email: 'asha@x.com' },
      { id: 'u2', displayName: '', email: 'ravi@x.com' },
    ]));
    const component = create();
    component.ngOnInit();
    expect(component.staffName('u1')).toBe('Asha Rao');
    expect(component.staffName('u2')).toBe('ravi@x.com');
    expect(component.staffName('nobody')).toBe('nobody');
  });

  it('refuses to assign without MATRIMONY_PROFILE_RM_ASSIGNMENT_UPDATE', () => {
    const component = create();
    component.assignProfileId = 'p1';
    component.assignProfile();
    expect(api.put).not.toHaveBeenCalled();
  });

  it('assigns when the privilege is held', () => {
    granted.add(RM_CASES_PRIVILEGES.assign);
    const component = create();
    component.assignProfileId = 'p1';
    component.assignProfile();
    expect(api.put).toHaveBeenCalledTimes(1);
  });

  it('asks for automatic allocation instead of naming a manager', () => {
    granted.add(RM_CASES_PRIVILEGES.assign);
    const component = create();
    component.assignProfileId = 'p1';
    component.assignToOpsUserId = RM_AUTO_ALLOCATE;
    component.assignProfile();
    expect(api.put).toHaveBeenCalledWith('/ops/profiles/p1/rm-assignment', { auto: true });
  });

  it('opens the notes dialog only with a note privilege, and hides the actions column otherwise', () => {
    const component = create();
    expect(component.canActOnRows).toBe(false);
    component.openNotes({ profileId: 'p1', profileFullName: 'A' } as never);
    expect(dialog.open).not.toHaveBeenCalled();

    granted.add(RM_CASES_PRIVILEGES.noteList);
    expect(component.canActOnRows).toBe(true);
    component.openNotes({ profileId: 'p1', profileFullName: 'A' } as never);
    expect(dialog.open).toHaveBeenCalledTimes(1);
  });
});
