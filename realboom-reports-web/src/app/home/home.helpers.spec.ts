import { formatShareSpec, homeKpis, outcomeSpec } from './home.helpers';

const t = (key: string, params?: Record<string, unknown>): string => (params ? `${key}|${JSON.stringify(params)}` : key);
const counts = {
  totalReportsGenerated: 10, totalReportsFailed: 2, xlsxGeneratedCount: 3, xlsxFailedCount: 1,
  csvGeneratedCount: 4, csvFailedCount: 0, pdfGeneratedCount: 3, pdfFailedCount: 1,
};

describe('reports home helpers', () => {
  it('builds the total card and one card per format with delivered and failed counts', () => {
    const kpis = homeKpis(counts, t);
    expect(kpis.map((k) => [k.key, k.value])).toEqual([['total', '10'], ['csv', '4'], ['xlsx', '3'], ['pdf', '3']]);
    expect(kpis[0].caption).toContain('"ok":8');
    expect(kpis[0].caption).toContain('"failed":2');
  });

  it('flags a card as a warning only while something failed', () => {
    expect(homeKpis(counts, t).map((k) => k.tone)).toEqual(['bad', 'plain', 'bad', 'bad']);
  });

  it('treats missing counters as zero', () => {
    const kpis = homeKpis({}, t);
    expect(kpis.every((k) => k.value === '0' && k.tone === 'plain')).toBe(true);
  });

  it('splits the generated reports over the formats as a donut with the total in the middle', () => {
    expect(formatShareSpec(counts, t)).toMatchObject({ type: 'donut', series: [4, 3, 3], centerValue: '10' });
    expect(formatShareSpec({}, t)).toBeNull();
  });

  it('stacks delivered over failed per format, and draws nothing when nothing was generated', () => {
    const spec = outcomeSpec(counts, t);
    expect(spec).toMatchObject({ type: 'bar', stacked: true });
    expect(spec?.series).toEqual([
      { name: 'reports.dashboard.home.ok', data: [4, 2, 2] },
      { name: 'reports.dashboard.home.failed', data: [0, 1, 1] },
    ]);
    expect(outcomeSpec({}, t)).toBeNull();
  });

  it('never draws a negative delivered count', () => {
    const spec = outcomeSpec({ csvGeneratedCount: 1, csvFailedCount: 3 }, t);
    expect((spec?.series as { data: number[] }[])[0].data[0]).toBe(0);
  });
});
