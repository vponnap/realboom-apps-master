import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { PhotoVerificationQueueItem } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { PhotoVerification } from './photo-verification';
import { PHOTO_VERIFICATION_PRIVILEGES } from './photo-verification.constants';

const ITEM = (id: string) => ({ photoId: id, profileFullName: `Name ${id}` }) as PhotoVerificationQueueItem;
const NS = 'matrimonyOps.photoVerification.';

describe('PhotoVerification', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;

  function create(): PhotoVerification {
    TestBed.configureTestingModule({
      declarations: [PhotoVerification],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(PhotoVerification);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [ITEM('a'), ITEM('b')] })),
      post: vi.fn().mockReturnValue(of(undefined)),
    };
    confirm = vi.fn().mockReturnValue(of('blurry'));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the verification queue', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/photos/verification-queue', { size: 100 });
    expect(page.items.map((i) => i.photoId)).toEqual(['a', 'b']);
    expect(page.loading).toBe(false);
  });

  it('shows an empty queue when loading fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.items).toEqual([]);
    expect(page.loading).toBe(false);
  });

  it('verifies a photo, removes it from the queue and toasts', () => {
    const page = create();
    page.verify(ITEM('a'));
    expect(api.post).toHaveBeenCalledWith('/ops/photos/a/verify');
    expect(page.items.map((i) => i.photoId)).toEqual(['b']);
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.verified`);
    expect(page.actingOnPhotoId).toBeNull();
  });

  it('keeps the photo and toasts an error when verify fails', () => {
    const page = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.verify(ITEM('a'));
    expect(page.items).toHaveLength(2);
    expect(toast.error).toHaveBeenCalledWith(`${NS}toasts.verifyFailed`);
    expect(page.actingOnPhotoId).toBeNull();
  });

  it('rejects with the notes from the confirm dialog', () => {
    const page = create();
    page.reject(ITEM('b'));
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ destructive: true, withNotes: true, notesRequired: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/photos/b/reject', { notes: 'blurry' });
    expect(page.items.map((i) => i.photoId)).toEqual(['a']);
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.rejected`);
  });

  it('does nothing when the reject dialog is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const page = create();
    page.reject(ITEM('b'));
    expect(api.post).not.toHaveBeenCalled();
  });

  it('toasts an error when reject fails', () => {
    const page = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.reject(ITEM('b'));
    expect(toast.error).toHaveBeenCalledWith(`${NS}toasts.rejectFailed`);
    expect(page.items).toHaveLength(2);
    expect(page.actingOnPhotoId).toBeNull();
  });

  it('blocks verify and reject without their privileges', () => {
    privileges.granted = new Set();
    const page = create();
    page.verify(ITEM('a'));
    page.reject(ITEM('a'));
    expect(api.post).not.toHaveBeenCalled();
    expect(confirm).not.toHaveBeenCalled();
  });

  it('allows only the action the user holds the privilege for', () => {
    privileges.granted = new Set([PHOTO_VERIFICATION_PRIVILEGES.verify]);
    const page = create();
    page.reject(ITEM('a'));
    expect(confirm).not.toHaveBeenCalled();
    page.verify(ITEM('a'));
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it('ignores a second action while one is in flight', () => {
    const page = create();
    page.actingOnPhotoId = 'a';
    page.verify(ITEM('b'));
    page.reject(ITEM('b'));
    expect(api.post).not.toHaveBeenCalled();
  });
});
