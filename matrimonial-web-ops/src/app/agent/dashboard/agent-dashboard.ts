import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouAmount, RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem } from 'rou-shared-lib';
import { Subject, merge, takeUntil } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../../shared/constants/table-cell.constants';
import {
  Agent,
  AgentCollectFeeRequest,
  AgentCustomer,
  AgentReferral,
  ApiErrorEnvelope,
  OfflinePaymentMode,
  OnboardingFee,
  OnboardingPlanOption,
  Page,
} from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { AgentWork } from './agent-work.models';
import { cellAmount } from '../../shared/utils/table-cells';
import {
  AGENT_AWAITING_PAYMENT_STATUS,
  AGENT_COLLECT_KEYS,
  AGENT_COLLECT_PRIVILEGES,
  AGENT_REFERRAL_EMPTY_MESSAGE_KEY,
  AGENT_WORK_KEYS,
  AGENT_WORK_PRIVILEGE,
  HTTP_NOT_FOUND,
  createAgentReferralColumns,
} from './agent-dashboard.constants';

/** An agent's home: the code to hand out, what it has earned, and who they brought in. */
@Component({
  selector: 'app-agent-dashboard',
  standalone: false,
  templateUrl: './agent-dashboard.html',
  styleUrl: './agent-dashboard.scss',
})
export class AgentDashboard implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();

  columns: RouCommonTableColumn<AgentReferral>[] = [];
  emptyMessage = '';
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  me: Agent | null = null;

  /** The three headline numbers, in the shared stat-card row (same look as Rider_Web). */
  get stats(): RouStatCardItem[] {
    if (!this.me) return [];
    return [
      { label: this.translate.instant('matrimonyOps.agent.dashboard.stats.referred'), value: this.me.totalReferrals, icon: 'bi-people-fill', tone: 'blue' },
      { label: this.translate.instant('matrimonyOps.agent.dashboard.stats.activated'), value: this.me.rewardedReferrals, icon: 'bi-person-check-fill', tone: 'green' },
      { label: this.translate.instant('matrimonyOps.agent.dashboard.stats.creditsEarned'), value: this.me.totalCreditsEarned, icon: 'bi-coin', tone: 'orange' },
    ];
  }
  /** Leads, meetings, overdue requests and marriages; null until loaded (or when the agent may not see them). */
  work: AgentWork | null = null;

  /** The work numbers in the shared stat-card row. */
  get workStats(): RouStatCardItem[] {
    if (!this.work) return [];
    const t = (key: string): string => this.translate.instant(key);
    return [
      { label: t(AGENT_WORK_KEYS.customers), value: this.work.customers, icon: 'bi-people-fill', tone: 'blue' },
      { label: t(AGENT_WORK_KEYS.openLeads), value: this.work.openLeads, icon: 'bi-diagram-3-fill', tone: 'orange' },
      { label: t(AGENT_WORK_KEYS.meetings), value: this.work.meetingsThisWeek.length, icon: 'bi-calendar-event-fill', tone: 'blue' },
      { label: t(AGENT_WORK_KEYS.overdue), value: this.work.overdueRequests, icon: 'bi-exclamation-triangle-fill', tone: 'orange' },
      { label: t(AGENT_WORK_KEYS.successes), value: this.work.successes, icon: 'bi-heart-fill', tone: 'green' },
    ];
  }
  meLoading = true;
  /** The signed-in account is not a registered matrimony agent. */
  notAgent = false;

  referrals: AgentReferral[] = [];
  loading = false;

  /** The customer whose fee is being collected, the policy (plans, allowed modes) and the form for it. */
  selected: AgentReferral | null = null;
  policy: OnboardingFee | null = null;
  collecting = false;
  collectError: string | null = null;
  readonly collectForm = this.fb.nonNullable.group({
    planId: [''],
    paymentMode: [''],
    paymentReference: [''],
    consentCollected: [false],
  });

  page = 0;
  size = 10;
  hasMore = false;
  totalItems = 0;

  constructor(
    private readonly api: ApiService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    this.applyTexts();
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.applyTexts());
    this.api.get<Agent>('/agent/me').subscribe({
      next: (me) => {
        this.me = me;
        this.meLoading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.meLoading = false;
        // 404 means this account is not registered as an agent: say so instead of showing an empty agent dashboard.
        this.notAgent = err?.status === HTTP_NOT_FOUND;
      },
    });
    if (this.access.can(AGENT_WORK_PRIVILEGE)) {
      this.api.get<AgentWork>('/agent/dashboard').subscribe({ next: (work) => (this.work = work), error: () => (this.work = null) });
    }
    // Which plans and payment modes are open is a separate gated call; without it the panel still works on the server's rules.
    if (this.access.can(AGENT_COLLECT_PRIVILEGES.policy)) {
      this.api.get<OnboardingFee>('/agent/onboarding-fee').subscribe({ next: (policy) => (this.policy = policy), error: () => undefined });
    }
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Table headings and cell texts are plain strings, so they are rebuilt whenever the language changes. */
  private applyTexts(): void {
    const t = (key: string, params?: Record<string, unknown>): string => this.translate.instant(key, params);
    this.columns = createAgentReferralColumns(t);
    this.emptyMessage = t(AGENT_REFERRAL_EMPTY_MESSAGE_KEY);
  }

  load(): void {
    this.loading = true;
    this.api
      .get<Page<AgentReferral>>('/agent/referrals', { page: this.page, size: this.size })
      .subscribe({
        next: (result) => {
          this.referrals = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.loading = false;
        },
      });
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }

  /** Whether this agent may collect a fee at all (the gateway decides per call too). */
  get canCollect(): boolean {
    return this.access.can(AGENT_COLLECT_PRIVILEGES.collect);
  }

  /** The action is offered only for customers still awaiting payment. */
  awaitingPayment(referral: AgentReferral): boolean {
    return referral.accountStatus === AGENT_AWAITING_PAYMENT_STATUS;
  }

  get plans(): readonly OnboardingPlanOption[] {
    return this.policy?.plans ?? [];
  }

  get paymentModes(): readonly OfflinePaymentMode[] {
    return this.policy?.paymentModes?.length ? this.policy.paymentModes : ['CASH'];
  }

  get selectedPlan(): OnboardingPlanOption | null {
    return this.plans.find((plan) => plan.id === this.collectForm.controls.planId.value) ?? null;
  }

  /** The amount to collect: the chosen plan's price, otherwise the configured onboarding fee. */
  get amountToCollect(): RouAmount | null {
    const plan = this.selectedPlan;
    if (plan) return plan.price;
    return this.policy?.amount ?? null;
  }

  get consentRequired(): boolean {
    return this.policy?.consentRequired !== false;
  }

  get approvalRequired(): boolean {
    return this.policy?.approvalRequired === true;
  }

  planLabel(plan: OnboardingPlanOption): string {
    return `${plan.name} - ${cellAmount(plan.price)}`;
  }

  modeLabel(mode: OfflinePaymentMode): string {
    const key = `${AGENT_COLLECT_KEYS.modeNamespace}.${mode}`;
    const text = this.translate.instant(key) as string;
    return text === key ? mode : text;
  }

  startCollect(referral: AgentReferral): void {
    this.selected = referral;
    this.collectError = null;
    this.collectForm.reset({ planId: '', paymentMode: this.paymentModes.length === 1 ? this.paymentModes[0] : '', paymentReference: '', consentCollected: false });
  }

  cancelCollect(): void {
    this.selected = null;
    this.collectError = null;
  }

  /** Records the fee the agent collected from the selected customer; the customer is activated unless Ops confirm first. */
  submitCollect(): void {
    const customer = this.selected;
    if (!customer || this.collecting || !this.canCollect) return;
    const value = this.collectForm.getRawValue();
    if (!value.paymentMode) return this.fail(AGENT_COLLECT_KEYS.chooseMode);
    if (this.policy?.planRequired && !value.planId) return this.fail(AGENT_COLLECT_KEYS.choosePlan);
    if (this.consentRequired && !value.consentCollected) return this.fail(AGENT_COLLECT_KEYS.chooseConsent);

    const body: AgentCollectFeeRequest = {
      planId: value.planId || null,
      paymentMode: value.paymentMode as OfflinePaymentMode,
      paymentReference: value.paymentReference.trim() || null,
      consentCollected: value.consentCollected,
    };
    this.collecting = true;
    this.collectError = null;
    this.api.post<AgentCustomer>(`/agent/customers/${encodeURIComponent(customer.referredUserId)}/fee`, body).subscribe({
      next: (result) => {
        this.collecting = false;
        this.selected = null;
        const name = customer.fullName ?? customer.email ?? '';
        this.toast.success(
          this.translate.instant(result.accountStatus === 'ACTIVE' ? AGENT_COLLECT_KEYS.recordedActive : AGENT_COLLECT_KEYS.recordedPending, { name }),
        );
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        this.collecting = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.collectError = envelope?.message || this.translate.instant(AGENT_COLLECT_KEYS.failed);
      },
    });
  }

  private fail(key: string): void {
    this.collectError = this.translate.instant(key);
  }

  copyCode(): void {
    if (!this.me) return;
    navigator.clipboard.writeText(this.me.referralCode).then(
      () => this.toast.success(this.translate.instant('matrimonyOps.agent.dashboard.toast.codeCopied')),
      () => this.toast.error(this.translate.instant('matrimonyOps.agent.dashboard.toast.copyFailed')),
    );
  }
}
