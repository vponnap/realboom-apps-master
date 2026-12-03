import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';
import { catchError, filter, finalize, map, switchMap, takeUntil, tap } from 'rxjs/operators';
import {
  AGENT_WALLET_PRIVILEGES,
  ADMIN_AGENTS_HINT,
  AGENT_WALLET_ROUTES,
  AMOUNT_PATTERN,
  CUSTOMER_LOOKUP_MIN_LENGTH,
  DEFAULT_LOAD_FUNDING_SOURCE,
  EMPTY_VALUE,
  LOAD_FUNDING_SOURCES,
  LOAD_NOTE_MAX_LENGTH,
  LOAD_PREFILL_PARAMS,
} from '../agent-wallet.constants';
import { AgentApp, AgentLoadRequest, AgentSummary, AppsLoadState, CustomerLookup, FundingSource, JournalView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { compareAmounts, formatAmount, normalizeAmountInput, onboardedGrantedApps, walletErrorKey } from '../agent-wallet.utils';
import { requestAmount } from '../../admin/shared/wallet-amount.util';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';

/**
 * Loads credits into a customer, paid by cash the agent took from the customer (no float needed) or from the agent's float: look the customer up by phone or email, choose the amount
 * and app, confirm, submit. Every submission carries an Idempotency-Key that is created once per attempt and reused
 * when the same request is retried (e.g. after a timeout), so a retry can never load the customer twice.
 */
@Component({
  selector: 'app-agent-wallet-load',
  standalone: false,
  templateUrl: './agent-wallet-load.html',
  styleUrl: './agent-wallet-load.scss',
})
export class AgentWalletLoad implements OnInit, OnDestroy {
  private readonly wallet = inject(AgentWalletService);
  private readonly dialogs = inject(RouAppDialogService);
  private readonly notify = inject(RouNotificationService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();
  private readonly lookup$ = new Subject<string>();

  readonly privileges = AGENT_WALLET_PRIVILEGES;
  readonly routes = AGENT_WALLET_ROUTES;
  readonly adminHint = ADMIN_AGENTS_HINT;
  readonly lookupMinLength = CUSTOMER_LOOKUP_MIN_LENGTH;
  readonly noteMaxLength = LOAD_NOTE_MAX_LENGTH;
  readonly fundingSources = LOAD_FUNDING_SOURCES;

  readonly lookupForm = this.fb.nonNullable.group({
    query: ['', [Validators.required, Validators.minLength(CUSTOMER_LOOKUP_MIN_LENGTH)]],
  });

  readonly form = this.fb.nonNullable.group({
    amount: ['', [Validators.required, Validators.pattern(AMOUNT_PATTERN)]],
    appCode: ['', Validators.required],
    fundingSource: [DEFAULT_LOAD_FUNDING_SOURCE as FundingSource],
    note: ['', Validators.maxLength(LOAD_NOTE_MAX_LENGTH)],
  });

  /** Codes of {@link appOptions}: the apps the agent may load in. */
  apps: string[] = [];
  /**
   * The apps offered in the list: only those registered in the wallet (onboarded with "Add app"), enabled and allowed to
   * issue (the server filters that), AND granted to this agent. Apps the agent does not hold are not listed at all.
   */
  appOptions: AgentApp[] = [];
  /** Whether the app registry is still loading, has loaded, or could not be read (drives the empty / error message). */
  appsState: AppsLoadState = 'loading';
  summary: AgentSummary | null = null;
  lookupResults: CustomerLookup[] = [];
  lookupLoading = false;
  lookupSearched = false;
  lookupErrorKey: string | null = null;
  selectedCustomer: CustomerLookup | null = null;
  submitting = false;
  errorKey: string | null = null;
  lastJournal: JournalView | null = null;

  /** Idempotency key of the current attempt and the request it was created for (reused only for that request). */
  private attemptKey: string | null = null;
  private attemptFingerprint: string | null = null;
  /** App code from `?app=`, applied when the registry has loaded. */
  private prefillApp: string | null = null;

  ngOnInit(): void {
    this.applyPrefill();
    this.wallet
      .issuingApps()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (registered) => {
          this.appOptions = onboardedGrantedApps(registered);
          this.apps = this.appOptions.map((a) => a.appCode);
          this.appsState = 'loaded';
          this.applyPrefillApp();
          this.preselectApp();
        },
        // Never fall back to a list that is not the wallet's registry: nothing is offered and the screen says why.
        error: () => {
          this.appOptions = [];
          this.apps = [];
          this.appsState = 'failed';
        },
      });
    this.wallet
      .summary()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (summary) => (this.summary = summary),
        // The summary only feeds the "available" hint; the load itself still works without it.
        error: () => (this.summary = null),
      });

    this.lookup$
      .pipe(
        tap(() => {
          this.lookupLoading = true;
          this.lookupErrorKey = null;
        }),
        switchMap((query) =>
          this.wallet.lookupCustomers(query).pipe(
            map((results) => ({ results, errorKey: null as string | null })),
            catchError((err: unknown) => of({ results: [] as CustomerLookup[], errorKey: walletErrorKey(err) })),
            finalize(() => (this.lookupLoading = false)),
          ),
        ),
        takeUntil(this.destroy$),
      )
      .subscribe(({ results, errorKey }) => {
        this.lookupResults = results;
        this.lookupErrorKey = errorKey;
        this.lookupSearched = true;
        if (results.length === 1) this.selectCustomer(results[0]);
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  lookup(): void {
    if (this.lookupForm.invalid) {
      this.lookupForm.markAllAsTouched();
      return;
    }
    this.selectedCustomer = null;
    this.lookupResults = [];
    this.lookup$.next(this.lookupForm.controls.query.value.trim());
  }

  selectCustomer(customer: CustomerLookup): void {
    this.selectedCustomer = customer;
    this.errorKey = null;
    this.preselectApp();
  }

  clearCustomer(): void {
    this.selectedCustomer = null;
  }

  customerLabel(customer: CustomerLookup): string {
    return customer.displayName || customer.maskedPhone || customer.maskedEmail || customer.userId;
  }

  customerContact(customer: CustomerLookup): string {
    return [customer.maskedPhone, customer.maskedEmail].filter((v): v is string => !!v).join(' · ') || EMPTY_VALUE;
  }

  /** Whether this load is paid from the agent's float (otherwise from cash taken from the customer, which needs no float). */
  get fromFloat(): boolean {
    return this.form.controls.fundingSource.value === 'AGENT_FLOAT';
  }

  /** The amount exceeds float + credit limit (the server checks too; this is only an early hint). Cash loads need no float. */
  get exceedsAvailable(): boolean {
    const amount = normalizeAmountInput(this.form.controls.amount.value);
    if (!this.fromFloat || !amount || !this.summary) return false;
    return compareAmounts(amount, this.summary.available) === 1;
  }

  get canSubmit(): boolean {
    return !!this.selectedCustomer && this.form.valid && !!normalizeAmountInput(this.form.controls.amount.value) && !this.submitting;
  }

  /** Asks for confirmation with a summary, then submits. */
  submit(): void {
    this.form.markAllAsTouched();
    const request = this.buildRequest();
    if (!request || !this.selectedCustomer || this.submitting) return;
    const customer = this.selectedCustomer;
    const t = (key: string, params?: Record<string, string>) => this.translate.instant(key, params);
    this.dialogs
      .confirm({
        title: t('agentWallet.load.confirm.title'),
        message: t(request.fundingSource === 'CASH_FROM_CUSTOMER' ? 'agentWallet.load.confirm.messageCash' : 'agentWallet.load.confirm.message', {
          amount: formatAmount(request.amount),
          customer: this.customerLabel(customer),
          app: request.appCode,
        }) + (request.note ? ` ${t('agentWallet.load.confirm.note', { note: request.note })}` : ''),
        icon: 'bi-send-plus',
        variant: 'primary',
        confirmText: t('agentWallet.load.confirm.confirm'),
        cancelText: t('agentWallet.common.cancel'),
      })
      .pipe(
        filter((ok) => ok),
        takeUntil(this.destroy$),
      )
      .subscribe(() => this.send(request));
  }

  /** Posts the load, reusing the attempt's idempotency key when this exact request is being retried. */
  send(request: AgentLoadRequest): void {
    const key = this.keyFor(request);
    this.submitting = true;
    this.errorKey = null;
    this.wallet
      .load(request, key)
      .pipe(
        finalize(() => (this.submitting = false)),
        takeUntil(this.destroy$),
      )
      .subscribe({
        next: (journal) => {
          this.lastJournal = journal;
          this.notify.success(
            this.translate.instant('agentWallet.load.success', { amount: formatAmount(journal.totalAmount), app: journal.appCode }),
          );
          this.resetAttempt();
          this.form.reset({
            amount: '',
            appCode: this.apps.length === 1 ? this.apps[0] : '',
            fundingSource: this.form.controls.fundingSource.value,
            note: '',
          });
          this.lookupForm.reset({ query: '' });
          this.selectedCustomer = null;
          this.lookupResults = [];
          this.lookupSearched = false;
          this.refreshSummary();
        },
        error: (err: unknown) => {
          this.errorKey = walletErrorKey(err);
          this.notify.error(this.translate.instant(this.errorKey));
        },
      });
  }

  private buildRequest(): AgentLoadRequest | null {
    const amount = requestAmount(normalizeAmountInput(this.form.controls.amount.value));
    const appCode = this.form.controls.appCode.value;
    if (!this.selectedCustomer || !amount || !appCode || this.form.invalid) return null;
    const note = this.form.controls.note.value.trim();
    return {
      customerUserId: this.selectedCustomer.userId,
      amount,
      appCode,
      fundingSource: this.form.controls.fundingSource.value,
      ...(note ? { note } : {}),
    };
  }

  private keyFor(request: AgentLoadRequest): string {
    const fingerprint = JSON.stringify([request.customerUserId, request.amount, request.appCode, request.fundingSource, request.note ?? '']);
    if (!this.attemptKey || this.attemptFingerprint !== fingerprint) {
      this.attemptKey = this.wallet.newIdempotencyKey();
      this.attemptFingerprint = fingerprint;
    }
    return this.attemptKey;
  }

  private resetAttempt(): void {
    this.attemptKey = null;
    this.attemptFingerprint = null;
  }

  private refreshSummary(): void {
    this.wallet
      .summary()
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (summary) => (this.summary = summary), error: () => undefined });
  }

  /** Picks the app when there is only one sensible choice (the agent's only app, or the only one shared with the customer). */
  private preselectApp(): void {
    const control = this.form.controls.appCode;
    if (control.value && this.apps.includes(control.value)) return;
    const shared = this.selectedCustomer?.apps?.length ? this.apps.filter((a) => this.selectedCustomer?.apps.includes(a)) : [];
    const pick = this.apps.length === 1 ? this.apps[0] : shared.length === 1 ? shared[0] : '';
    if (pick) control.setValue(pick);
  }

  /** The customers list opens this screen with `?customer=<userId>&app=<appCode>`. */
  private applyPrefill(): void {
    const params = this.route.snapshot.queryParamMap;
    const customerUserId = params.get(LOAD_PREFILL_PARAMS.customer);
    const appCode = params.get(LOAD_PREFILL_PARAMS.app);
    if (customerUserId) {
      this.selectedCustomer = { userId: customerUserId, displayName: null, maskedPhone: null, maskedEmail: null, apps: appCode ? [appCode] : [] };
    }
    this.prefillApp = appCode;
  }

  /** Applies the app asked for by the customers list once the registry is known, only if it is one the agent may use. */
  private applyPrefillApp(): void {
    if (this.prefillApp && this.apps.includes(this.prefillApp)) {
      this.form.controls.appCode.setValue(this.prefillApp);
    }
    this.prefillApp = null;
  }
}
