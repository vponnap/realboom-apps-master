import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map, shareReplay, tap } from 'rxjs/operators';
import { ENGAGEMENT_FALLBACK, ENGAGEMENT_POLICY_PATH } from '../constants/engagement.constants';
import { EngagementPolicy } from '../models/engagement.models';
import { ApiService } from './api.service';

/**
 * How this deployment lets members engage (self-service, or through an agent). Read once per session and shared; when it cannot
 * be read the self-service answer is used so nothing is hidden. Hiding a control is only a hint: the server refuses the call anyway.
 */
@Injectable({ providedIn: 'root' })
export class EngagementPolicyService {
  private readonly api = inject(ApiService);
  private policy$?: Observable<EngagementPolicy>;

  private readonly current = signal<EngagementPolicy>(ENGAGEMENT_FALLBACK);
  /** The policy as last read (self-service until the first read finishes). */
  readonly policy = this.current.asReadonly();
  readonly agentLed = computed(() => this.current().mode === 'AGENT_LED');

  /** Fetched on first use and shared by every caller; a failed read is not remembered, the next caller tries again. */
  load(): Observable<EngagementPolicy> {
    this.policy$ ??= this.api.get<EngagementPolicy>(ENGAGEMENT_POLICY_PATH).pipe(
      map((policy) => ({ ...ENGAGEMENT_FALLBACK, ...policy })),
      tap((policy) => this.current.set(policy)),
      catchError(() => {
        this.policy$ = undefined;
        return of(ENGAGEMENT_FALLBACK);
      }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.policy$;
  }

  /** Starts the read without waiting for it; the signals update when it arrives. */
  ensureLoaded(): void {
    this.load().subscribe();
  }
}
