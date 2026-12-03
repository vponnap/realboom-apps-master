import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { finalize } from 'rxjs/operators';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { ApiErrorService } from '../../shared/services/api-error.service';
import {
  LEDGER_CHECK_DEFAULT_DAYS, LEDGER_CHECK_OUTCOME_LABEL_KEYS, LEDGER_CHECK_OUTCOME_TONES, NIGHTLY_MISMATCH_LABEL_KEYS, NIGHTLY_MISMATCHES_PAGE_SIZE,
  NIGHTLY_PRIVILEGES, NIGHTLY_RUNS_PAGE_SIZE, NIGHTLY_STATUS_LABEL_KEYS, NIGHTLY_STATUS_TONES,
} from '../cash-ops.constants';
import { LedgerCheckReport, NightlyRun, NightlyRunDetail } from '../cash-ops.models';
import { CashOpsService } from '../cash-ops.service';

/** A day as the date input holds it (YYYY-MM-DD), in the browser's calendar. */
function dayOf(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/**
 * Ledger check (`cash.ledger_check`): how the franchise commission ledger compares with Wallet's one journal per sale for the
 * organization, over a window of days. Watched every day during the trial before the ledger is retired; "not in Wallet" are sales
 * still credited the old way, "different" need a look.
 */
@Component({
  selector: 'app-ledger-check',
  standalone: false,
  templateUrl: './ledger-check.html',
  styleUrl: './cash-ops-screen.scss',
})
export class LedgerCheckScreen implements OnInit {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(CashOpsService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly outcomeTones = LEDGER_CHECK_OUTCOME_TONES;

  readonly window = this.fb.group({
    fromDay: this.fb.control(dayOf(new Date(Date.now() - LEDGER_CHECK_DEFAULT_DAYS * 86_400_000)), Validators.required),
    toDay: this.fb.control(dayOf(new Date()), Validators.required),
  });

  readonly report = signal<LedgerCheckReport | null>(null);
  readonly loading = signal(false);
  readonly loadError = signal('');

  /** The nightly runs (newest day first) and the one opened, for staff who may see them. */
  readonly nightlyPrivileges = NIGHTLY_PRIVILEGES;
  readonly nightlyTones = NIGHTLY_STATUS_TONES;
  readonly runs = signal<NightlyRun[]>([]);
  readonly runsError = signal('');
  readonly openRun = signal<NightlyRunDetail | null>(null);
  readonly runError = signal('');

  ngOnInit(): void {
    this.check();
    this.loadRuns();
  }

  /** The latest nightly runs; not asked for without the privilege to list them. */
  loadRuns(): void {
    if (!this.access.can(NIGHTLY_PRIVILEGES.list)) {
      return;
    }
    this.runsError.set('');
    this.service.listNightlyRuns(0, NIGHTLY_RUNS_PAGE_SIZE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => this.runs.set(page.items),
        error: (err) => {
          this.runs.set([]);
          this.runsError.set(this.errors.messageFor(err, 'adminCashOps.ledgerCheck.nightly.loadError'));
        },
      });
  }

  /** Opens one run's totals per type and the sales that do not match. */
  open(run: NightlyRun): void {
    if (!this.access.can(NIGHTLY_PRIVILEGES.read)) {
      return;
    }
    this.runError.set('');
    this.service.nightlyRun(run.id, 0, NIGHTLY_MISMATCHES_PAGE_SIZE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (detail) => this.openRun.set(detail),
        error: (err) => {
          this.openRun.set(null);
          this.runError.set(this.errors.messageFor(err, 'adminCashOps.ledgerCheck.nightly.detailError'));
        },
      });
  }

  closeRun(): void {
    this.openRun.set(null);
  }

  runStatusLabel(code: string): string {
    const key = NIGHTLY_STATUS_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  mismatchLabel(code: string): string {
    const key = NIGHTLY_MISMATCH_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }

  /** Checks [fromDay 00:00, the day after toDay 00:00) in the browser's calendar. */
  check(): void {
    const { fromDay, toDay } = this.window.getRawValue();
    const from = new Date(`${fromDay}T00:00:00`);
    const to = new Date(`${toDay}T00:00:00`);
    to.setDate(to.getDate() + 1);
    if (this.window.invalid || Number.isNaN(from.getTime()) || Number.isNaN(to.getTime()) || from >= to) {
      this.loadError.set(this.translate.instant('adminCashOps.ledgerCheck.badWindow'));
      return;
    }
    this.loading.set(true);
    this.loadError.set('');
    this.service.checkLedger(from.toISOString(), to.toISOString())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (report) => this.report.set(report),
        error: (err) => {
          this.report.set(null);
          this.loadError.set(this.errors.messageFor(err, 'adminCashOps.ledgerCheck.loadError'));
        },
      });
  }

  outcomeLabel(code: string): string {
    const key = LEDGER_CHECK_OUTCOME_LABEL_KEYS[code];
    return key ? this.translate.instant(key) : code;
  }
}
