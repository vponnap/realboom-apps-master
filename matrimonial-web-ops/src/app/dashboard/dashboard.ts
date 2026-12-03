import { Component, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

import { BarItem } from '../shared/components/bar-chart/bar-chart';
import { DonutSegment } from '../shared/components/donut-chart/donut-chart';
import { RouBriefingNote, RouChartSpec, RouDecisionItem } from 'rou-shared-lib';
import { AnalyticsSummary } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { cellAmount } from '../shared/utils/table-cells';
import { DASHBOARD_DONUTS_PER_ROW, DASHBOARD_I18N } from './dashboard.constants';
import { DashboardDonutCard, DashboardKpi, dashboardBriefing, donutSpec, inRows, kpisFromTiles, queueDecisions, totalsSpec } from './dashboard.helpers';

interface RevenueTile {
  labelKey: string;
  value: string;
  hintKey: string;
  hintParams?: Record<string, string | number>;
  icon: string;
}

interface DonutGroup {
  titleKey: string;
  icon: string;
  segments: DonutSegment[];
}

@Component({
  selector: 'app-dashboard',
  standalone: false,
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard implements OnInit {
  summary: AnalyticsSummary | null = null;
  loading = true;
  errorMessage: string | null = null;

  /** What the home draws, rebuilt once per read of the summary so the charts redraw only on new data. */
  kpis: DashboardKpi[] = [];
  totalsChart: RouChartSpec | null = null;
  donutRows: DashboardDonutCard[][] = [];
  decisions: RouDecisionItem[] = [];
  briefing: { headline: string; emphasis: string; notes: RouBriefingNote[] } = { headline: '', emphasis: '', notes: [] };

  private readonly translate = inject(TranslateService);

  constructor(private readonly api: ApiService) {}

  private t(key: string): string {
    return this.translate.instant(`${DASHBOARD_I18N}${key}`);
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    this.api.get<AnalyticsSummary>('/ops/analytics/summary').subscribe({
      next: (summary) => {
        this.summary = summary;
        this.rebuildView(summary);
        this.loading = false;
      },
      error: () => {
        this.errorMessage = this.t('errors.load');
        this.loading = false;
      },
    });
  }

  private rebuildView(summary: AnalyticsSummary): void {
    const t = (key: string, params?: Record<string, unknown>): string => this.translate.instant(key, params);
    this.kpis = kpisFromTiles(this.revenueTiles, t);
    this.totalsChart = totalsSpec(this.overviewBars, t(`${DASHBOARD_I18N}totals`));
    this.donutRows = inRows(
      this.donutGroups.map((group) => ({ title: t(group.titleKey), spec: donutSpec(group.segments, t(group.titleKey)) })),
      DASHBOARD_DONUTS_PER_ROW,
    );
    this.decisions = queueDecisions(summary, t);
    this.briefing = dashboardBriefing(summary, this.kpis, t);
  }

  /**
   * The money row. Gross and net are both shown rather than net alone: knowing that 8,000 of
   * 50,000 came back is a different signal from simply having collected 42,000.
   */
  get revenueTiles(): RevenueTile[] {
    const s = this.summary;
    if (!s) return [];
    const money = (amount: AnalyticsSummary['netCollected']) => cellAmount(amount);
    return [
      {
        labelKey: `${DASHBOARD_I18N}tiles.netCollected`,
        value: money(s.netCollected),
        hintKey: `${DASHBOARD_I18N}tiles.netCollectedHint`,
        hintParams: { gross: money(s.grossCollected), refunded: money(s.totalRefunded) },
        icon: 'bi-cash-stack',
      },
      {
        labelKey: `${DASHBOARD_I18N}tiles.successfulPayments`,
        value: `${s.succeededPayments}`,
        hintKey: `${DASHBOARD_I18N}tiles.successfulPaymentsHint`,
        hintParams: { pending: s.pendingPayments, failed: s.failedPayments },
        icon: 'bi-check2-circle',
      },
      {
        labelKey: `${DASHBOARD_I18N}tiles.refunds`,
        value: `${s.refundedPayments}`,
        hintKey: `${DASHBOARD_I18N}tiles.refundsHint`,
        hintParams: { amount: money(s.totalRefunded) },
        icon: 'bi-arrow-counterclockwise',
      },
      {
        labelKey: `${DASHBOARD_I18N}tiles.activeSubscriptions`,
        value: `${s.activeSubscriptions}`,
        hintKey: `${DASHBOARD_I18N}tiles.activeSubscriptionsHint`,
        icon: 'bi-award',
      },
    ];
  }

  get overviewBars(): BarItem[] {
    const s = this.summary;
    if (!s) return [];
    return [
      { label: this.t('bars.users'), value: s.totalUsers, color: 'var(--kumkum)' },
      { label: this.t('bars.profiles'), value: s.totalProfiles, color: 'var(--pasupu)' },
      { label: this.t('bars.interests'), value: s.totalInterests, color: 'var(--info)' },
      { label: this.t('bars.messages'), value: s.totalMessages, color: 'var(--success)' },
      { label: this.t('bars.referrals'), value: s.totalReferrals, color: 'var(--haldi)' },
    ];
  }

  get donutGroups(): DonutGroup[] {
    const s = this.summary;
    if (!s) return [];
    return [
      {
        titleKey: `${DASHBOARD_I18N}groups.users`,
        icon: 'bi-people-fill',
        segments: [
          { label: this.t('segments.active'), value: s.activeUsers, color: 'var(--success)' },
          { label: this.t('segments.deactivated'), value: s.deactivatedUsers, color: 'var(--warning)' },
          { label: this.t('segments.deleted'), value: s.deletedUsers, color: 'var(--danger)' },
        ],
      },
      {
        titleKey: `${DASHBOARD_I18N}groups.profiles`,
        icon: 'bi-person-vcard-fill',
        segments: [
          { label: this.t('segments.pendingReview'), value: s.pendingReviewProfiles, color: 'var(--warning)' },
          { label: this.t('segments.approved'), value: s.approvedProfiles, color: 'var(--success)' },
          { label: this.t('segments.rejected'), value: s.rejectedProfiles, color: 'var(--danger)' },
        ],
      },
      {
        titleKey: `${DASHBOARD_I18N}groups.interests`,
        icon: 'bi-heart-fill',
        segments: [
          { label: this.t('segments.pending'), value: s.pendingInterests, color: 'var(--warning)' },
          { label: this.t('segments.accepted'), value: s.acceptedInterests, color: 'var(--success)' },
          { label: this.t('segments.declined'), value: s.declinedInterests, color: 'var(--danger)' },
        ],
      },
      {
        titleKey: `${DASHBOARD_I18N}groups.reports`,
        icon: 'bi-shield-exclamation',
        segments: [
          { label: this.t('segments.pending'), value: s.pendingReports, color: 'var(--warning)' },
          { label: this.t('segments.actioned'), value: s.actionedReports, color: 'var(--info)' },
          { label: this.t('segments.dismissed'), value: s.dismissedReports, color: 'var(--gray-400)' },
        ],
      },
      {
        titleKey: `${DASHBOARD_I18N}groups.successStories`,
        icon: 'bi-stars',
        segments: [
          { label: this.t('segments.pending'), value: s.pendingSuccessStories, color: 'var(--warning)' },
          { label: this.t('segments.approved'), value: s.approvedSuccessStories, color: 'var(--success)' },
          { label: this.t('segments.rejected'), value: s.rejectedSuccessStories, color: 'var(--danger)' },
        ],
      },
    ];
  }
}
