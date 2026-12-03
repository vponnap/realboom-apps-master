import { InjectionToken } from '@angular/core';
import { Observable, Subject } from 'rxjs';

/** Options for RptDialogService.open; names follow the Material dialog config the screens were written against. */
export interface RptDialogConfig<D = unknown> {
  data?: D;
  width?: string;
  maxWidth?: string;
  height?: string;
  maxHeight?: string;
  /** Extra CSS classes for the dialog pane. */
  panelClass?: string | string[];
  /** Docks the pane to the inline-end edge, full height (used by the filter panel). */
  dockEnd?: boolean;
  /** When true neither Escape nor a click on the backdrop closes the dialog. */
  disableClose?: boolean;
}

/** Data handed to the dialog component (inject with RPT_DIALOG_DATA). */
export const RPT_DIALOG_DATA = new InjectionToken<unknown>('RPT_DIALOG_DATA');

/** Handle of an open dialog: injected into the dialog component and returned to the opener. */
export class RptDialogRef<R = unknown> {
  private readonly closed$ = new Subject<R | undefined>();
  private done = false;

  constructor(private readonly dispose: () => void) {}

  /** Closes the dialog; `result` is what the opener's afterClosed() emits. Closing twice has no effect. */
  close(result?: R): void {
    if (this.done) return;
    this.done = true;
    this.dispose();
    this.closed$.next(result);
    this.closed$.complete();
  }

  afterClosed(): Observable<R | undefined> {
    return this.closed$.asObservable();
  }
}
