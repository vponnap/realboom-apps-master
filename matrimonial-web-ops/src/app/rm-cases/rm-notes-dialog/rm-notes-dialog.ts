import { Component, Inject, OnInit, inject } from '@angular/core';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';

import { Page, RmNote } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { RM_CASES_PRIVILEGES } from '../rm-cases.constants';
import { RM_NOTES_TOAST_KEYS } from './rm-notes-dialog.constants';

export interface RmNotesDialogData {
  profileId: string;
  profileFullName: string;
}

@Component({
  selector: 'app-rm-notes-dialog',
  standalone: false,
  templateUrl: './rm-notes-dialog.html',
  styleUrl: './rm-notes-dialog.scss',
})
export class RmNotesDialog implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = RM_CASES_PRIVILEGES;
  readonly canList = this.access.can(RM_CASES_PRIVILEGES.noteList);
  readonly canCreate = this.access.can(RM_CASES_PRIVILEGES.noteCreate);

  notes: RmNote[] = [];
  loading = true;
  saving = false;
  draft = '';

  constructor(
    private readonly dialogRef: MatDialogRef<RmNotesDialog>,
    @Inject(MAT_DIALOG_DATA) readonly data: RmNotesDialogData,
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    if (!this.canList) {
      this.loading = false;
      return;
    }
    this.loading = true;
    this.api.get<Page<RmNote>>(`/ops/profiles/${this.data.profileId}/rm-notes`, { size: 100 }).subscribe({
      next: (result) => {
        this.notes = result.content;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      },
    });
  }

  addNote(): void {
    const note = this.draft.trim();
    if (!note || !this.canCreate) return;
    this.saving = true;
    this.api.post(`/ops/profiles/${this.data.profileId}/rm-notes`, { note }).subscribe({
      next: () => {
        this.saving = false;
        this.draft = '';
        this.toast.success(this.translate.instant(RM_NOTES_TOAST_KEYS.added));
        this.load();
      },
      error: () => {
        this.saving = false;
        this.toast.error(this.translate.instant(RM_NOTES_TOAST_KEYS.addFailed));
      },
    });
  }

  close(): void {
    this.dialogRef.close();
  }
}
