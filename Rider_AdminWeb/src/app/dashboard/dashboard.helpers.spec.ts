import { describe, expect, it } from 'vitest';
import { ADMIN_KPI_DEFINITIONS } from './dashboard.constants';
import { dashboardBriefing, dashboardKpiCards, pendingDecisions, rideHourSpec, statusSpec } from './dashboard.helpers';

const t = (key: string, params?: Record<string, unknown>): string => (params ? `${key}|${JSON.stringify(params)}` : key);
const live = { active_drivers: 4, live_rides: 2 };
const today = { revenue: { code: 'INR', value: 125000 }, total_rides: 10, avg_fare: { code: 'INR', value: 120 }, cancellations: 0, new_users: 3, new_driver_signups: 2 };
const pending = { drivers: 3, vendors: 2, documents_resubmitted: 1 };
const actions = [
  { label: 'dashboard.pendingActions.driverKyc', key: 'drivers', link: '/drivers' },
  { label: 'dashboard.pendingActions.vendorApprovals', key: 'vendors', link: '/vendors' },
  { label: 'dashboard.pendingActions.documentResubmissions', key: 'documents_resubmitted', link: '/drivers' },
];

describe('dashboard helpers', () => {
  it('still reads a legacy bare-number revenue during the rollout', () => {
    const legacy = { ...today, revenue: 125000 as unknown as typeof today.revenue };
    expect(dashboardKpiCards(live, legacy, pending, t)[2].value).toContain('1.3L');
  });

  it('builds one KPI card per definition with formatted values and captions', () => {
    const cards = dashboardKpiCards(live, today, pending, t);
    expect(cards.map((c) => c.key)).toEqual(ADMIN_KPI_DEFINITIONS.map((d) => d.key));
    expect(cards[0]).toMatchObject({ value: '4', label: 'dashboard.kpis.activeDrivers.label', link: '/drivers' });
    expect(cards[2].value).toContain('1.3L');
    expect(cards[2].caption).toContain('"count":10');
    expect(cards[3]).toMatchObject({ value: '5', tone: 'pending' });
    expect(cards[4].caption).toContain('₹120');
    expect(cards[3].caption).toContain('"vendors":2');
  });

  it('only warns about queues and cancellations when they are not zero', () => {
    const cards = dashboardKpiCards(live, { ...today, cancellations: 4 }, { drivers: 0, vendors: 0, documents_resubmitted: 0 }, t);
    expect(cards.find((c) => c.key === 'pendingApprovals')?.tone).toBe('plain');
    expect(cards.find((c) => c.key === 'cancellations')).toMatchObject({ tone: 'bad', value: '4' });
    expect(dashboardKpiCards(live, today, pending, t).find((c) => c.key === 'cancellations')?.tone).toBe('plain');
  });

  it('treats missing numbers as zero', () => {
    const cards = dashboardKpiCards({} as never, {} as never, {} as never, t);
    expect(cards.every((c) => c.value === '0' || c.value.endsWith('0'))).toBe(true);
  });

  it('draws rides per hour as bars, and nothing without data', () => {
    expect(rideHourSpec([], 'Rides')).toBeNull();
    expect(rideHourSpec([{ name: '8am', rides: 5 }, { name: '9am', rides: 9 }], 'Rides'))
      .toEqual({ type: 'bar', series: [{ name: 'Rides', data: [5, 9] }], labels: ['8am', '9am'] });
  });

  it('draws the ride status donut with translated labels and the total, and nothing for zero rides', () => {
    const rows = [{ name: 'a', value: 30, color: '#0f0', percentage: 75 }, { name: 'b', value: 10, color: '#f00', percentage: 25 }];
    expect(statusSpec(rows, t)).toEqual({ type: 'donut', series: [30, 10], labels: ['a', 'b'], centerLabel: 'dashboard.charts.statusBreakdown.total', centerValue: '40' });
    expect(statusSpec([{ name: 'a', value: 0, color: '', percentage: 0 }], t)).toBeNull();
    expect(statusSpec([], t)).toBeNull();
  });

  it('lists only the approval queues that hold something', () => {
    const items = pendingDecisions({ drivers: 3, vendors: 0, documents_resubmitted: 1 }, actions, t);
    expect(items.map((i) => [i.id, i.tag, i.link])).toEqual([['drivers', '3', '/drivers'], ['documents_resubmitted', '1', '/drivers']]);
    expect(items[0]).toMatchObject({ tagTone: 'pending', actionLabel: 'adminDashboard.review', title: 'dashboard.pendingActions.driverKyc' });
    expect(pendingDecisions({ drivers: 0, vendors: 0, documents_resubmitted: 0 }, actions, t)).toEqual([]);
  });

  it('falls back to a generic icon for an unknown queue', () => {
    const items = pendingDecisions(pending, [{ label: 'x', key: 'unknown', link: '/x' }], t);
    expect(items).toEqual([]);
    expect(pendingDecisions({ ...pending, unknown: 2 } as never, [{ label: 'x', key: 'unknown', link: '/x' }], t)[0].icon).toBe('bi-hourglass-split');
  });

  it('says how many approvals wait, with live counts as notes', () => {
    const waiting = dashboardBriefing(pending, live, t);
    expect(waiting.headline).toBe('adminDashboard.briefing.headline');
    expect(waiting.emphasis).toContain('"count":6');
    expect(waiting.notes.map((n) => n.link)).toEqual(['/drivers', '/rides']);
  });

  it('says everything is under control when nothing waits', () => {
    const clear = dashboardBriefing({ drivers: 0, vendors: 0, documents_resubmitted: 0 }, {} as never, t);
    expect(clear).toMatchObject({ headline: 'adminDashboard.briefing.clear', emphasis: '' });
    expect(clear.notes[0].text).toContain('"count":0');
  });
});
