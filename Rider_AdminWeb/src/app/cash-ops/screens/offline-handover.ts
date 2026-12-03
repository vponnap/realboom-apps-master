import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { ROU_AMOUNT_DEFAULT_CURRENCY, ROU_AMOUNT_FALLBACK_CURRENCY, RouPrivilegeAccessService, rouAmount, rouAmountCode, rouAmountValue, rouReadSetting } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { CASH_OPS_PRIVILEGES, HANDOVER_APP_CODES, HOLDINGS_PAGE_SIZE, MAX_NOTE, MAX_REFERENCE } from '../cash-ops.constants';
import { HandoverJournal, OfflineHolding } from '../cash-ops.models';
import { CashOpsService } from '../cash-ops.service';

/**
 * Offline sales cash (`cash.offline_handovers`): record that an agent handed the cash they collected for sales (the matrimony
 * success fee, paid to them in cash) to the organization. Keyed by the receipt number: sending the same receipt again books
 * nothing twice. The wallet refuses more than the agent collected. Staff who may see it also get the cash each agent still holds,
 * and can take a row into the form.
 */
@Component({
  selector: 'app-offline-handover',
  standalone: false,
  templateUrl: './offline-handover.html',
  styleUrl: './cash-ops-screen.scss',
})
export class OfflineHandoverScreen implements OnInit {
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(CashOpsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });

  readonly privileges = CASH_OPS_PRIVILEGES;
  readonly appCodes = HANDOVER_APP_CODES;
  readonly noteMax = MAX_NOTE;
  readonly referenceMax = MAX_REFERENCE;

  readonly form = this.fb.group({
    collectorUserId: this.fb.control('', [Validators.required, Validators.maxLength(64)]),
    appCode: this.fb.control<string>(HANDOVER_APP_CODES[0], Validators.required),
    amount: this.fb.control<number | null>(null, [Validators.required, Validators.min(0.01), Validators.pattern(/^\d+(\.\d{1,2})?$/)]),
    reference: this.fb.control('', [Validators.required, Validators.maxLength(MAX_REFERENCE)]),
    note: this.fb.control('', Validators.maxLength(MAX_NOTE)),
  });

  /** Currency of the amount being handed over: the agent row's own when one was taken into the form, else the organisation's. */
  readonly currency = signal(this.appCurrency());
  readonly saving = signal(false);
  readonly last = signal<HandoverJournal | null>(null);

  readonly holdingsApp = signal<string>(HANDOVER_APP_CODES[0]);
  readonly heldOnly = signal(true);
  readonly holdings = signal<OfflineHolding[]>([]);
  readonly holdingsTotal = signal(0);
  readonly holdingsPage = signal(0);
  readonly holdingsLoading = signal(false);
  readonly holdingsError = signal('');
  readonly holdingsPageSize = HOLDINGS_PAGE_SIZE;

  ngOnInit(): void {
    this.loadHoldings();
  }

  /** The cash each agent still holds, for staff who may see it. */
  loadHoldings(page = this.holdingsPage()): void {
    if (!this.access.can(this.privileges.holdingsList)) {
      return;
    }
    this.holdingsLoading.set(true);
    this.holdingsError.set('');
    this.service.listHoldings(this.holdingsApp(), this.heldOnly(), page, HOLDINGS_PAGE_SIZE)
      .pipe(finalize(() => this.holdingsLoading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.holdings.set(result?.content ?? []);
          this.holdingsTotal.set(result?.totalElements ?? 0);
          this.holdingsPage.set(result?.page ?? page);
        },
        error: (err) => {
          this.holdings.set([]);
          this.holdingsError.set(this.errors.messageFor(err, 'adminCashOps.handover.holdings.loadError'));
        },
      });
  }

  setHeldOnly(value: boolean): void {
    this.heldOnly.set(value);
    this.loadHoldings(0);
  }

  setHoldingsApp(value: string): void {
    this.holdingsApp.set(value);
    this.loadHoldings(0);
  }

  hasNextPage(): boolean {
    return (this.holdingsPage() + 1) * HOLDINGS_PAGE_SIZE < this.holdingsTotal();
  }

  /** Whether an agent still holds cash for the application (the amount read whatever shape the wallet sent). */
  holdsCash(holding: OfflineHolding): boolean {
    return (rouAmountValue(holding.held) ?? 0) > 0;
  }

  /** Takes an agent's row into the form: who, which application, and what they still hold (in its currency). */
  use(holding: OfflineHolding): void {
    this.currency.set(rouAmountCode(holding.held, this.appCurrency()));
    this.form.patchValue({ collectorUserId: holding.collectorUserId, appCode: holding.appCode,
      amount: this.holdsCash(holding) ? rouAmountValue(holding.held) : null });
  }

  submit(): void {
    if (this.form.invalid || this.saving()) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.saving.set(true);
    this.service.recordHandover({
      collectorUserId: value.collectorUserId.trim(),
      appCode: value.appCode,
      amount: rouAmount(Number(value.amount), this.currency()),
      reference: value.reference.trim(),
      ...(value.note.trim() ? { note: value.note.trim() } : {}),
    }).pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (journal) => {
          this.last.set(journal);
          this.notifier.success(this.translate.instant(
            journal?.replayed ? 'adminCashOps.handover.alreadyRecorded' : 'adminCashOps.handover.recorded'));
          this.form.reset({ collectorUserId: '', appCode: value.appCode, amount: null, reference: '', note: '' });
          this.currency.set(this.appCurrency());
          this.loadHoldings();
        },
        error: (err) => this.notifier.error(this.errors.messageFor(err, 'adminCashOps.handover.saveError')),
      });
  }

  private appCurrency(): string {
    return rouReadSetting(this.appCurrencySetting, ROU_AMOUNT_FALLBACK_CURRENCY).toUpperCase();
  }

  invalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || control.dirty);
  }
}
