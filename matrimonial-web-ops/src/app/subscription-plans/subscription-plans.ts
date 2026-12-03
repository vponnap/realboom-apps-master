import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { catchError, merge, of } from 'rxjs';

import { ApiErrorEnvelope, Page, SubscriptionHistoryRow, SubscriptionPlan, SubscriptionPlanSummary } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { PLAN_EDITOR_DUPLICATE_PARAM, PLAN_EDITOR_TEMPLATE_PARAM } from './editor/plan-editor';
import { planDuration } from './subscription-plans.helpers';
import {
  PLAN_TEMPLATES,
  PLAN_VIEW_ICONS,
  SUBSCRIPTION_MEMBERS_PAGE_SIZE,
  PLAN_VIEWS,
  PlanTemplate,
  PlanView,
  SUBSCRIPTION_PLANS_EMPTY_MESSAGE_KEY,
  SUBSCRIPTION_PLANS_I18N,
  SUBSCRIPTION_PLANS_LOAD_ERROR_KEY,
  SUBSCRIPTION_PLANS_PAGE_SIZE,
  SUBSCRIPTION_PLANS_PRIVILEGES,
  buildSubscriptionPlansColumns,
} from './subscription-plans.constants';

/**
 * The plans Ops sells: summary figures, a side-by-side card view of the tiers (what each includes, what it costs, who is on it)
 * and a table view. Creating, editing and duplicating open the plan editor page.
 */
@Component({
  selector: 'app-subscription-plans',
  standalone: false,
  templateUrl: './subscription-plans.html',
  styleUrl: './subscription-plans.scss',
})
export class SubscriptionPlans implements OnInit {
  readonly emptyMessageKey = SUBSCRIPTION_PLANS_EMPTY_MESSAGE_KEY;
  readonly templates = PLAN_TEMPLATES;
  readonly views = PLAN_VIEWS;
  readonly viewIcons = PLAN_VIEW_ICONS;

  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Privilege codes the template gates each action with. */
  readonly privileges = SUBSCRIPTION_PLANS_PRIVILEGES;

  /** Rebuilt whenever the language (or the portal's bundle for it) changes, since headings are pre-translated strings. */
  columns = buildSubscriptionPlansColumns(this.translate);

  plans: SubscriptionPlan[] = [];
  summary: SubscriptionPlanSummary | null = null;
  view: PlanView = 'cards';
  loading = false;
  /** Translation key of the load error, or null. */
  errorKey: string | null = null;
  togglingId: string | null = null;

  /** The members view: every member's plans with what they used, newest first. */
  memberRows: SubscriptionHistoryRow[] = [];
  memberTotal = 0;
  membersLoading = false;
  membersFailed = false;

  constructor(
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    merge(this.translate.onLangChange, this.translate.onTranslationChange)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.columns = buildSubscriptionPlansColumns(this.translate);
      });
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorKey = null;
    this.api
      .get<Page<SubscriptionPlan>>('/ops/subscription-plans', { page: 0, size: SUBSCRIPTION_PLANS_PAGE_SIZE })
      .subscribe({
        next: (result) => {
          this.plans = result.content;
          this.loading = false;
        },
        error: () => {
          this.errorKey = SUBSCRIPTION_PLANS_LOAD_ERROR_KEY;
          this.loading = false;
        },
      });
    if (this.access.can(SUBSCRIPTION_PLANS_PRIVILEGES.summary)) {
      this.api
        .get<SubscriptionPlanSummary>('/ops/subscription-plans/summary')
        .pipe(catchError(() => of(null)))
        .subscribe((summary) => (this.summary = summary));
    }
  }

  setView(view: PlanView): void {
    this.view = view;
    if (view === 'members' && this.memberRows.length === 0 && !this.membersLoading) {
      this.loadMembers();
    }
  }

  /** Whether the user may open the members view (it lists other people's plans). */
  get canSeeMembers(): boolean {
    return this.access.can(SUBSCRIPTION_PLANS_PRIVILEGES.members);
  }

  loadMembers(): void {
    this.membersLoading = true;
    this.membersFailed = false;
    this.api
      .get<Page<SubscriptionHistoryRow>>('/ops/subscription-plans/subscriptions', { page: 0, size: SUBSCRIPTION_MEMBERS_PAGE_SIZE })
      .subscribe({
        next: (page) => {
          this.memberRows = page.content;
          this.memberTotal = page.totalElements;
          this.membersLoading = false;
        },
        error: () => {
          this.membersFailed = true;
          this.membersLoading = false;
        },
      });
  }

  get canChangeAny(): boolean {
    return [SUBSCRIPTION_PLANS_PRIVILEGES.update, SUBSCRIPTION_PLANS_PRIVILEGES.activate, SUBSCRIPTION_PLANS_PRIVILEGES.deactivate]
      .some((code) => this.access.can(code));
  }

  /** The members counted on a plan (zero when the figures could not be read). */
  membersOf(plan: SubscriptionPlan): number {
    return this.summary?.perPlan.find((row) => row.planId === plan.id)?.activeMembers ?? 0;
  }

  expiringOf(plan: SubscriptionPlan): number {
    return this.summary?.perPlan.find((row) => row.planId === plan.id)?.expiringSoon ?? 0;
  }

  // ---- navigation to the editor page ----

  openCreate(): void {
    void this.router.navigate(['new'], { relativeTo: this.route });
  }

  openTemplate(template: PlanTemplate): void {
    void this.router.navigate(['new'], { relativeTo: this.route, queryParams: { [PLAN_EDITOR_TEMPLATE_PARAM]: template.tier } });
  }

  openEdit(plan: SubscriptionPlan): void {
    void this.router.navigate([plan.id, 'edit'], { relativeTo: this.route });
  }

  openDuplicate(plan: SubscriptionPlan): void {
    void this.router.navigate(['new'], { relativeTo: this.route, queryParams: { [PLAN_EDITOR_DUPLICATE_PARAM]: plan.id } });
  }

  activate(plan: SubscriptionPlan): void {
    if (!this.access.can(SUBSCRIPTION_PLANS_PRIVILEGES.activate)) return;
    this.togglingId = plan.id;
    this.api.post(`/ops/subscription-plans/${plan.id}/activate`).subscribe({
      next: () => {
        this.togglingId = null;
        this.toast.success(this.t('activated', { name: plan.name }));
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        this.togglingId = null;
        this.toast.error((err.error as ApiErrorEnvelope | undefined)?.message ?? this.t('activateFailed'));
      },
    });
  }

  deactivate(plan: SubscriptionPlan): void {
    if (!this.access.can(SUBSCRIPTION_PLANS_PRIVILEGES.deactivate)) return;
    this.appDialog
      .confirm({
        icon: 'bi-eye-slash',
        title: this.t('deactivateTitle', { name: plan.name }),
        message: this.t('deactivateMessage'),
        confirmLabel: this.t('deactivate'),
        destructive: true,
      })
      .subscribe((confirmed) => {
        if (confirmed === null) return;
        this.togglingId = plan.id;
        this.api.post(`/ops/subscription-plans/${plan.id}/deactivate`).subscribe({
          next: () => {
            this.togglingId = null;
            this.load();
          },
          error: () => {
            this.togglingId = null;
            this.toast.error(this.t('deactivateFailed'));
          },
        });
      });
  }

  /** The length of a plan as the translation key and values the template shows. */
  durationOf(plan: Pick<SubscriptionPlan, 'durationDays'>): { key: string; params: Record<string, unknown> } {
    return planDuration(plan.durationDays);
  }

  /** The visible views: the members view only for people who may list members' plans. */
  get visibleViews(): readonly PlanView[] {
    return this.views.filter((view) => view !== 'members' || this.canSeeMembers);
  }

  trackPlan(_: number, plan: SubscriptionPlan): string {
    return plan.id;
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(`${SUBSCRIPTION_PLANS_I18N}.${key}`, params) as string;
  }
}
