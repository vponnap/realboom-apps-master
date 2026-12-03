import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { OpsSuccessStory } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { SuccessStories } from './success-stories';
import { STORIES_COLUMNS, STORY_EXCERPT_LENGTH, SUCCESS_STORIES_PRIVILEGES } from './success-stories.constants';

const STORY = (id: string, text = 'A short story') =>
  ({
    id,
    title: `T${id}`,
    story: text,
    status: 'PENDING_REVIEW',
    submitterFullName: 'Asha',
    partnerFullName: 'Ravi',
    createdAt: '2026-01-05T10:00:00',
  }) as OpsSuccessStory;
const NS = 'matrimonyOps.successStories.';

describe('SuccessStories', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let dialogOpen: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(): SuccessStories {
    TestBed.configureTestingModule({
      declarations: [SuccessStories],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: MatDialog, useValue: { open: dialogOpen } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(SuccessStories);
    fixture.detectChanges();
    fixtureRef = fixture;
    return fixture.componentInstance;
  }
  let fixtureRef: { destroy(): void };

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of({ content: [STORY('s1')], last: true, totalElements: 1 })),
      post: vi.fn().mockReturnValue(of({})),
    };
    confirm = vi.fn().mockReturnValue(of(''));
    dialogOpen = vi.fn().mockReturnValue({ afterClosed: () => of(undefined) });
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the pending review queue by default', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/success-stories/review-queue', { status: 'PENDING_REVIEW', page: 0, size: 20 });
    expect(page.stories).toHaveLength(1);
    expect(page.hasMore).toBe(false);
    expect(page.totalItems).toBe(1);
  });

  it('switching to the all tab drops the status filter; same tab is a no-op', () => {
    const page = create();
    page.setTab('pending');
    expect(api.get).toHaveBeenCalledTimes(1);
    page.page = 2;
    page.setTab('all');
    expect(api.get).toHaveBeenLastCalledWith('/ops/success-stories/review-queue', { status: undefined, page: 0, size: 20 });
  });

  it('shows a translated error when the load fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.errorMessage).toBe(`${NS}errors.load`);
    expect(page.loading).toBe(false);
  });

  it('pages and resizes', () => {
    const page = create();
    page.goToPage(1);
    expect(api.get).toHaveBeenLastCalledWith('/ops/success-stories/review-queue', { status: 'PENDING_REVIEW', page: 1, size: 20 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/ops/success-stories/review-queue', { status: 'PENDING_REVIEW', page: 0, size: 50 });
  });

  it('approves after confirmation, toasts and reloads', () => {
    const page = create();
    page.approve(STORY('s1'));
    expect(api.post).toHaveBeenCalledWith('/ops/success-stories/s1/approve', {});
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.approved`);
    expect(api.get).toHaveBeenCalledTimes(2);
    expect(page.actingId).toBeNull();
  });

  it('sends the note typed while approving', () => {
    confirm.mockReturnValue(of('Lovely story'));
    const page = create();
    page.approve(STORY('s1'));
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ withNotes: true, notesLabel: `${NS}approveDialog.notesLabel` }));
    expect(api.post).toHaveBeenCalledWith('/ops/success-stories/s1/approve', { notes: 'Lovely story' });
  });

  it('rejects after a destructive confirmation that requires a reason, and sends it', () => {
    confirm.mockReturnValue(of('Not a real couple'));
    const page = create();
    page.reject(STORY('s1'));
    expect(confirm).toHaveBeenCalledWith(
      expect.objectContaining({ destructive: true, withNotes: true, notesRequired: true, notesLabel: `${NS}rejectDialog.notesLabel` }),
    );
    // matrimonial-api refuses a rejection without a reason, so the body must carry it.
    expect(api.post).toHaveBeenCalledWith('/ops/success-stories/s1/reject', { notes: 'Not a real couple' });
    expect(toast.success).toHaveBeenCalledWith(`${NS}toasts.rejected`);
  });

  it('does nothing when a confirmation is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const page = create();
    page.approve(STORY('s1'));
    page.reject(STORY('s1'));
    expect(api.post).not.toHaveBeenCalled();
  });

  it('toasts failures of approve and reject', () => {
    const page = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.approve(STORY('s1'));
    expect(toast.error).toHaveBeenLastCalledWith(`${NS}toasts.approveFailed`);
    page.reject(STORY('s1'));
    expect(toast.error).toHaveBeenLastCalledWith(`${NS}toasts.rejectFailed`);
    expect(page.actingId).toBeNull();
  });

  it('gates approve and reject on their privileges separately', () => {
    privileges.granted = new Set([SUCCESS_STORIES_PRIVILEGES.reject]);
    const page = create();
    expect(page.canReview).toBe(true);
    page.approve(STORY('s1'));
    expect(confirm).not.toHaveBeenCalled();
    page.reject(STORY('s1'));
    expect(api.post).toHaveBeenCalledTimes(1);
    privileges.granted = new Set();
    expect(page.canReview).toBe(false);
    page.reject(STORY('s1'));
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it('labels statuses, falling back to the code with the underscore replaced', () => {
    const page = create();
    expect(page.statusLabel('APPROVED')).toBe(`${NS}statuses.APPROVED`);
    expect(page.statusLabel('ON_HOLD')).toBe('ON HOLD');
  });

  it('shows an empty label, and does not throw, for a story without a status', () => {
    const page = create();
    expect(page.statusLabel(undefined)).toBe('');
    expect(page.statusLabel(null)).toBe('');
  });

  it('reads the status from the field the API sends', () => {
    const page = create();
    const statusColumn = page.columns.find((c) => c.key === 'status')!;
    const story = { ...STORY('s1'), status: 'APPROVED' } as OpsSuccessStory;
    expect(statusColumn.render!(story)).toBe(`${NS}statuses.APPROVED`);
  });

  it('opens a story in full and does nothing when it is just closed', () => {
    const page = create();
    page.openDetail(STORY('s1'));
    expect(dialogOpen).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ data: { story: STORY('s1') } }));
    expect(confirm).not.toHaveBeenCalled();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('carries out an approval or a rejection chosen in the story dialog', () => {
    const page = create();
    dialogOpen.mockReturnValue({ afterClosed: () => of('approve') });
    page.openDetail(STORY('s1'));
    expect(api.post).toHaveBeenLastCalledWith('/ops/success-stories/s1/approve', {});
    confirm.mockReturnValue(of('Spam'));
    dialogOpen.mockReturnValue({ afterClosed: () => of('reject') });
    page.openDetail(STORY('s2'));
    expect(api.post).toHaveBeenLastCalledWith('/ops/success-stories/s2/reject', { notes: 'Spam' });
  });

  it('renders the status column through the translator and rebuilds on a language change', () => {
    const page = create();
    const statusColumn = page.columns.find((c) => c.key === 'status')!;
    expect(statusColumn.render!(STORY('s1'))).toBe(`${NS}statuses.PENDING_REVIEW`);
    translate.setTranslation('en', { matrimonyOps: { successStories: { columns: { title: 'Title' } } } });
    expect(page.columns[0].label).toBe('Title');
    fixtureRef.destroy();
    translate.setTranslation('en', { matrimonyOps: { successStories: { columns: { title: 'Later' } } } });
    expect(page.columns[0].label).toBe('Title');
  });
});

describe('story columns', () => {
  it('cuts long stories with an ellipsis and keeps short ones', () => {
    const render = STORIES_COLUMNS[1].render!;
    expect(render(STORY('s', 'short'))).toBe('short');
    const long = render(STORY('s', 'x'.repeat(STORY_EXCERPT_LENGTH + 20)));
    expect(long).toBe(`${'x'.repeat(STORY_EXCERPT_LENGTH)}…`);
  });

  it('formats the submission date', () => {
    expect(STORIES_COLUMNS[3].render!(STORY('s'))).toBe('Jan 5, 2026');
  });
});
