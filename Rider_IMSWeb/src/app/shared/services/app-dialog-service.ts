import { Injectable } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { map, Observable } from 'rxjs';
import { AppDialog, AppDialogData, AppDialogField } from '../dialogs/app-dialog/app-dialog';

@Injectable({ providedIn: 'root' })
export class AppDialogService {
  constructor(private dialog: MatDialog) {}

  confirm(data: AppDialogData): Observable<boolean> {
    return this.open(data).pipe(map((result) => result === true));
  }

  prompt(data: Omit<AppDialogData, 'fields'> & { field: AppDialogField }): Observable<string | null> {
    return this.form({ ...data, fields: [data.field] }).pipe(
      map((result) => result ? String(result[data.field.key] ?? '') : null),
    );
  }

  form(data: AppDialogData): Observable<Record<string, string> | null> {
    return this.open(data).pipe(map((result) => result && result !== true ? result as Record<string, string> : null));
  }

  private open(data: AppDialogData): Observable<unknown> {
    return this.dialog.open(AppDialog, {
      width: '460px',
      maxWidth: '94vw',
      autoFocus: true,
      restoreFocus: true,
      panelClass: 'app-dialog-panel',
      data,
    }).afterClosed();
  }
}
