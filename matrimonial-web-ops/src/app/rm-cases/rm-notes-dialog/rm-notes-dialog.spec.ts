import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../../testing/privileges';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { RM_CASES_PRIVILEGES } from '../rm-cases.constants';
import { RmNotesDialog } from './rm-notes-dialog';
import { RM_NOTES_TOAST_KEYS } from './rm-notes-dialog.constants';

describe('RmNotesDialog', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let ref: { close: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;

  function create(): RmNotesDialog {
    TestBed.configureTestingModule({
      declarations: [RmNotesDialog],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: { profileId: 'p1', profileFullName: 'Asha' } },
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(RmNotesDialog);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [{ id: 'n1', note: 'Called' }] })),
      post: vi.fn().mockReturnValue(of({})),
    };
    toast = { success: vi.fn(), error: vi.fn() };
    ref = { close: vi.fn() };
  });

  it('loads the notes of the profile', () => {
    const dialog = create();
    expect(api.get).toHaveBeenCalledWith('/ops/profiles/p1/rm-notes', { size: 100 });
    expect(dialog.notes).toHaveLength(1);
    expect(dialog.loading).toBe(false);
  });

  it('does not request notes without the list privilege', () => {
    privileges.granted = new Set([RM_CASES_PRIVILEGES.noteCreate]);
    const dialog = create();
    expect(dialog.canList).toBe(false);
    expect(api.get).not.toHaveBeenCalled();
    expect(dialog.loading).toBe(false);
  });

  it('stops loading when the request fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const dialog = create();
    expect(dialog.notes).toEqual([]);
    expect(dialog.loading).toBe(false);
  });

  it('adds a trimmed note, clears the draft, toasts and reloads', () => {
    const dialog = create();
    dialog.draft = '  Spoke to family  ';
    dialog.addNote();
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/p1/rm-notes', { note: 'Spoke to family' });
    expect(dialog.draft).toBe('');
    expect(dialog.saving).toBe(false);
    expect(toast.success).toHaveBeenCalledWith(RM_NOTES_TOAST_KEYS.added);
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  it('keeps the draft and toasts when adding fails', () => {
    const dialog = create();
    dialog.draft = 'Note';
    api.post.mockReturnValue(throwError(() => new Error('x')));
    dialog.addNote();
    expect(toast.error).toHaveBeenCalledWith(RM_NOTES_TOAST_KEYS.addFailed);
    expect(dialog.draft).toBe('Note');
    expect(dialog.saving).toBe(false);
  });

  it('ignores a blank draft and a user without the create privilege', () => {
    const dialog = create();
    dialog.draft = '   ';
    dialog.addNote();
    expect(api.post).not.toHaveBeenCalled();
    TestBed.resetTestingModule();
    privileges.granted = new Set([RM_CASES_PRIVILEGES.noteList]);
    const readOnly = create();
    readOnly.draft = 'x';
    readOnly.addNote();
    expect(readOnly.canCreate).toBe(false);
    expect(api.post).not.toHaveBeenCalled();
  });

  it('closes the dialog', () => {
    create().close();
    expect(ref.close).toHaveBeenCalled();
  });
});
