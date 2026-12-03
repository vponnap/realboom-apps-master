import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { ApiService } from '../../core/services/api.service';
import { CREDITS_PAGE_SIZE, WALLET_PATHS } from './credits.constants';
import { WalletEntryPage, WalletEnvelope, WalletSummary } from './credits.models';

/** The member's credits: balance, what came in and went out per application, and the history. */
@Injectable({ providedIn: 'root' })
export class CreditsService {
  private readonly api = inject(ApiService);

  summary(): Observable<WalletSummary> {
    return this.api.get<WalletEnvelope<WalletSummary>>(WALLET_PATHS.me, undefined, 'wallet').pipe(map(unwrap));
  }

  entries(page: number): Observable<WalletEntryPage> {
    return this.api
      .get<WalletEnvelope<WalletEntryPage>>(WALLET_PATHS.transactions, { page, size: CREDITS_PAGE_SIZE }, 'wallet')
      .pipe(map(unwrap));
  }
}

/** The envelope's payload; a refusal (success false) or an empty answer is an error for the caller to show. */
export function unwrap<T>(envelope: WalletEnvelope<T>): T {
  if (envelope.success === false || envelope.responseObject === undefined || envelope.responseObject === null) {
    throw new Error(envelope.message ?? 'Wallet request failed');
  }
  return envelope.responseObject;
}
