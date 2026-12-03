import { Injectable, inject } from '@angular/core';
import { EMPTY, Observable } from 'rxjs';
import { expand, map, reduce } from 'rxjs/operators';
import { CONFIG_CITIES_URL, CONFIG_SETTINGS_URL } from '../../shared/constants/service-urls.constants';
import { PageView, QueryParams } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { MAX_LIST_PAGES, REASON_MAX, SETTINGS_PAGE_SIZE } from './config-settings.constants';
import {
  ChangeOutcome,
  CityOption,
  HistoryEntry,
  RollbackRequest,
  ScopeType,
  SetSettingRequest,
  SettingDefinition,
  SettingDetailView,
  SettingGroup,
  SettingListFilter,
  SettingSummary,
} from './config-settings.models';
import { toPayloadValue } from './setting-validators';

/** Form values of the edit panel. */
export interface SettingEditValues {
  scope: ScopeType;
  cityCode: string;
  value: string;
  reason: string;
  /** `datetime-local` text or ''. */
  effectiveFrom: string;
}

/** Rider_ConfigService settings (admin). Writes are wrapped `{requestObject}` by the envelope client. */
@Injectable({ providedIn: 'root' })
export class ConfigSettingsService {
  private readonly api = inject(EnvelopeHttpService);

  buildListQuery(filter: SettingListFilter): QueryParams {
    return {
      q: filter.q?.trim() || undefined,
      category: filter.category || undefined,
      risk: filter.risk || undefined,
    };
  }

  listPage(page: number, filter: SettingListFilter, size = SETTINGS_PAGE_SIZE): Observable<PageView<SettingSummary>> {
    return this.api.getPage<SettingSummary>('config', CONFIG_SETTINGS_URL, page, size, this.buildListQuery(filter));
  }

  /** The whole catalog (loops pages while `totalPages` says more exist, capped for safety). */
  listAll(filter: SettingListFilter): Observable<SettingSummary[]> {
    return this.listPage(1, filter).pipe(
      expand((view) => (view.page < view.totalPages && view.page < MAX_LIST_PAGES ? this.listPage(view.page + 1, filter) : EMPTY)),
      map((view) => view.items),
      reduce((all, items) => [...all, ...items], [] as SettingSummary[]),
    );
  }

  detail(key: string): Observable<SettingDetailView> {
    return this.api.get<SettingDetailView>('config', `${CONFIG_SETTINGS_URL}/${encodeURIComponent(key)}`);
  }

  /** 200 APPLIED / SCHEDULED, 202 PENDING_APPROVAL (with changeRequestId): all arrive as a {@link ChangeOutcome}. */
  set(key: string, request: SetSettingRequest): Observable<ChangeOutcome> {
    return this.api.put<ChangeOutcome, SetSettingRequest>('config', `${CONFIG_SETTINGS_URL}/${encodeURIComponent(key)}`, request);
  }

  removeOverride(key: string, cityCode: string, reason: string): Observable<ChangeOutcome> {
    return this.api.delete<ChangeOutcome>(
      'config',
      `${CONFIG_SETTINGS_URL}/${encodeURIComponent(key)}/cities/${encodeURIComponent(cityCode)}`,
      { reason: reason.trim().slice(0, REASON_MAX) },
    );
  }

  history(key: string, page: number, size: number, scope?: ScopeType | '', cityCode?: string): Observable<PageView<HistoryEntry>> {
    return this.api.getPage<HistoryEntry>('config', `${CONFIG_SETTINGS_URL}/${encodeURIComponent(key)}/history`, page, size, {
      scope: scope || undefined,
      cityCode: scope === 'CITY' ? cityCode?.trim() || undefined : undefined,
    });
  }

  /** Restores the state as of a history entry (the value it set). Exactly one of historyId / toVersion. */
  rollback(key: string, request: RollbackRequest): Observable<ChangeOutcome> {
    return this.api.post<ChangeOutcome, RollbackRequest>('config', `${CONFIG_SETTINGS_URL}/${encodeURIComponent(key)}/rollback`, request);
  }

  activeCities(): Observable<CityOption[]> {
    return this.api
      .get<CityOption[]>('config', CONFIG_CITIES_URL, { activeOnly: true })
      .pipe(map((cities) => (Array.isArray(cities) ? cities : [])));
  }

  /** Builds the PUT body from the edit form: typed value, optional ISO instant, city only for CITY scope. */
  buildSetRequest(def: SettingDefinition, form: SettingEditValues): SetSettingRequest {
    const request: SetSettingRequest = {
      scope: form.scope,
      value: toPayloadValue(def, form.value),
      reason: form.reason.trim().slice(0, REASON_MAX),
    };
    if (form.scope === 'CITY') request.cityCode = form.cityCode.trim().toUpperCase();
    const effective = this.toInstant(form.effectiveFrom);
    if (effective) request.effectiveFrom = effective;
    return request;
  }

  /** `datetime-local` text to an ISO-8601 instant; null when blank or invalid. */
  toInstant(local: string | null | undefined): string | null {
    if (!local) return null;
    const d = new Date(local);
    return Number.isNaN(d.getTime()) ? null : d.toISOString();
  }

  /** True when `local` is a valid date-time strictly in the future. */
  isFuture(local: string, now: number = Date.now()): boolean {
    const d = new Date(local);
    return !Number.isNaN(d.getTime()) && d.getTime() > now;
  }

  /** Groups by category (alphabetical), keeping the incoming order of items inside a group. */
  groupByCategory(items: readonly SettingSummary[]): SettingGroup[] {
    const map = new Map<string, SettingSummary[]>();
    for (const item of items) {
      const list = map.get(item.definition.category) ?? [];
      list.push(item);
      map.set(item.definition.category, list);
    }
    return [...map.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([category, list]) => ({ category, items: list }));
  }

  categoriesOf(items: readonly SettingSummary[]): string[] {
    return [...new Set(items.map((i) => i.definition.category))].sort((a, b) => a.localeCompare(b));
  }

  /** Toast text key (+ params) for the outcome of a change: applied now, scheduled, or sent for approval (202). */
  describeOutcome(outcome: ChangeOutcome): { key: string; params: Record<string, string> } {
    switch (outcome.status) {
      case 'PENDING_APPROVAL':
        return { key: 'adminConfigSettings.toast.sentForApproval', params: {} };
      case 'SCHEDULED':
        return { key: 'adminConfigSettings.toast.scheduled', params: { date: outcome.effectiveFrom ?? '' } };
      default:
        return { key: 'adminConfigSettings.toast.updated', params: {} };
    }
  }

  /** Cities without an override yet, for the "add city override" select. */
  availableCities(all: readonly CityOption[], overridden: readonly { cityCode: string | null }[]): CityOption[] {
    const taken = new Set(overridden.map((o) => o.cityCode));
    return all.filter((c) => !taken.has(c.code));
  }
}
