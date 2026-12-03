import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { Observable, Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { amountToText, amountValidator, normalizeAmount, requestAmount } from '../wallet-amount.util';
import { WalletAdminService } from '../wallet-admin.service';
import { WalletErrorService } from '../wallet-error.service';
import { IdempotencyKeyHolder } from '../wallet-idempotency';
import { DIRECTIONS, WALLET_APP_CODE_PATTERN, WALLET_NON_BLANK_PATTERN, WALLET_REASON_MAX } from '../wallet.constants';
import { VALUE_ACTION_TEXTS, ValueActionTexts, WalletValueAction } from './value-form.constants';
import { AccountView, Direction, WalletApp } from '../wallet.models';
import { RouAmount, RouAmountLike, RouNotificationService } from 'rou-shared-lib';

/**
 * Form for the wallet's admin money actions on one user: grant credits, manual adjustment, agent float top-up and
 * agent credit limit. Validates, shows a confirmation summary, then posts. Value-moving posts carry an
 * Idempotency-Key that is kept while the same submission is retried and dropped after success (or when the form is
 * closed, which destroys this component).
 */
@Component({
  selector: 'app-wallet-value-form',
  standalone: false,
  templateUrl: './value-form.html',
  styleUrl: './value-form.scss',
})
export class WalletValueForm implements OnChanges, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly errors = inject(WalletErrorService);
  private readonly notifier = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();
  private readonly keys = new IdempotencyKeyHolder();

  @Input({ required: true }) action!: WalletValueAction;
  /** Customer (grant) or agent (top-up, credit limit) the action is for. */
  @Input({ required: true }) userId!: string;
  /** Accounts that may be adjusted (adjust only). */
  @Input() accounts: readonly AccountView[] = [];
  /** Wallet apps; when empty (not loaded or not allowed) the app code is typed instead of picked. */
  @Input() apps: readonly WalletApp[] = [];
  /** Current credit limit, prefilled for the credit-limit action. */
  @Input() currentCreditLimit: RouAmountLike = null;
  @Output() completed = new EventEmitter<void>();
  @Output() cancelled = new EventEmitter<void>();

  readonly directions = DIRECTIONS;
  readonly reasonMax = WALLET_REASON_MAX;
  saving = false;
  /** True once the form is valid and the summary waits for the final confirmation. */
  confirming = false;

  readonly form = this.fb.nonNullable.group({
    accountId: ['', Validators.required],
    direction: ['CREDIT' as Direction, Validators.required],
    amount: ['', [Validators.required, amountValidator(true)]],
    creditLimit: ['', [Validators.required, amountValidator(false)]],
    appCode: ['', [Validators.required, Validators.pattern(WALLET_APP_CODE_PATTERN)]],
    reason: ['', [Validators.required, Validators.pattern(WALLET_NON_BLANK_PATTERN), Validators.maxLength(WALLET_REASON_MAX)]],
  });

  get texts(): ValueActionTexts {
    return VALUE_ACTION_TEXTS[this.action];
  }

  /** Apps offered: issuing actions need an enabled app that may issue; adjustments any enabled app. */
  get appOptions(): WalletApp[] {
    const issuing = this.action === 'grant' || this.action === 'topup';
    return this.apps.filter((a) => a.enabled && (!issuing || a.canIssue));
  }

  get selectedAccount(): AccountView | undefined {
    return this.accounts.find((a) => a.accountId === this.form.controls.accountId.value);
  }

  ngOnChanges(): void {
    this.configure();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Enables exactly the controls the action uses (disabled controls are not validated). */
  private configure(): void {
    const c = this.form.controls;
    const isLimit = this.action === 'creditLimit';
    const isAdjust = this.action === 'adjust';
    this.toggle(c.accountId, isAdjust);
    this.toggle(c.direction, isAdjust);
    this.toggle(c.amount, !isLimit);
    this.toggle(c.appCode, !isLimit);
    this.toggle(c.creditLimit, isLimit);
    const currentLimit = amountToText(this.currentCreditLimit);
    if (isLimit && !c.creditLimit.value && currentLimit) c.creditLimit.setValue(currentLimit);
    if (isAdjust && !c.accountId.value && this.accounts.length === 1) c.accountId.setValue(this.accounts[0].accountId);
    const options = this.appOptions;
    if (!isLimit && !c.appCode.value && options.length === 1) c.appCode.setValue(options[0].appCode);
  }

  private toggle(control: { enable: () => void; disable: () => void }, on: boolean): void {
    if (on) control.enable();
    else control.disable();
  }

  upperApp(): void {
    const control = this.form.controls.appCode;
    const upper = control.value.toUpperCase();
    if (upper !== control.value) control.setValue(upper);
  }

  /** First step: validate and show the summary. */
  review(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving) return;
    this.confirming = true;
  }

  back(): void {
    if (!this.saving) this.confirming = false;
  }

  cancel(): void {
    if (!this.saving) this.cancelled.emit();
  }

  /** Amount (or limit) as it will be sent, for the summary. */
  get normalizedAmount(): string {
    const v = this.form.getRawValue();
    const text = this.action === 'creditLimit' ? v.creditLimit : v.amount;
    return text ? normalizeAmount(text) : '';
  }

  /** Second step: post. Retrying the same values reuses the same Idempotency-Key. */
  submit(): void {
    if (this.form.invalid || this.saving) return;
    this.saving = true;
    this.call()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.saving = false;
          this.confirming = false;
          this.keys.reset();
          this.notifier.success(this.translate.instant(this.texts.successKey));
          this.completed.emit();
        },
        error: (e: unknown) => {
          // From the approval threshold up, the same request is sent for a second person's approval instead.
          if (this.errors.codeOf(e) === 'APPROVAL_REQUIRED' && this.action !== 'creditLimit') {
            this.askForApproval();
            return;
          }
          this.saving = false;
          this.errors.notify(e, this.texts.errorKey);
        },
      });
  }

  /** Sends the current grant, top-up or adjustment for approval and closes the form. */
  private askForApproval(): void {
    const v = this.form.getRawValue();
    const reason = v.reason.trim();
    const appCode = v.appCode.trim().toUpperCase();
    const amount = requestAmount(v.amount) as RouAmount;
    const request$ =
      this.action === 'grant'
        ? this.service.requestGrantApproval({ userId: this.userId, amount, appCode, reason })
        : this.action === 'topup'
          ? this.service.requestFloatApproval(this.userId, { amount, appCode, reason })
          : this.service.requestAdjustmentApproval({ accountId: v.accountId, direction: v.direction, amount, appCode, reason });
    request$.pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.saving = false;
        this.confirming = false;
        this.keys.reset();
        this.notifier.success(this.translate.instant('adminWallet.approvals.sent'));
        this.completed.emit();
      },
      error: (e: unknown) => {
        this.saving = false;
        this.errors.notify(e, this.texts.errorKey);
      },
    });
  }

  /** The request for the current action (exposed for specs through submit()); amounts go as `{ code, value }` (the form is valid here). */
  private call(): Observable<unknown> {
    const v = this.form.getRawValue();
    const reason = v.reason.trim();
    const appCode = v.appCode.trim().toUpperCase();
    switch (this.action) {
      case 'grant': {
        const body = { userId: this.userId, amount: requestAmount(v.amount) as RouAmount, appCode, reason };
        return this.service.grant(body, this.keys.keyFor({ action: this.action, body }));
      }
      case 'topup': {
        const body = { amount: requestAmount(v.amount) as RouAmount, appCode, reason };
        return this.service.floatTopup(this.userId, body, this.keys.keyFor({ action: this.action, userId: this.userId, body }));
      }
      case 'adjust': {
        const body = { accountId: v.accountId, direction: v.direction, amount: requestAmount(v.amount) as RouAmount, appCode, reason };
        return this.service.adjust(body, this.keys.keyFor({ action: this.action, body }));
      }
      case 'creditLimit':
        return this.service.setCreditLimit(this.userId, { creditLimit: requestAmount(v.creditLimit) as RouAmount, reason });
    }
  }
}
