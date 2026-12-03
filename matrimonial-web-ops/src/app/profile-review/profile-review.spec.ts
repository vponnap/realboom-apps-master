import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { OpsProfile } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ProfileSearchService } from '../shared/services/profile-search-service';
import { ToastService } from '../shared/services/toast-service';
import { ProfileDetailDialog } from './profile-detail-dialog/profile-detail-dialog';
import { ProfileReview } from './profile-review';
import {
  PROFILE_REVIEW_NS,
  PROFILE_REVIEW_PRIVILEGES,
  PROFILE_REVIEW_TOAST_KEYS,
  createProfileReviewColumns,
  translateCode,
} from './profile-review.constants';

const PROFILE = (id: string, extra: Partial<OpsProfile> = {}) =>
  ({
    id,
    fullName: `Name ${id}`,
    gender: 'FEMALE',
    dateOfBirth: '1996-01-01',
    city: 'Hyderabad',
    state: 'TS',
    community: 'Kamma',
    reviewStatus: 'PENDING_REVIEW',
    ...extra,
  }) as OpsProfile;

describe('ProfileReview', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let search: { profiles: ReturnType<typeof vi.fn> };
  let dialog: { open: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;
  let closed: Subject<boolean>;
  const event = () => ({ stopPropagation: vi.fn() }) as unknown as Event;

  function create() {
    TestBed.configureTestingModule({
      declarations: [ProfileReview],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ProfileSearchService, useValue: search },
        { provide: MatDialog, useValue: dialog },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(ProfileReview);
    fixture.detectChanges();
    return { page: fixture.componentInstance, fixture };
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    closed = new Subject<boolean>();
    api = { get: vi.fn().mockReturnValue(of(PROFILE('full'))), post: vi.fn().mockReturnValue(of({})) };
    search = { profiles: vi.fn().mockReturnValue(of({ content: [PROFILE('a')], last: false, totalElements: 30 })) };
    dialog = { open: vi.fn().mockReturnValue({ afterClosed: () => closed }) };
    confirm = vi.fn().mockReturnValue(of('notes'));
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the pending queue from the search index', () => {
    const { page } = create();
    expect(search.profiles).toHaveBeenCalledWith('PENDING_REVIEW', 0, 20);
    expect(page.profiles).toHaveLength(1);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(30);
    expect(page.columns).toHaveLength(5);
  });

  it('falls back to the matrimony queue endpoint when the index fails', () => {
    search.profiles.mockReturnValue(throwError(() => new Error('index down')));
    api.get.mockReturnValue(of({ content: [PROFILE('b')], last: true, totalElements: 1 }));
    const { page } = create();
    expect(api.get).toHaveBeenCalledWith('/ops/profiles/review-queue', { status: 'PENDING_REVIEW', page: 0, size: 20 });
    expect(page.profiles[0].id).toBe('b');
    expect(page.hasMore).toBe(false);
  });

  it('shows a translated error when both sources fail', () => {
    search.profiles.mockReturnValue(throwError(() => new Error('x')));
    api.get.mockReturnValue(throwError(() => new Error('y')));
    const { page } = create();
    expect(page.errorMessage).toBe(`${PROFILE_REVIEW_NS}.loadFailed`);
    expect(page.loading).toBe(false);
  });

  it('switches tabs (all drops the status filter), pages and resizes', () => {
    const { page } = create();
    page.setTab('pending');
    expect(search.profiles).toHaveBeenCalledTimes(1);
    page.page = 3;
    page.setTab('all');
    expect(search.profiles).toHaveBeenLastCalledWith(undefined, 0, 20);
    page.goToPage(2);
    expect(search.profiles).toHaveBeenLastCalledWith(undefined, 2, 20);
    page.changeSize(50);
    expect(search.profiles).toHaveBeenLastCalledWith(undefined, 0, 50);
  });

  it('opens the detail dialog with the full profile and reloads only when something changed', () => {
    const { page } = create();
    page.openDetail(PROFILE('a'));
    expect(api.get).toHaveBeenCalledWith('/ops/profiles/a');
    expect(dialog.open).toHaveBeenCalledWith(ProfileDetailDialog, expect.objectContaining({ data: { profile: PROFILE('full') } }));
    closed.next(false);
    expect(search.profiles).toHaveBeenCalledTimes(1);
    closed.next(true);
    expect(search.profiles).toHaveBeenCalledTimes(2);
  });

  it('toasts when the detail cannot be loaded', () => {
    const { page } = create();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    page.openDetail(PROFILE('a'));
    expect(toast.error).toHaveBeenCalledWith(PROFILE_REVIEW_TOAST_KEYS.detailFailed);
    expect(dialog.open).not.toHaveBeenCalled();
  });

  it('approves with optional notes, stops the row click and reloads', () => {
    const { page } = create();
    const e = event();
    page.approve(PROFILE('a'), e);
    expect(e.stopPropagation).toHaveBeenCalled();
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/a/approve', { notes: 'notes' });
    expect(toast.success).toHaveBeenCalledWith(PROFILE_REVIEW_TOAST_KEYS.approved);
    expect(search.profiles).toHaveBeenCalledTimes(2);
    expect(page.actingId).toBeNull();
  });

  it('sends no notes key value when the reviewer wrote none', () => {
    confirm.mockReturnValue(of(''));
    const { page } = create();
    page.approve(PROFILE('a'), event());
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/a/approve', { notes: undefined });
  });

  it('rejects with required notes via a destructive dialog', () => {
    const { page } = create();
    page.reject(PROFILE('a'), event());
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ destructive: true, notesRequired: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/a/reject', { notes: 'notes' });
    expect(toast.success).toHaveBeenCalledWith(PROFILE_REVIEW_TOAST_KEYS.rejected);
  });

  it('does nothing when a dialog is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const { page } = create();
    page.approve(PROFILE('a'), event());
    page.reject(PROFILE('a'), event());
    expect(api.post).not.toHaveBeenCalled();
  });

  it('toasts failures of approve and reject', () => {
    const { page } = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.approve(PROFILE('a'), event());
    expect(toast.error).toHaveBeenLastCalledWith(PROFILE_REVIEW_TOAST_KEYS.approveFailed);
    page.reject(PROFILE('a'), event());
    expect(toast.error).toHaveBeenLastCalledWith(PROFILE_REVIEW_TOAST_KEYS.rejectFailed);
    expect(page.actingId).toBeNull();
  });

  it('enforces the approve and reject privileges and shows the actions column only to reviewers', () => {
    privileges.granted = new Set([PROFILE_REVIEW_PRIVILEGES.reject]);
    const { page } = create();
    expect(page.canActOnRows).toBe(true);
    page.approve(PROFILE('a'), event());
    expect(confirm).not.toHaveBeenCalled();
    page.reject(PROFILE('a'), event());
    expect(api.post).toHaveBeenCalledTimes(1);
    privileges.granted = new Set();
    expect(page.canActOnRows).toBe(false);
    page.reject(PROFILE('a'), event());
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it('rebuilds the table texts on a language change and stops after destroy', () => {
    const { page, fixture } = create();
    translate.setTranslation('en', { matrimonyOps: { profileReview: { columns: { name: 'Name' }, empty: 'Nothing' } } });
    expect(page.columns[0].label).toBe('Name');
    expect(page.emptyMessage).toBe('Nothing');
    fixture.destroy();
    translate.setTranslation('en', { matrimonyOps: { profileReview: { columns: { name: 'Later' } } } });
    expect(page.columns[0].label).toBe('Name');
  });
});

describe('profile review columns', () => {
  const t = (key: string, params?: Record<string, unknown>) => (params ? `${key}:${JSON.stringify(params)}` : key);
  const columns = createProfileReviewColumns(t);

  it('shows age and gender, defaulting unknown genders to male', () => {
    const render = columns[1].render!;
    expect(render(PROFILE('a', { dateOfBirth: '1990-01-01' }))).toContain(`${PROFILE_REVIEW_NS}.gender.FEMALE`);
    expect(render(PROFILE('a', { gender: 'MALE' }))).toContain(`${PROFILE_REVIEW_NS}.gender.MALE`);
    expect(render(PROFILE('a', { gender: null as never }))).toContain(`${PROFILE_REVIEW_NS}.gender.MALE`);
  });

  it('joins location parts and falls back to a placeholder', () => {
    const render = columns[2].render!;
    expect(render(PROFILE('a'))).toBe('Hyderabad, TS');
    expect(render(PROFILE('a', { state: null as never }))).toBe('Hyderabad');
    expect(render(PROFILE('a', { city: null as never, state: null as never }))).toBe('—');
  });

  it('shows community and review status labels, falling back to raw codes', () => {
    expect(columns[3].render!(PROFILE('a'))).toBe('Kamma');
    expect(columns[3].render!(PROFILE('a', { community: null as never }))).toBe('—');
    expect(columns[4].render!(PROFILE('a'))).toBe(`${PROFILE_REVIEW_NS}.reviewStatus.PENDING_REVIEW`);
    expect(columns[4].render!(PROFILE('a', { reviewStatus: 'ON_HOLD' as never }))).toBe('ON_HOLD');
  });
});

describe('translateCode', () => {
  it('returns the translation, or the raw code when the catalogue has none', () => {
    const t = (key: string) => (key === 'p.A' ? 'Alpha' : key);
    expect(translateCode(t, 'p', 'A')).toBe('Alpha');
    expect(translateCode(t, 'p', 'B')).toBe('B');
  });
});
