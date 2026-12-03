import { Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { RouAppDialogService } from 'rou-shared-lib';

/** Translation params, e.g. `{ pnr: 'x', amount: '₹10' }`. */
export type ConfirmParams = Record<string, string | number>;

export interface ConfirmOptions {
  /** Translation key of the dialog title. */
  titleKey: string;
  /** Translation key of the body text (optional). */
  messageKey?: string;
  /** Interpolation params for the title and message. */
  params?: ConfirmParams;
  variant?: 'primary' | 'danger' | 'warning';
  /** Bootstrap icon class, e.g. `bi-trash`. */
  icon?: string;
  /** Translation key of the confirm button; defaults to adminShared.buttons.confirm. */
  confirmKey?: string;
  /** Translation key of the cancel button; defaults to the dialog's own (adminShared.buttons.cancel). */
  cancelKey?: string;
}

export interface ReasonOptions extends ConfirmOptions {
  /** Translation key of the field label; defaults to adminShared.fields.reason. */
  reasonLabelKey?: string;
  required?: boolean;
  maxLength?: number;
}

const DEFAULT_CONFIRM_KEY = 'walletAdminShared.buttons.confirm';
const DEFAULT_REASON_LABEL_KEY = 'walletAdminShared.fields.reason';
const REASON_FIELD = 'reason';

/**
 * Confirm / "confirm with a reason" dialogs that take translation KEYS (so screens never hand-translate or
 * hardcode text) and delegate to RouAppDialogService. Subscribe once; the observable completes on close.
 */
@Injectable({ providedIn: 'root' })
export class ConfirmDialogService {
  private readonly dialogs = inject(RouAppDialogService);
  private readonly translate = inject(TranslateService);

  /** Emits true when the user confirmed, false when cancelled. */
  confirm(options: ConfirmOptions): Observable<boolean> {
    return this.dialogs.confirm(this.data(options));
  }

  /** Emits the (trimmed) reason, or null when cancelled. */
  confirmWithReason(options: ReasonOptions): Observable<string | null> {
    const label = this.translate.instant(options.reasonLabelKey ?? DEFAULT_REASON_LABEL_KEY);
    return this.dialogs
      .prompt({
        ...this.data(options),
        field: { key: REASON_FIELD, label, type: 'textarea', required: options.required ?? true },
      })
      .pipe(map((value) => (value === null ? null : value.trim().slice(0, options.maxLength ?? Number.MAX_SAFE_INTEGER))));
  }

  private data(options: ConfirmOptions) {
    const t = (key: string): string => this.translate.instant(key, options.params);
    return {
      title: t(options.titleKey),
      message: options.messageKey ? t(options.messageKey) : undefined,
      variant: options.variant,
      icon: options.icon,
      confirmText: t(options.confirmKey ?? DEFAULT_CONFIRM_KEY),
      cancelText: options.cancelKey ? t(options.cancelKey) : undefined,
    };
  }
}
