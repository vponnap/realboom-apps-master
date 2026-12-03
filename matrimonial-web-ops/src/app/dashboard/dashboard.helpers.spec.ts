import { describe, expect, it } from 'vitest';
import { AnalyticsSummary } from '../shared/models/models';
import { DashboardKpi, dashboardBriefing, donutSpec, inRows, kpisFromTiles, queueDecisions, totalsSpec } from './dashboard.helpers';

const t = (key: string, params?: Record<string, unknown>): string => (params ? `${key}|${JSON.stringify(params)}` : key);
const summary = (over: Partial<AnalyticsSummary> = {}): AnalyticsSummary =>
  ({ pendingReviewProfiles: 3, pendingReports: 0, pendingSuccessStories: 2, ...over }) as AnalyticsSummary;

describe('dashboard helpers', () => {
  it('turns money tiles into KPI cards and flags non-zero refunds', () => {
    const tiles = [
      { labelKey: 'x.tiles.netCollected', value: 'INR 5', hintKey: 'h1', hintParams: { a: 1 }, icon: 'bi-a' },
      { labelKey: 'x.tiles.refunds', value: '3', hintKey: 'h2', icon: 'bi-b' },
      { labelKey: 'x.tiles.refunds', value: '0', hintKey: 'h3', icon: 'bi-c' },
    ];
    const kpis = kpisFromTiles(tiles, t);
    expect(kpis.map((k) => k.tone)).toEqual(['plain', 'pending', 'plain']);
    expect(kpis[0]).toMatchObject({ label: 'x.tiles.netCollected', value: 'INR 5', icon: 'bi-a' });
    expect(kpis[0].caption).toContain('"a":1');
  });

  it('ranks the totals as horizontal bars, and draws nothing when all are zero', () => {
    expect(totalsSpec([{ label: 'A', value: 0, color: '' }, { label: 'B', value: 0, color: '' }], 'Totals')).toBeNull();
    expect(totalsSpec([{ label: 'A', value: 4, color: '' }, { label: 'B', value: 9, color: '' }], 'Totals'))
      .toEqual({ type: 'bar', horizontal: true, series: [{ name: 'Totals', data: [4, 9] }], labels: ['A', 'B'] });
  });

  it('draws a donut with the total in the middle, and nothing for an empty group', () => {
    expect(donutSpec([{ label: 'a', value: 0 }], 'Users')).toBeNull();
    expect(donutSpec([{ label: 'a', value: 6 }, { label: 'b', value: 4 }], 'Users'))
      .toEqual({ type: 'donut', series: [6, 4], labels: ['a', 'b'], centerLabel: 'Users', centerValue: '10' });
  });

  it('splits cards into rows of at most the given size', () => {
    expect(inRows([1, 2, 3, 4, 5], 3)).toEqual([[1, 2, 3], [4, 5]]);
    expect(inRows([], 3)).toEqual([]);
  });

  it('lists only the moderation queues that hold something', () => {
    const items = queueDecisions(summary(), t);
    expect(items.map((i) => [i.id, i.tag, i.link])).toEqual([['pendingReviewProfiles', '3', '../profile-review'], ['pendingSuccessStories', '2', '../success-stories']]);
    expect(items[0].tagTone).toBe('pending');
    expect(queueDecisions(summary({ pendingReviewProfiles: 0, pendingSuccessStories: 0 }), t)).toEqual([]);
  });

  it('says how many items wait, with the money figures as notes', () => {
    const kpis: DashboardKpi[] = [1, 2, 3].map((n) => ({ label: `L${n}`, value: `${n}`, caption: '', icon: `bi-${n}`, tone: 'plain' as const }));
    const waiting = dashboardBriefing(summary(), kpis, t);
    expect(waiting.headline).toBe('matrimonyOps.dashboard.home.briefing.headline');
    expect(waiting.emphasis).toContain('"count":5');
    expect(waiting.notes).toEqual([{ icon: 'bi-1', text: 'L1: 1' }, { icon: 'bi-2', text: 'L2: 2' }]);
  });

  it('says everything is clear when nothing waits', () => {
    const clear = dashboardBriefing(summary({ pendingReviewProfiles: 0, pendingSuccessStories: 0 }), [], t);
    expect(clear).toEqual({ headline: 'matrimonyOps.dashboard.home.briefing.clear', emphasis: '', notes: [] });
  });
});
