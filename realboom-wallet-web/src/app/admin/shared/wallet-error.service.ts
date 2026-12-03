import { Injectable, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { WALLET_ERROR_KEYS } from './wallet.constants';
import { RouNotificationService } from 'rou-shared-lib';

/**
 * Wallet error text: a known contract `errorCode` (INSUFFICIENT_BALANCE, ACCOUNT_FROZEN, ...) is shown through its
 * translated key; anything else falls back to ApiErrorService (server business message or generic text).
 */
@Injectable({ providedIn: 'root' })
export class WalletErrorService {
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly notifier = inject(RouNotificationService);

  /** The contract error code of a failed call (for example APPROVAL_REQUIRED), when the server sent one. */
  codeOf(err: unknown): string | undefined {
    return this.errors.toError(err).errorCode;
  }

  messageFor(err: unknown, fallbackKey?: string): string {
    const code = this.errors.toError(err).errorCode;
    const key = code && Object.hasOwn(WALLET_ERROR_KEYS, code) ? WALLET_ERROR_KEYS[code] : undefined;
    if (key) return this.translate.instant(key);
    return this.errors.messageFor(err, fallbackKey);
  }

  notify(err: unknown, fallbackKey?: string): string {
    const message = this.messageFor(err, fallbackKey);
    this.notifier.error(message);
    return message;
  }
}
