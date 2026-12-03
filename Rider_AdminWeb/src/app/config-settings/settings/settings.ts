import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import {
  RISK_FILTERS,
  RISK_LABEL_KEYS,
  SEARCH_DEBOUNCE_MS,
  SETTINGS_STAT_TILES,
  SETTINGS_TABLE_COLUMNS,
  SettingsStatField,
} from './config-settings.constants';
import { ConfigSettingsService } from './config-settings.service';
import { FormattedValue, Risk, SettingGroup, SettingSummary } from './config-settings.models';
import { formatValue, humanizeKey } from './setting-value.formatter';

type SettingsStats = Record<SettingsStatField, number>;

/** Settings catalog grouped by category, with search, category and risk filters. */
@Component({
  selector: 'app-settings',
  standalone: false,
  templateUrl: './settings.html',
  styleUrl: './settings.scss',
})
export class SettingsList implements OnInit, OnDestroy {
  private readonly service = inject(ConfigSettingsService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<void>();
  private seq = 0;

  readonly riskFilters = RISK_FILTERS;
  readonly riskKeys = RISK_LABEL_KEYS;
  /** Columns of every category table; built once with translated headings and plain-text renderers. */
  columns: RouCommonTableColumn<SettingSummary>[] = [];

  q = '';
  category = '';
  risk: Risk | '' = '';
  /** Unfiltered-by-category set used to fill the category select. */
  categories: string[] = [];
  groups: SettingGroup[] = [];
  count = 0;
  loading = false;
  errorMessage = '';
  collapsed = new Set<string>();
  /** Catalog totals for the stat cards; only refreshed from unfiltered loads so they do not shrink with filters. */
  stats: SettingsStats = { total: 0, high: 0, pending: 0, cityOverridable: 0 };
  /** Headline tiles built from `stats`. */
  statCards: RouStatCardItem[] = [];

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.search$.pipe(debounceTime(SEARCH_DEBOUNCE_MS), takeUntil(this.destroy$)).subscribe(() => this.load());
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onSearch(): void {
    this.search$.next();
  }

  load(): void {
    const seq = ++this.seq;
    this.loading = true;
    this.errorMessage = '';
    this.service
      .listAll({ q: this.q, category: this.category, risk: this.risk })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (items) => {
          if (seq !== this.seq) return;
          this.groups = this.service.groupByCategory(items);
          this.count = items.length;
          if (!this.category) this.categories = this.service.categoriesOf(items);
          if (!this.hasFilters) {
            this.stats = this.statsOf(items);
            this.statCards = this.buildStatCards(this.stats);
          }
          this.loading = false;
        },
        error: (err: unknown) => {
          if (seq !== this.seq) return;
          this.groups = [];
          this.count = 0;
          this.loading = false;
          this.errorMessage = this.errors.messageFor(err, 'adminConfigSettings.list.loadError');
        },
      });
  }

  get hasFilters(): boolean {
    return !!(this.q.trim() || this.category || this.risk);
  }

  clearFilters(): void {
    this.q = '';
    this.category = '';
    this.risk = '';
    this.load();
  }

  private statsOf(items: SettingSummary[]): SettingsStats {
    return {
      total: items.length,
      high: items.filter((i) => i.definition.risk === 'HIGH').length,
      pending: items.filter((i) => !!i.globalValue?.pending).length,
      cityOverridable: items.filter((i) => i.definition.cityOverridable).length,
    };
  }

  private buildStatCards(stats: SettingsStats): RouStatCardItem[] {
    return SETTINGS_STAT_TILES.map((t) => ({ label: this.translate.instant(t.labelKey), value: stats[t.field], icon: t.icon, tone: t.tone }));
  }

  title(item: SettingSummary): string {
    return humanizeKey(item.definition.key);
  }

  toggle(category: string): void {
    if (this.collapsed.has(category)) this.collapsed.delete(category);
    else this.collapsed.add(category);
  }

  /** Row click: open the setting's detail page (same target as the row's View link). */
  open(item: SettingSummary): void {
    void this.router.navigate([item.definition.key], { relativeTo: this.route });
  }

  display(item: SettingSummary): FormattedValue {
    return formatValue(item.definition, item.effectiveGlobal);
  }

  riskLabel(risk: string): string {
    const key = RISK_LABEL_KEYS[risk];
    return key ? this.translate.instant(key) : risk;
  }

  trackCategory(_: number, group: SettingGroup): string {
    return group.category;
  }

  private buildColumns(): RouCommonTableColumn<SettingSummary>[] {
    const t = (key: string, params?: Record<string, unknown>): string => this.translate.instant(key, params);
    const renders: Readonly<Record<string, (row: SettingSummary) => string>> = {
      'definition.key': (item) => this.title(item),
      keyCode: (item) => item.definition.key,
      'definition.description': (item) => item.definition.description ?? '',
      effectiveGlobal: (item) => {
        const v = this.display(item);
        if (v.textKey) return t(v.textKey);
        if (!v.text) return t('adminShared.fields.none');
        return v.unit ? `${v.text} ${v.unit}` : v.text;
      },
      source: (item) => {
        const parts: string[] = [];
        const p = item.globalValue?.pending;
        if (p) parts.push(t(p.changeRequestId ? 'adminConfigSettings.pending.awaitingApproval' : 'adminConfigSettings.pending.scheduled'));
        if (item.cityOverrideCount > 0) parts.push(t('adminConfigSettings.source.cities', { count: item.cityOverrideCount }));
        if (!item.globalValue && item.cityOverrideCount === 0) parts.push(t('adminConfigSettings.source.default'));
        return parts.join(' · ');
      },
      'definition.risk': (item) => this.riskLabel(item.definition.risk),
    };
    return SETTINGS_TABLE_COLUMNS.map((c) => ({ key: c.key, label: t(c.labelKey), render: renders[c.key] }));
  }
}
