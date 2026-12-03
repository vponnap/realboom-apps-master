import { Component, Inject, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { OpsSuccessStory } from '../../shared/models/models';
import { STORY_STATUS_KEYS, SUCCESS_STORIES_PRIVILEGES } from '../success-stories.constants';

export interface StoryDetailDialogData {
  story: OpsSuccessStory;
}

/** What the dialog hands back when it closes on a decision; a plain close returns nothing. */
export type StoryDecision = 'approve' | 'reject';

/**
 * One success story in full: the whole text (the table only shows an excerpt), who sent it and about whom, and, while it is
 * waiting for review, the buttons to approve or reject it. The screen that opened it carries out the decision.
 */
@Component({
  selector: 'app-story-detail-dialog',
  standalone: false,
  templateUrl: './story-detail-dialog.html',
  styleUrl: './story-detail-dialog.scss',
})
export class StoryDetailDialog {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = SUCCESS_STORIES_PRIVILEGES;
  readonly story: OpsSuccessStory;
  readonly pending: boolean;
  readonly canDecide = this.access.can([SUCCESS_STORIES_PRIVILEGES.approve, SUCCESS_STORIES_PRIVILEGES.reject]);

  constructor(
    private readonly dialogRef: MatDialogRef<StoryDetailDialog, StoryDecision | undefined>,
    @Inject(MAT_DIALOG_DATA) data: StoryDetailDialogData,
  ) {
    this.story = data.story;
    this.pending = data.story.status === 'PENDING_REVIEW';
  }

  /** The review status as a label; a status this screen does not know is shown as sent. */
  get statusLabel(): string {
    const status = this.story.status ?? '';
    const key = STORY_STATUS_KEYS[status];
    return key ? this.translate.instant(key) : status.replace('_', ' ');
  }

  close(decision?: StoryDecision): void {
    this.dialogRef.close(decision);
  }
}
