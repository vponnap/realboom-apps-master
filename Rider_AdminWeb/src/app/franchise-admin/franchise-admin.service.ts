import { Injectable, inject } from '@angular/core';
import { FranchiseSearchApiService } from '../shared/services/franchise-search-api.service';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { ApiErrorService } from '../shared/services/api-error.service';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { FieldError, QueryParams } from '../shared/models/api-envelopes.models';
import { COMMISSION_PLAN_DEFAULTS_PATH, EVENT_TYPES_PATH, FRANCHISE_ERROR_CODE_KEYS, FRANCHISE_URL, STALE_VERSION_MARKER } from './franchise-admin.constants';
import { isStaleVersion } from './franchise-admin.helpers';
import {
  CommissionPlanRequest, CommissionPlanRow, CommissionStatement, DefaultPlanResult, DefaultPlansRequest, EventTypeEntry, FeeScheduleRequest, FeeScheduleRow, LedgerEntry, LedgerFilter, PageResult,
  PayoutDecisionRequest, PayoutFilter, PayoutRequestRow, PayoutRuleRequest, PayoutRuleRow, ReferralPlanRequest, ReferralPlanRow,
  ResolveQuery, RuleListFilter, RuleResolution, RuleSummary,
} from './franchise-admin.models';

/**
 * The administrator endpoints of Rider_FranchiseService (gateway /api/v1/franchise/**): fee schedules, commission and referral
 * plans, payout rules, the rule resolver, the ledger and payout approvals. The organization and the person come from the sign-in
 * token and are never sent. Bodies are wrapped as { requestObject } by the envelope client.
 */
@Injectable({ providedIn: 'root' })
export class FranchiseAdminService {
  private readonly http = inject(EnvelopeHttpService);
  private readonly search = inject(FranchiseSearchApiService);

  // --- fee schedules ---
  listFeeSchedules(filter: RuleListFilter, page: number, size: number): Observable<PageResult<FeeScheduleRow>> {
    return this.page('/fee-schedules', ruleQuery(filter), page, size);
  }

  getFeeSchedule(id: string): Observable<FeeScheduleRow> {
    return this.http.get<FeeScheduleRow>('config', `${FRANCHISE_URL}/fee-schedules/${encodeURIComponent(id)}`);
  }

  createFeeSchedule(request: FeeScheduleRequest): Observable<FeeScheduleRow> {
    return this.http.post<FeeScheduleRow, FeeScheduleRequest>('config', `${FRANCHISE_URL}/fee-schedules`, request);
  }

  updateFeeSchedule(id: string, request: FeeScheduleRequest): Observable<FeeScheduleRow> {
    return this.http.put<FeeScheduleRow, FeeScheduleRequest>('config', `${FRANCHISE_URL}/fee-schedules/${encodeURIComponent(id)}`, request);
  }

  // --- commission plans ---
  listCommissionPlans(filter: RuleListFilter, page: number, size: number): Observable<PageResult<CommissionPlanRow>> {
    return this.page('/commission-plans', ruleQuery(filter), page, size);
  }

  getCommissionPlan(id: string): Observable<CommissionPlanRow> {
    return this.http.get<CommissionPlanRow>('config', `${FRANCHISE_URL}/commission-plans/${encodeURIComponent(id)}`);
  }

  createCommissionPlan(request: CommissionPlanRequest): Observable<CommissionPlanRow> {
    return this.http.post<CommissionPlanRow, CommissionPlanRequest>('config', `${FRANCHISE_URL}/commission-plans`, request);
  }

  updateCommissionPlan(id: string, request: CommissionPlanRequest): Observable<CommissionPlanRow> {
    return this.http.put<CommissionPlanRow, CommissionPlanRequest>('config', `${FRANCHISE_URL}/commission-plans/${encodeURIComponent(id)}`, request);
  }

  // --- event type catalog ---
  /** The event types in force for the organization (only the switched-on ones by default), as a commission plan may name them. */
  /** Creates the organization's missing default ride and driver subscription plans (COMMISSION_PLAN_DEFAULTS_CREATE); safe to repeat. */
  applyDefaultCommissionPlans(request: DefaultPlansRequest = {}): Observable<DefaultPlanResult[]> {
    return this.http.post<DefaultPlanResult[], DefaultPlansRequest>('config', `${FRANCHISE_URL}${COMMISSION_PLAN_DEFAULTS_PATH}`, request);
  }

  listEventTypes(activeOnly = true): Observable<EventTypeEntry[]> {
    return this.search.all<EventTypeEntry>('FRANCHISE_EVENT_TYPE', { activeOnly });
  }

  // --- referral plans ---
  listReferralPlans(filter: RuleListFilter, page: number, size: number): Observable<PageResult<ReferralPlanRow>> {
    return this.page('/referral-plans', ruleQuery(filter), page, size);
  }

  getReferralPlan(id: string): Observable<ReferralPlanRow> {
    return this.http.get<ReferralPlanRow>('config', `${FRANCHISE_URL}/referral-plans/${encodeURIComponent(id)}`);
  }

  createReferralPlan(request: ReferralPlanRequest): Observable<ReferralPlanRow> {
    return this.http.post<ReferralPlanRow, ReferralPlanRequest>('config', `${FRANCHISE_URL}/referral-plans`, request);
  }

  updateReferralPlan(id: string, request: ReferralPlanRequest): Observable<ReferralPlanRow> {
    return this.http.put<ReferralPlanRow, ReferralPlanRequest>('config', `${FRANCHISE_URL}/referral-plans/${encodeURIComponent(id)}`, request);
  }

  // --- payout rules ---
  listPayoutRules(filter: RuleListFilter, page: number, size: number): Observable<PageResult<PayoutRuleRow>> {
    return this.page('/payout-rules', ruleQuery(filter), page, size);
  }

  getPayoutRule(id: string): Observable<PayoutRuleRow> {
    return this.http.get<PayoutRuleRow>('config', `${FRANCHISE_URL}/payout-rules/${encodeURIComponent(id)}`);
  }

  createPayoutRule(request: PayoutRuleRequest): Observable<PayoutRuleRow> {
    return this.http.post<PayoutRuleRow, PayoutRuleRequest>('config', `${FRANCHISE_URL}/payout-rules`, request);
  }

  updatePayoutRule(id: string, request: PayoutRuleRequest): Observable<PayoutRuleRow> {
    return this.http.put<PayoutRuleRow, PayoutRuleRequest>('config', `${FRANCHISE_URL}/payout-rules/${encodeURIComponent(id)}`, request);
  }

  /** Which rule of one kind applies to a franchise, city and vertical on a day. */
  resolve(query: ResolveQuery): Observable<RuleResolution> {
    return this.http.get<RuleResolution>('config', `${FRANCHISE_URL}/rules/resolve`, { ...query });
  }

  // --- ledger ---
  listLedgerEntries(filter: LedgerFilter, page: number, size: number): Observable<PageResult<LedgerEntry>> {
    return this.page('/ledger/entries', ledgerQuery(filter), page, size);
  }

  statement(filter: Omit<LedgerFilter, 'eventType'>): Observable<CommissionStatement> {
    return this.http.get<CommissionStatement>('config', `${FRANCHISE_URL}/ledger/statement`, ledgerQuery(filter));
  }

  // --- payouts ---
  listPayouts(filter: PayoutFilter, page: number, size: number): Observable<PageResult<PayoutRequestRow>> {
    return this.page('/payouts', {
      status: filter.status, franchiseId: filter.franchiseId?.trim(), partyUserId: filter.partyUserId?.trim(),
    }, page, size);
  }

  decidePayout(id: string, request: PayoutDecisionRequest): Observable<PayoutRequestRow> {
    return this.http.put<PayoutRequestRow, PayoutDecisionRequest>('config', `${FRANCHISE_URL}/payouts/${encodeURIComponent(id)}/decision`, request);
  }

  /** A list call: the API pages from zero, so the page and size go in the query untouched. */
  /** The counts of a rule list by phase over every page, with the list's own filter; {@code path} is its list path, e.g. /fee-schedules. */
  ruleSummary(path: string, filter: RuleListFilter, today: string): Observable<RuleSummary> {
    return this.http.get<RuleSummary>('config', `${FRANCHISE_URL}${path}/summary`, { ...ruleQuery(filter), today });
  }

  private page<T>(path: string, query: QueryParams, page: number, size: number): Observable<PageResult<T>> {
    return this.search.readSource<PageResult<T>>(`${FRANCHISE_URL}${path}`, { ...query, page: Math.max(page, 0), size })!;
  }
}

/** The query of a rule list; blank filters are dropped by the client. */
export function ruleQuery(filter: RuleListFilter): QueryParams {
  return {
    scopeLevel: filter.scopeLevel || undefined,
    franchiseId: filter.franchiseId?.trim(),
    cityCode: filter.cityCode?.trim().toUpperCase(),
    vertical: filter.vertical?.trim().toUpperCase(),
    activeOn: filter.activeOn,
  };
}

/** The query of the ledger and the statement. */
export function ledgerQuery(filter: LedgerFilter): QueryParams {
  return {
    franchiseId: filter.franchiseId?.trim(),
    party: filter.party || undefined,
    partyRef: filter.partyRef?.trim(),
    eventType: filter.eventType?.trim(),
    from: filter.from,
    to: filter.to,
  };
}

/**
 * Turns an error of these endpoints into the text to show. A rule or conflict message the server sends (400, 404, 409) is shown as
 * sent, as the contract asks; the 403 of deciding one's own payout and the codes without a useful text get a translated message.
 */
@Injectable({ providedIn: 'root' })
export class FranchiseErrorService {
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);

  messageFor(err: unknown, fallbackKey: string): string {
    const error = this.errors.toError(err);
    if (error.status === 403 || (error.errorCode === 'FORBIDDEN' && error.status !== 200)) {
      return this.translate.instant(FRANCHISE_ERROR_CODE_KEYS['FORBIDDEN']);
    }
    if (error.errorCode === 'VALIDATION_ERROR') {
      const details = (error.fieldErrors ?? []).map((f) => `${f.field}: ${f.message}`).join('; ');
      const base = this.translate.instant(FRANCHISE_ERROR_CODE_KEYS['VALIDATION_ERROR']);
      return details ? `${base} ${details}` : base;
    }
    if (!error.message && error.errorCode && FRANCHISE_ERROR_CODE_KEYS[error.errorCode]) {
      return this.translate.instant(FRANCHISE_ERROR_CODE_KEYS[error.errorCode]);
    }
    if (error.errorCode === 'DOWNSTREAM_UNAVAILABLE') {
      return this.translate.instant(FRANCHISE_ERROR_CODE_KEYS['DOWNSTREAM_UNAVAILABLE']);
    }
    return this.errors.messageFor(err, fallbackKey);
  }

  /** Field-level validation failures to bind onto a form. */
  fieldErrorsOf(err: unknown): FieldError[] {
    return this.errors.fieldErrorsFor(err);
  }

  /** True for the 409 of a stale lock version: the screen reloads and the person tries again. */
  isStale(err: unknown): boolean {
    const error = this.errors.toError(err);
    return error.status === 409 && isStaleVersion(error.message, STALE_VERSION_MARKER);
  }
}
