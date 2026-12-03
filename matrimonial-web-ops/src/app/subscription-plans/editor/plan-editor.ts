import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { rouAmount, rouAmountCode, rouAmountOrNull, rouAmountValue } from 'rou-shared-lib';
import { Observable, map } from 'rxjs';

import {
  ApiErrorEnvelope,
  CreateSubscriptionPlanRequest,
  Page,
  PlanTier,
  SubscriptionPlan,
} from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import {
  CONTACT_VIEWS_DEFAULT_CAP,
  CONTACT_VIEWS_UNLIMITED,
  CONTACT_VIEW_MODES,
  ContactViewMode,
  PLAN_DEFAULT_CURRENCY,
  PLAN_DEFAULT_DURATION_DAYS,
  PLAN_DEFAULT_PRICE,
  PLAN_MAX_BENEFIT_LINES,
  PLAN_TEMPLATES,
  PLAN_TIERS,
  SUBSCRIPTION_PLANS_I18N,
  SUBSCRIPTION_PLANS_PAGE_SIZE,
} from '../subscription-plans.constants';
import { parseBenefitLines } from '../subscription-plans.helpers';

/** Query parameters that start a new plan from a tier template or as a copy of an existing plan. */
export const PLAN_EDITOR_TEMPLATE_PARAM = 'template';
export const PLAN_EDITOR_DUPLICATE_PARAM = 'duplicate';

/**
 * Create, edit or duplicate a plan on a page of its own (like the app's other forms), with a live preview of the card the
 * customer will see. `new` creates (optionally from a tier template or a copy), `:id/edit` changes an existing plan.
 */
@Component({
  selector: 'app-plan-editor',
  standalone: false,
  templateUrl: './plan-editor.html',
  styleUrl: './plan-editor.scss',
})
export class PlanEditor implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly api = inject(ApiService);
  private readonly toast = inject(ToastService);

  readonly tiers = PLAN_TIERS;
  readonly contactModes = CONTACT_VIEW_MODES;
  readonly maxBenefitLines = PLAN_MAX_BENEFIT_LINES;

  /** The plan being edited; null when creating. */
  planId: string | null = null;
  loading = false;
  loadFailed = false;
  saving = false;
  saveError: string | null = null;

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(80)]],
    tier: ['' as PlanTier | ''],
    tagline: ['', Validators.maxLength(160)],
    durationDays: [PLAN_DEFAULT_DURATION_DAYS, [Validators.required, Validators.min(1)]],
    price: [PLAN_DEFAULT_PRICE, [Validators.required, Validators.min(0.01)]],
    listPrice: [null as number | null, Validators.min(0.01)],
    currency: [PLAN_DEFAULT_CURRENCY, Validators.required],
    contactMode: ['UNLIMITED' as ContactViewMode],
    contactCap: [CONTACT_VIEWS_DEFAULT_CAP, [Validators.min(1)]],
    unlimitedInterests: [true],
    premiumSearchFilters: [true],
    profileHighlight: [false],
    relationshipManager: [false],
    recommended: [false],
    sortOrder: [0, Validators.min(0)],
    benefitsText: [''],
    active: [true],
  });

  ngOnInit(): void {
    this.planId = this.route.snapshot.paramMap.get('id');
    const query = this.route.snapshot.queryParamMap;
    const template = PLAN_TEMPLATES.find((t) => t.tier === query.get(PLAN_EDITOR_TEMPLATE_PARAM));
    const copyOf = query.get(PLAN_EDITOR_DUPLICATE_PARAM);
    if (template) {
      this.applyTemplate(template);
    } else if (this.planId || copyOf) {
      this.loadPlan(this.planId ?? copyOf!, !this.planId);
    }
  }

  get isEditing(): boolean {
    return !!this.planId;
  }

  get title(): string {
    return this.isEditing ? this.t('editTitle', { name: this.form.controls.name.value }) : this.t('createTitle');
  }

  /** The plan as the form describes it right now, for the live preview. */
  get preview(): SubscriptionPlan {
    return this.fromForm('preview', true);
  }

  get benefitLineCount(): number {
    return parseBenefitLines(this.form.controls.benefitsText.value).length;
  }

  back(): void {
    void this.router.navigate(['..'], { relativeTo: this.route.parent ?? this.route });
  }

  save(): void {
    if (this.saving) return;
    if (this.form.invalid || this.benefitLineCount > PLAN_MAX_BENEFIT_LINES) {
      this.form.markAllAsTouched();
      return;
    }
    const plan = this.fromForm(this.planId ?? '', this.form.controls.active.value);
    const body: CreateSubscriptionPlanRequest = {
      name: plan.name, durationDays: plan.durationDays, price: plan.price, tier: plan.tier,
      tagline: plan.tagline, benefits: plan.benefits, contactViews: plan.contactViews, unlimitedInterests: plan.unlimitedInterests,
      premiumSearchFilters: plan.premiumSearchFilters, profileHighlight: plan.profileHighlight,
      relationshipManager: plan.relationshipManager, recommended: plan.recommended, sortOrder: plan.sortOrder,
      listPrice: plan.listPrice, ...(this.planId ? { active: plan.active } : {}),
    };
    this.saving = true;
    this.saveError = null;
    const call: Observable<unknown> = this.planId
      ? this.api.put<SubscriptionPlan>(`/ops/subscription-plans/${this.planId}`, body)
      : this.api.post<SubscriptionPlan>('/ops/subscription-plans', body);
    call.subscribe({
      next: () => {
        this.saving = false;
        this.toast.success(this.t('saved'));
        this.back();
      },
      error: (err: HttpErrorResponse) => {
        this.saving = false;
        this.saveError = (err.error as ApiErrorEnvelope | undefined)?.message ?? this.t('saveFailed');
      },
    });
  }

  private loadPlan(id: string, asCopy: boolean): void {
    this.loading = true;
    this.loadFailed = false;
    this.api
      .get<Page<SubscriptionPlan>>('/ops/subscription-plans', { page: 0, size: SUBSCRIPTION_PLANS_PAGE_SIZE })
      .pipe(map((page) => page.content.find((plan) => plan.id === id) ?? null))
      .subscribe({
        next: (plan) => {
          this.loading = false;
          if (!plan) {
            this.loadFailed = true;
            return;
          }
          this.fill(plan, asCopy ? this.t('copyOf', { name: plan.name }) : plan.name);
          if (asCopy) this.form.controls.active.setValue(true);
        },
        error: () => {
          this.loading = false;
          this.loadFailed = true;
        },
      });
  }

  private applyTemplate(template: (typeof PLAN_TEMPLATES)[number]): void {
    this.form.reset({
      name: this.translate.instant(`${SUBSCRIPTION_PLANS_I18N}.tiers.${template.tier}`) as string,
      tier: template.tier,
      tagline: this.translate.instant(`${SUBSCRIPTION_PLANS_I18N}.templates.tagline.${template.tier}`) as string,
      durationDays: template.durationDays, price: template.price, listPrice: null, currency: PLAN_DEFAULT_CURRENCY,
      contactMode: template.contactViews < 0 ? 'UNLIMITED' : template.contactViews === 0 ? 'NONE' : 'LIMITED',
      contactCap: template.contactViews > 0 ? template.contactViews : CONTACT_VIEWS_DEFAULT_CAP,
      unlimitedInterests: template.unlimitedInterests, premiumSearchFilters: template.premiumSearchFilters,
      profileHighlight: template.profileHighlight, relationshipManager: template.relationshipManager,
      recommended: template.recommended, sortOrder: template.sortOrder, benefitsText: '', active: true,
    });
  }

  private fill(plan: SubscriptionPlan, name: string): void {
    const mode: ContactViewMode = plan.contactViews < 0 ? 'UNLIMITED' : plan.contactViews === 0 ? 'NONE' : 'LIMITED';
    this.form.reset({
      name, tier: plan.tier ?? '', tagline: plan.tagline ?? '', durationDays: plan.durationDays, price: rouAmountValue(plan.price) ?? 0,
      listPrice: rouAmountValue(plan.listPrice), currency: rouAmountCode(plan.price, PLAN_DEFAULT_CURRENCY), contactMode: mode,
      contactCap: plan.contactViews > 0 ? plan.contactViews : CONTACT_VIEWS_DEFAULT_CAP, unlimitedInterests: plan.unlimitedInterests,
      premiumSearchFilters: plan.premiumSearchFilters, profileHighlight: plan.profileHighlight,
      relationshipManager: plan.relationshipManager, recommended: plan.recommended, sortOrder: plan.sortOrder,
      benefitsText: (plan.benefits ?? []).join('\n'), active: plan.active,
    });
  }

  /** The plan the form describes (id and the saved discount figure are not part of the form). */
  private fromForm(id: string, active: boolean): SubscriptionPlan {
    const v = this.form.getRawValue();
    const contactViews = v.contactMode === 'UNLIMITED' ? CONTACT_VIEWS_UNLIMITED : v.contactMode === 'NONE' ? 0 : Math.max(1, Number(v.contactCap) || 1);
    const currency = v.currency.trim() || PLAN_DEFAULT_CURRENCY;
    const price = Number(v.price) || 0;
    const listPrice = v.listPrice ? Number(v.listPrice) : null;
    return {
      id, name: v.name.trim(), durationDays: Number(v.durationDays) || 0, price: rouAmount(price, currency),
      active, tier: v.tier || null, tagline: v.tagline.trim() || null, benefits: parseBenefitLines(v.benefitsText), contactViews,
      unlimitedInterests: v.unlimitedInterests, premiumSearchFilters: v.premiumSearchFilters, profileHighlight: v.profileHighlight,
      relationshipManager: v.relationshipManager, recommended: v.recommended, sortOrder: Number(v.sortOrder) || 0, listPrice: rouAmountOrNull(listPrice, currency),
      discountPercent: listPrice && listPrice > price && price > 0 ? Math.round(((listPrice - price) * 100) / listPrice) : null,
    };
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(`${SUBSCRIPTION_PLANS_I18N}.${key}`, params) as string;
  }
}
