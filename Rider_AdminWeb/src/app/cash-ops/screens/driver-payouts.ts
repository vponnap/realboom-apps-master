import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import {
  CASH_OPS_PRIVILEGES, DEFAULT_PAGE_SIZE, MAX_NOTE, MAX_UTR, PAGE_SIZE_OPTIONS, PAYOUT_STATUSES, PAYOUT_STATUS_LABEL_KEYS,
  PAYOUT_STATUS_TONES,
} from '../cash-ops.constants';
import { DriverPayoutRow, PayoutDecision } from '../cash-ops.models';
import { CashOpsService } from '../cash-ops.service';

/** A decision waiting for the staff member's confirmation. */
export interface PendingPayout {
  row: DriverPayoutRow;
  decision: PayoutDecision;
}

/**
 * Driver payouts (`cash.driver_payouts`): the payout requests of the organization, newest first, and mark one as sent to the bank
 * (with the bank's reference) or rejected. With Wallet payouts a rejected payout goes back to the driver's earnings. A payout is
 * processed once; a 409 means someone else already did, and the list is reloaded to show what it is now.
 */
@Component({
  selector: 'app-driver-payouts',
  standalone: false,
  templateUrl: './driver-payouts.html',
  styleUrl: './cash-ops-screen.scss',
})
export class DriverPayoutsScreen implements OnInit {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(CashOpsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly privileges = CASH_OPS_PRIVILEGES;
  readonly statuses = PAYOUT_STATUSES;
  readonly statusKeys = PAYOUT_STATUS_LABEL_KEYS;
  readonly statusTones = PAYOUT_STATUS_TONES;
  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  readonly noteMax = MAX_NOTE;
  readonly utrMax = MAX_UTR;

  readonly filter = this.fb.group({ status: this.fb.control<string>('PENDING') });

  readonly rows = signal<DriverPayoutRow[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly deciding = signal(false);
  readonly pending = signal<PendingPayout | null>(null);
  readonly hasRows = computed(() => this.rows().length > 0);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service.listPayouts(this.filter.getRawValue().status, this.page() - 1, this.pageSize())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.rows.set(result?.content ?? []);
          this.total.set(result?.totalElements ?? 0);
        },
        error: (err) => {
          this.rows.set([]);
          this.total.set(0);
          this.loadError.set(this.errors.messageFor(err, 'adminCashOps.payouts.loadError'));
        },
      });
  }

  applyFilter(): void {
    this.page.set(1);
    this.load();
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

  statusLabel(code: string | null | undefined): string {
    const key = code ? this.statusKeys[code] : undefined;
    return key ? this.translate.instant(key) : code ?? '';
  }

  canDecide(row: DriverPayoutRow): boolean {
    return row.status === 'PENDING';
  }

  ask(row: DriverPayoutRow, decision: PayoutDecision): void {
    this.pending.set({ row, decision });
  }

  cancelDecision(): void {
    if (!this.deciding()) {
      this.pending.set(null);
    }
  }

  /** For COMPLETED the text is the bank's reference (required), for REJECTED an optional note. */
  confirmDecision(text: string): void {
    const pending = this.pending();
    if (!pending || this.deciding()) {
      return;
    }
    const request = pending.decision === 'COMPLETED'
      ? { status: pending.decision, utrNumber: text }
      : { status: pending.decision, ...(text ? { note: text } : {}) };
    this.deciding.set(true);
    this.service.processPayout(pending.row.id, request)
      .pipe(finalize(() => this.deciding.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.notifier.success(this.translate.instant(
            pending.decision === 'COMPLETED' ? 'adminCashOps.payouts.completed' : 'adminCashOps.payouts.rejected'));
          this.pending.set(null);
          this.load();
        },
        error: (err) => {
          this.notifier.error(this.errors.messageFor(err, 'adminCashOps.payouts.decideError'));
          this.pending.set(null);
          this.load();
        },
      });
  }
}
