import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs/operators';
import { NotificationService } from '../../shared/services/notification-service';
import {
  DEFAULT_PAGE_SIZE, FRANCHISE_ADMIN_PRIVILEGES, MAX_DECISION_NOTE, PAGE_SIZE_OPTIONS, PARTY_LABEL_KEYS, PAYOUT_STATUSES, PAYOUT_STATUS_LABEL_KEYS,
  PAYOUT_STATUS_TONES,
} from '../franchise-admin.constants';
import { labelKey } from '../franchise-admin.helpers';
import { PayoutDecision, PayoutFilter, PayoutRequestRow, PayoutStatus } from '../franchise-admin.models';
import { FranchiseAdminService, FranchiseErrorService } from '../franchise-admin.service';

/** A decision waiting for the administrator's confirmation. */
export interface PendingPayoutDecision {
  row: PayoutRequestRow;
  decision: PayoutDecision;
}

/**
 * Payout approvals (`franchise.payout_approvals`): the payout requests of the organization with their fee and what is payable, and
 * approve / reject. The decision is recorded only: approving pays nothing (no gateway payout exists yet). The person a payout is
 * for, or who asked for it, cannot decide it (403).
 */
@Component({
  selector: 'app-payout-approvals',
  standalone: false,
  templateUrl: './payout-approvals.html',
  styleUrl: './franchise-screen.scss',
})
export class PayoutApprovalsScreen implements OnInit {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(FranchiseAdminService);
  private readonly errors = inject(FranchiseErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  readonly statuses = PAYOUT_STATUSES;
  readonly statusKeys = PAYOUT_STATUS_LABEL_KEYS;
  readonly statusTones = PAYOUT_STATUS_TONES;
  readonly partyKeys = PARTY_LABEL_KEYS;
  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  readonly noteMax = MAX_DECISION_NOTE;

  readonly filter = this.fb.group({
    status: this.fb.control<PayoutStatus | ''>('REQUESTED'),
    franchiseId: this.fb.control(''),
    partyUserId: this.fb.control(''),
  });

  readonly rows = signal<PayoutRequestRow[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly deciding = signal(false);
  readonly pending = signal<PendingPayoutDecision | null>(null);
  readonly hasRows = computed(() => this.rows().length > 0);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    const filter: PayoutFilter = this.filter.getRawValue();
    this.service.listPayouts(filter, this.page() - 1, this.pageSize())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.rows.set(result?.items ?? []);
          this.total.set(result?.totalElements ?? 0);
        },
        error: (err) => {
          this.rows.set([]);
          this.total.set(0);
          this.loadError.set(this.errors.messageFor(err, 'adminFranchise.payoutApprovals.loadError'));
        },
      });
  }

  applyFilter(): void {
    this.page.set(1);
    this.load();
  }

  resetFilter(): void {
    this.filter.reset({ status: 'REQUESTED', franchiseId: '', partyUserId: '' });
    this.applyFilter();
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.load();
  }

  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.page.set(1);
    this.load();
  }

  enumLabel(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    const key = labelKey(map, code);
    return key ? this.translate.instant(key) : code ?? '';
  }

  canDecide(row: PayoutRequestRow): boolean {
    return row.status === 'REQUESTED';
  }

  ask(row: PayoutRequestRow, decision: PayoutDecision): void {
    this.pending.set({ row, decision });
  }

  cancelDecision(): void {
    if (!this.deciding()) {
      this.pending.set(null);
    }
  }

  /** Sends the decision with the administrator's optional note; the same decision again is answered unchanged by the server. */
  confirmDecision(note: string): void {
    const pending = this.pending();
    if (!pending || this.deciding()) {
      return;
    }
    this.deciding.set(true);
    this.service.decidePayout(pending.row.id, note ? { decision: pending.decision, note } : { decision: pending.decision })
      .pipe(finalize(() => this.deciding.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.notifier.success(this.translate.instant(
            pending.decision === 'APPROVE' ? 'adminFranchise.payoutApprovals.approved' : 'adminFranchise.payoutApprovals.rejected'));
          this.pending.set(null);
          this.load();
        },
        error: (err) => {
          this.notifier.error(this.errors.messageFor(err, 'adminFranchise.payoutApprovals.decideError'));
          this.pending.set(null);
          // A 409 means the request was already decided the other way: show what it is now.
          this.load();
        },
      });
  }
}
