import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { filter, switchMap, takeUntil } from 'rxjs/operators';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { KeyValueItem } from '../../shared/ui/ui.constants';
import { formatMoney } from '../../shared/utils/money.util';
import { walletLabelKey } from '../shared/wallet-label.pipe';
import { IdempotencyKeyHolder } from '../shared/wallet-idempotency';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { DIRECTION_TONES, JOURNAL_STATUS_TONES, WALLET_PRIVILEGES, WALLET_REASON_MAX } from '../shared/wallet.constants';
import { JournalDetail, JournalView } from '../shared/wallet.models';
import { JOURNAL_ID_PARAM } from '../journals/wallet-journals.constants';
import { journalSentence } from '../shared/journal-sentence';

/**
 * Journal detail (`/admin/journals/:journalId`): header, double-entry lines, lots, allocations and the link to the
 * reversed journal; Reverse for users holding WALLET_ADMIN_JOURNAL_REVERSE (not on reversals or reversed journals).
 * The detail is fetched only with WALLET_ADMIN_JOURNAL_READ.
 */
@Component({
  selector: 'app-wallet-journal-detail',
  standalone: false,
  templateUrl: './journal-detail.html',
  styleUrl: './journal-detail.scss',
})
export class WalletJournalDetail implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();
  private readonly reverseKeys = new IdempotencyKeyHolder();

  readonly canRead = this.access.can(WALLET_PRIVILEGES.journalRead);
  readonly statusTones = JOURNAL_STATUS_TONES;
  readonly directionTones = DIRECTION_TONES;

  journalId = '';
  journal: JournalDetail | null = null;
  loading = false;
  errorMessage = '';
  reversing = false;

  ngOnInit(): void {
    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.journalId = params.get(JOURNAL_ID_PARAM) ?? '';
      this.journal = null;
      this.reverseKeys.reset();
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    if (!this.canRead || !this.journalId) return;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .journal(this.journalId)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (journal) => {
          this.loading = false;
          this.journal = journal;
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.journal.loadError');
        },
      });
  }

  back(): void {
    void this.router.navigate(['..'], { relativeTo: this.route });
  }

  /** Reverse is offered with the privilege, on a POSTED journal that is not itself a reversal. */
  canReverse(journal: JournalView | null): boolean {
    return (
      !!journal &&
      journal.status !== 'REVERSED' &&
      journal.journalType !== 'REVERSAL' &&
      this.access.can(WALLET_PRIVILEGES.journalReverse)
    );
  }

  /** Asks for the reason, then posts the reversal. Retrying the same reason reuses the Idempotency-Key. */
  reverse(): void {
    const journal = this.journal;
    if (!journal || !this.canReverse(journal) || this.reversing) return;
    this.confirmDialog
      .confirmWithReason({
        titleKey: 'adminWallet.journal.reverseTitle',
        messageKey: 'adminWallet.journal.reverseMessage',
        params: { amount: formatMoney(journal.totalAmount, false), type: this.translate.instant(walletLabelKey('journalType', journal.journalType)) },
        variant: 'danger',
        confirmKey: 'adminWallet.journal.reverse',
        required: true,
        maxLength: WALLET_REASON_MAX,
      })
      .pipe(
        filter((reason): reason is string => !!reason),
        switchMap((reason) => {
          this.reversing = true;
          const body = { reason };
          return this.service.reverse(journal.journalId, body, this.reverseKeys.keyFor({ journalId: journal.journalId, body }));
        }),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (reversal) => {
          this.reversing = false;
          this.reverseKeys.reset();
          this.notifier.success(this.translate.instant('adminWallet.journal.reversed'));
          // Opens the new REVERSAL journal (its "reversal of" link leads back here, now REVERSED).
          void this.router.navigate(['..', reversal.journalId], { relativeTo: this.route });
        },
        error: (e: unknown) => {
          this.reversing = false;
          this.errors.notify(e, 'adminWallet.journal.reverseError');
        },
      });
  }

  /** What this posting did, in one plain sentence (key and parameters for the translate pipe). */
  sentence(j: JournalDetail): { key: string; params: Record<string, string> } {
    return journalSentence(j);
  }

  summary(j: JournalDetail): KeyValueItem[] {
    const t = (key: string): string => this.translate.instant(key);
    return [
      { labelKey: 'adminWallet.fields.journalId', value: j.journalId, mono: true, copyable: true },
      { labelKey: 'adminWallet.fields.journalType', value: t(walletLabelKey('journalType', j.journalType)) },
      { labelKey: 'walletAdminShared.fields.status', value: t(walletLabelKey('journalStatus', j.status)), tone: this.statusTones[j.status] ?? 'neutral' },
      { labelKey: 'adminWallet.fields.app', value: j.appCode, mono: true },
      { labelKey: 'adminWallet.fields.amount', value: formatMoney(j.totalAmount, false), mono: true },
      { labelKey: 'adminWallet.fields.postedAt', value: this.rouTimezone.formatLocale(j.postedAt, 'datetime', undefined, this.translate.currentLang || undefined) },
      { labelKey: 'adminWallet.fields.subject', value: j.subjectUserId, mono: true },
      { labelKey: 'adminWallet.fields.initiatedBy', value: `${j.initiatedByUserId} (${j.initiatedByRole})`, mono: true },
      { labelKey: 'adminWallet.fields.reference', value: [j.referenceType, j.referenceId].filter(Boolean).join(' '), mono: true },
      { labelKey: 'adminWallet.fields.description', value: j.description },
      { labelKey: 'adminWallet.fields.idempotencyKey', value: j.idempotencyKey, mono: true, copyable: true },
      { labelKey: 'adminWallet.fields.correlationId', value: j.correlationId, mono: true, copyable: true },
    ];
  }
}
