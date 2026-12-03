import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { RouCloseDialogData } from '../rou-common.models';

/** Yes/No confirmation or single "Close" acknowledgement (tou-close). Closes with true on Yes. */
@Component({
  selector: 'rou-close',
  standalone: false,
  templateUrl: './rou-close.html',
  styleUrl: './rou-close.scss',
})
export class RouClose {
  constructor(
    public dialogRef: MatDialogRef<RouClose, boolean>,
    @Inject(MAT_DIALOG_DATA) public data: RouCloseDialogData,
  ) {}

  answer(yes: boolean): void {
    this.dialogRef.close(yes);
  }
}
