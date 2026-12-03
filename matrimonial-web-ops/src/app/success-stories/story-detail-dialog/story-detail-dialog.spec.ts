import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../../testing/privileges';
import { OpsSuccessStory } from '../../shared/models/models';
import { SUCCESS_STORIES_PRIVILEGES } from '../success-stories.constants';
import { StoryDetailDialog } from './story-detail-dialog';

const STORY = (over: Partial<OpsSuccessStory> = {}): OpsSuccessStory =>
  ({
    id: 's1',
    title: 'Met at a wedding',
    story: 'First line\nSecond line',
    status: 'PENDING_REVIEW',
    submitterFullName: 'Asha',
    partnerFullName: 'Ravi',
    createdAt: '2026-01-05T10:00:00',
    ...over,
  }) as OpsSuccessStory;

describe('StoryDetailDialog', () => {
  let close: ReturnType<typeof vi.fn>;
  let privileges: PrivilegeStub;

  function create(story: OpsSuccessStory): { dialog: StoryDetailDialog; host: HTMLElement } {
    TestBed.configureTestingModule({
      declarations: [StoryDetailDialog],
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: { story } },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(StoryDetailDialog);
    fixture.detectChanges();
    return { dialog: fixture.componentInstance, host: fixture.nativeElement as HTMLElement };
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    close = vi.fn();
    privileges = new PrivilegeStub('all');
  });

  it('shows the whole story, who sent it and about whom', () => {
    const { host } = create(STORY());
    expect(host.querySelector('h2')?.textContent).toContain('Met at a wedding');
    expect(host.querySelector('[data-testid="story-text"]')?.textContent).toBe('First line\nSecond line');
    expect(host.textContent).toContain('Asha');
    expect(host.textContent).toContain('Ravi');
  });

  it('shows the review note once there is one', () => {
    expect(create(STORY()).host.querySelector('[data-testid="story-review-notes"]')).toBeNull();
    TestBed.resetTestingModule();
    const { host } = create(STORY({ status: 'REJECTED', reviewNotes: 'Not genuine' }));
    expect(host.querySelector('[data-testid="story-review-notes"]')?.textContent).toBe('Not genuine');
  });

  it('copes with a story that has no partner or names', () => {
    const { host } = create(STORY({ submitterFullName: null, partnerFullName: null }));
    expect(host.querySelector('.story-heart')).toBeNull();
  });

  it('hands back the decision taken, and nothing on a plain close', () => {
    const { dialog } = create(STORY());
    expect(dialog.pending).toBe(true);
    expect(dialog.canDecide).toBe(true);
    dialog.close('approve');
    expect(close).toHaveBeenLastCalledWith('approve');
    dialog.close('reject');
    expect(close).toHaveBeenLastCalledWith('reject');
    dialog.close();
    expect(close).toHaveBeenLastCalledWith(undefined);
  });

  it('offers no decision once a story has been decided', () => {
    const { dialog, host } = create(STORY({ status: 'APPROVED' }));
    expect(dialog.pending).toBe(false);
    expect(host.querySelector('.story-actions')).toBeNull();
  });

  it('offers no decision to someone who may not review', () => {
    privileges.granted = new Set();
    const { dialog, host } = create(STORY());
    expect(dialog.canDecide).toBe(false);
    expect(host.querySelector('.story-actions')).toBeNull();
    privileges.granted = new Set([SUCCESS_STORIES_PRIVILEGES.approve]);
  });

  it('labels the status, falling back to the code for an unknown one', () => {
    expect(create(STORY({ status: 'APPROVED' })).dialog.statusLabel).toBe('matrimonyOps.successStories.statuses.APPROVED');
    TestBed.resetTestingModule();
    expect(create(STORY({ status: 'ON_HOLD' as never })).dialog.statusLabel).toBe('ON HOLD');
  });
});
