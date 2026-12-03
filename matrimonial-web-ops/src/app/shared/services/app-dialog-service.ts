import { Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogData, RouAppDialogField, RouAppDialogService } from 'rou-shared-lib';
import { Observable, map } from 'rxjs';

import { ConfirmDialogData } from '../models/app-dialog.models';

const NOTES_KEY = 'notes';
const SELECTED_KEY = 'selected';

/** Default dialog words, as translation keys (screens pass their own already-translated text to override). */
const DIALOG_DEFAULT_KEYS = {
  chooseOption: 'matrimonyOps.shared.dialog.chooseOption',
  selectPlaceholder: 'matrimonyOps.shared.dialog.selectPlaceholder',
  notes: 'matrimonyOps.shared.dialog.notes',
  confirm: 'matrimonyOps.shared.dialog.confirm',
} as const;

/**
 * The portal's confirm-with-notes / confirm-with-selection dialogs, shown by the shared library's
 * RouAppDialog. Only the mapping from the portal's request shape (ConfirmDialogData) to RouAppDialogData lives here.
 */
@Injectable({ providedIn: 'root' })
export class AppDialogService {
  private readonly translate = inject(TranslateService);

  constructor(private readonly dialogs: RouAppDialogService) {}

  /** Resolves the notes string (possibly empty) if confirmed, or null if cancelled. */
  confirm(data: ConfirmDialogData): Observable<string | null> {
    const dialog = this.toDialogData(data);
    if (!dialog.fields?.length) {
      // No field to read back: the library answers a plain confirm with true/false.
      return this.dialogs.confirm(dialog).pipe(map((confirmed) => (confirmed ? '' : null)));
    }
    return this.dialogs
      .form(dialog)
      .pipe(map((values) => (values ? (values[NOTES_KEY] ?? '').trim() : null)));
  }

  /** Like confirm(), but also resolves the picked `selectOptions` value. Returns null if cancelled. */
  confirmWithSelection(data: ConfirmDialogData): Observable<{ notes: string; selected?: string } | null> {
    return this.dialogs.form(this.toDialogData(data)).pipe(
      map((values) =>
        values ? { notes: (values[NOTES_KEY] ?? '').trim(), selected: values[SELECTED_KEY] || undefined } : null,
      ),
    );
  }

  private toDialogData(data: ConfirmDialogData): RouAppDialogData {
    const fields: RouAppDialogField[] = [];
    if (data.selectOptions) {
      fields.push({
        key: SELECTED_KEY,
        label: data.selectLabel ?? this.translate.instant(DIALOG_DEFAULT_KEYS.chooseOption),
        type: 'select',
        options: data.selectOptions,
        placeholderOption: this.translate.instant(DIALOG_DEFAULT_KEYS.selectPlaceholder),
        required: data.selectRequired,
      });
    }
    if (data.withNotes) {
      fields.push({
        key: NOTES_KEY,
        label: data.notesLabel ?? this.translate.instant(DIALOG_DEFAULT_KEYS.notes),
        type: 'textarea',
        required: data.notesRequired,
      });
    }
    return {
      title: data.title,
      message: data.message,
      icon: data.icon,
      variant: data.destructive ? 'danger' : 'primary',
      confirmText: data.confirmLabel ?? this.translate.instant(DIALOG_DEFAULT_KEYS.confirm),
      cancelText: data.cancelLabel,
      fields,
    };
  }
}
