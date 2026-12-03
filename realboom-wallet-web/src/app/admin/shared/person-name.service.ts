import { Injectable, inject } from '@angular/core';
import { WalletHttpService } from './wallet-http.service';
import { PERSON_NAME_BATCH_SIZE, PERSON_NAME_DELAY_MS, WALLET_API } from './wallet.constants';

/**
 * Names for user ids, so screens can show people instead of codes. Ids asked for in the same moment go out as one request;
 * an id is asked for once. Display only: when the lookup fails the id simply stays visible.
 */
@Injectable({ providedIn: 'root' })
export class PersonNameService {
  private readonly http = inject(WalletHttpService);
  private readonly names = new Map<string, string>();
  private readonly asked = new Set<string>();
  private pending: string[] = [];
  private timer: ReturnType<typeof setTimeout> | undefined;

  /** The name of a user, or undefined while it is not known (yet). */
  nameOf(id: string): string | undefined {
    return this.names.get(id);
  }

  /** Asks for the name of a user, once. */
  want(id: string): void {
    if (!id || this.asked.has(id)) return;
    this.asked.add(id);
    this.pending.push(id);
    this.timer ??= setTimeout(() => this.flush(), PERSON_NAME_DELAY_MS);
  }

  private flush(): void {
    const ids = this.pending;
    this.pending = [];
    this.timer = undefined;
    for (let i = 0; i < ids.length; i += PERSON_NAME_BATCH_SIZE) {
      const chunk = ids.slice(i, i + PERSON_NAME_BATCH_SIZE);
      this.http.get<Record<string, string> | null>(WALLET_API.personNames, { ids: chunk.join(',') }).subscribe({
        next: (found) => Object.entries(found ?? {}).forEach(([id, name]) => this.names.set(id, name)),
        error: () => undefined,
      });
    }
  }
}
