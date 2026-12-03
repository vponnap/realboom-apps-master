import { Injectable, computed, inject, signal } from '@angular/core';
import { FranchiseSearchApiService } from '../../shared/services/franchise-search-api.service';
import { toFranchiseOptions } from './franchise-directory.helpers';
import { FranchiseDirectoryState, FranchiseOption, FranchiseSummary } from './franchise-directory.models';

/**
 * The organization's franchises, read once from SearchAPI's FRANCHISE_FRANCHISE model so every screen can show a
 * franchise by its code (RBM-00002) and offer a picker instead of a pasted id. Reading is shared: one request however many
 * pickers and lists ask. Without access, or when the service is down, the state is {@code failed}: ids are then shown as they are
 * and the pickers accept a typed id, so nothing is lost.
 */
@Injectable({ providedIn: 'root' })
export class FranchiseDirectory {
  private readonly search = inject(FranchiseSearchApiService);
  private readonly options = signal<readonly FranchiseOption[]>([]);
  private reading = false;

  readonly state = signal<FranchiseDirectoryState>('idle');
  /** Every franchise the administrator may see, by code. */
  readonly all = this.options.asReadonly();
  private readonly byId = computed(() => new Map(this.options().map((option) => [option.unitId, option])));

  /** Reads the list when it has not been read (or {@code force}); a read already under way is not repeated. */
  load(force = false): void {
    if (this.reading || (!force && (this.state() === 'ready' || this.state() === 'loading'))) {
      return;
    }
    this.reading = true;
    this.state.set('loading');
    this.search.all<FranchiseSummary>('FRANCHISE_FRANCHISE').subscribe({
      next: (franchises) => {
        this.options.set(toFranchiseOptions(franchises));
        this.state.set('ready');
        this.reading = false;
      },
      error: () => {
        this.state.set('failed');
        this.reading = false;
      },
    });
  }

  /** The code of a franchise, or the id itself when the franchise is not known (not read yet, no access, or gone). */
  codeOf(unitId: string | null | undefined): string {
    if (!unitId) {
      return '';
    }
    return this.byId().get(unitId)?.code ?? unitId;
  }

  /** The text the reader sees for a franchise (code, state, applications), or the id itself when it is not known. */
  labelOf(unitId: string | null | undefined): string {
    if (!unitId) {
      return '';
    }
    return this.byId().get(unitId)?.label ?? unitId;
  }
}
