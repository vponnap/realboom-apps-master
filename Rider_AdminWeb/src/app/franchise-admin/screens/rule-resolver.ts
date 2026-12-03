import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import {
  CASHBACK_LABEL_KEYS, VERTICAL_SUGGESTIONS, CODE_PATTERN, COUNTRY_CODE_PATTERN, DAY_PATTERN, FRANCHISE_ID_PATTERN, GST_TREATMENT_LABEL_KEYS, PARTY_LABEL_KEYS,
  PERCENTAGE_BASE_LABEL_KEYS, PLACE_TYPES, PLACE_TYPE_LABEL_KEYS, ROUNDING_LABEL_KEYS, RULE_KINDS, RULE_KIND_LABEL_KEYS, SCOPE_LEVEL_LABEL_KEYS,
  TIER_MODE_LABEL_KEYS, VALUE_TYPE_LABEL_KEYS,
} from '../franchise-admin.constants';
import { compact, formatBasisPoints, labelKey, namedPlanLabel, scopeParts, todayInZone } from '../franchise-admin.helpers';
import {
  CommissionPlanRow, FeeScheduleRow, PayoutRuleRow, PlaceType, ReferralPlanRow, ResolveQuery, RuleKind, RuleResolution,
} from '../franchise-admin.models';
import { FranchiseAdminService, FranchiseErrorService } from '../franchise-admin.service';
import { CityView } from '../../config-settings/cities/cities.models';
import { ConfigCitiesService } from '../../config-settings/cities/cities.service';

/**
 * "What applies" (`franchise.rule_resolver`): which rule of one kind is in force for a franchise, city and vertical on a day,
 * and the scope it was found in (which can be wider than the one asked for). Read only.
 */
@Component({
  selector: 'app-rule-resolver',
  standalone: false,
  templateUrl: './rule-resolver.html',
  styleUrl: './franchise-screen.scss',
})
export class RuleResolverScreen {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(FranchiseAdminService);
  private readonly errors = inject(FranchiseErrorService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly citiesService = inject(ConfigCitiesService);
  private readonly timezone = inject(RouTimezoneService);

  readonly kinds = RULE_KINDS;
  readonly verticals = VERTICAL_SUGGESTIONS;
  readonly kindKeys = RULE_KIND_LABEL_KEYS;
  readonly scopeKeys = SCOPE_LEVEL_LABEL_KEYS;
  readonly partyKeys = PARTY_LABEL_KEYS;
  readonly gstKeys = GST_TREATMENT_LABEL_KEYS;
  readonly baseKeys = PERCENTAGE_BASE_LABEL_KEYS;
  readonly valueTypeKeys = VALUE_TYPE_LABEL_KEYS;
  readonly roundingKeys = ROUNDING_LABEL_KEYS;
  readonly cashbackKeys = CASHBACK_LABEL_KEYS;
  readonly placeTypes = PLACE_TYPES;
  readonly placeTypeKeys = PLACE_TYPE_LABEL_KEYS;
  readonly tierModeKeys = TIER_MODE_LABEL_KEYS;

  readonly form = this.fb.group({
    kind: this.fb.control<RuleKind>('FEE_SCHEDULE', Validators.required),
    franchiseId: this.fb.control('', [Validators.pattern(FRANCHISE_ID_PATTERN)]),
    cityCode: this.fb.control('', [Validators.pattern(CODE_PATTERN)]),
    vertical: this.fb.control('', [Validators.pattern(CODE_PATTERN)]),
    placeType: this.fb.control<PlaceType | ''>(''),
    countryCode: this.fb.control('', [Validators.pattern(COUNTRY_CODE_PATTERN)]),
    // The reader's own day (organisation or user time zone), not the UTC day, which is behind India for five and a half hours.
    date: this.fb.control(todayInZone(this.timezone.effectiveTimezone()), [Validators.pattern(DAY_PATTERN)]),
  });

  /** The active cities offered for the city filter; empty when they cannot be read, and the control is then a text box. */
  readonly cities = signal<readonly CityView[]>([]);

  /** The cities as choices of the city select (an `items` list updates the select whenever the cities arrive). */
  readonly cityItems = computed(() => this.cities().map((city) => ({ value: city.code, label: `${city.name} (${city.code})` })));

  readonly result = signal<RuleResolution | null>(null);
  readonly loading = signal(false);
  /** The text shown when no rule applies or the call failed. */
  readonly message = signal('');
  readonly searched = signal(false);

  constructor() {
    this.citiesService.list(true).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (cities) => this.cities.set(cities ?? []),
      error: () => this.cities.set([]),
    });
  }

  resolve(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.loading()) {
      return;
    }
    const raw = this.form.getRawValue();
    const query: ResolveQuery = {
      kind: raw.kind,
      ...compact({
        franchiseId: raw.franchiseId.trim(),
        cityCode: raw.cityCode.trim().toUpperCase(),
        vertical: raw.vertical.trim().toUpperCase(),
        date: raw.date,
      }),
      // a simulated place only means something to a commission plan
      ...(raw.kind === 'COMMISSION_PLAN' && raw.placeType
        ? { placeType: raw.placeType, ...compact({ countryCode: raw.countryCode.trim().toUpperCase() }) } : {}),
    };
    this.loading.set(true);
    this.message.set('');
    this.result.set(null);
    this.service.resolve(query)
      .pipe(finalize(() => { this.loading.set(false); this.searched.set(true); }), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (resolution) => this.result.set(resolution),
        error: (err) => this.message.set(this.errors.messageFor(err, 'adminFranchise.resolver.error')),
      });
  }

  enumLabel(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    const key = labelKey(map, code);
    return key ? this.translate.instant(key) : code ?? '';
  }

  bp(value: number | null | undefined): string {
    return formatBasisPoints(value);
  }

  /** Where the rule was found, as text; a named plan (PLAN, a franchise's linked plan) shows its name and its code. */
  scopeText(): string {
    return scopeParts(this.result()?.scope, (code) => this.enumLabel(this.placeTypeKeys, code), undefined, (planCode) => this.planText(planCode)).join(' · ');
  }

  /** True when the rule applied is the franchise's named plan. */
  appliedByPlan(): boolean {
    return this.result()?.scope.level === 'PLAN';
  }

  /** A named plan as its name with its code ("Gold commission (GOLD_COMMISSION)"), or only the code when the rule has no name. */
  private planText(planCode: string): string {
    const name = namedPlanLabel(planCode, this.result()?.rule.planName);
    return name && name !== planCode ? `${name} (${planCode})` : planCode;
  }

  /** Where the place-type-aware lookup found its plan, as text. */
  tierScopeText(): string {
    return scopeParts(this.result()?.tierScope, (code) => this.enumLabel(this.placeTypeKeys, code)).join(' · ');
  }

  /** True when the plan applied was found in the place-type tier (mode ON). */
  appliedByTier(): boolean {
    return this.result()?.scope.level === 'PLACE_TYPE_VERTICAL';
  }

  /** True when the place-type lookup found a plan of the place-type level. */
  tierMatched(): boolean {
    return this.result()?.tierScope?.level === 'PLACE_TYPE_VERTICAL';
  }

  fee(): FeeScheduleRow | null {
    const r = this.result();
    return r?.kind === 'FEE_SCHEDULE' ? (r.rule as FeeScheduleRow) : null;
  }

  plan(): CommissionPlanRow | null {
    const r = this.result();
    return r?.kind === 'COMMISSION_PLAN' ? (r.rule as CommissionPlanRow) : null;
  }

  referral(): ReferralPlanRow | null {
    const r = this.result();
    return r?.kind === 'REFERRAL_PLAN' ? (r.rule as ReferralPlanRow) : null;
  }

  payoutRule(): PayoutRuleRow | null {
    const r = this.result();
    return r?.kind === 'PAYOUT_RULE' ? (r.rule as PayoutRuleRow) : null;
  }
}
