import { DataPager } from './data-pager';

describe('DataPager', () => {
  function pager(over: Partial<DataPager> = {}): { p: DataPager; pages: number[]; sizes: number[] } {
    const p = new DataPager();
    Object.assign(p, { page: 2, pageSize: 10, total: 45 }, over);
    const pages: number[] = [];
    const sizes: number[] = [];
    p.pageChange.subscribe((n) => pages.push(n));
    p.pageSizeChange.subscribe((n) => sizes.push(n));
    return { p, pages, sizes };
  }

  it('derives pages, range and navigation flags', () => {
    const { p } = pager();
    expect(p.pages).toBe(5);
    expect(p.current).toBe(2);
    expect(p.start).toBe(11);
    expect(p.end).toBe(20);
    expect(p.hasPrevious).toBe(true);
    expect(p.hasNext).toBe(true);
  });

  it('shows an empty range for no rows and clamps an out-of-range page', () => {
    const empty = pager({ total: 0, page: 4 }).p;
    expect(empty.pages).toBe(1);
    expect(empty.current).toBe(1);
    expect(empty.start).toBe(0);
    expect(empty.end).toBe(0);
    expect(empty.hasNext).toBe(false);
    expect(pager({ page: 99 }).p.current).toBe(5);
    expect(pager({ page: 0 }).p.current).toBe(1);
    expect(pager({ pageSize: 0, total: 3 }).p.pages).toBe(3);
  });

  it('ends the last range at the total', () => {
    expect(pager({ page: 5 }).p.end).toBe(45);
  });

  it('emits a clamped target page, but not for the current page or when disabled', () => {
    const { p, pages } = pager();
    p.go(3);
    p.go(2);
    p.go(100);
    p.go(-4);
    expect(pages).toEqual([3, 5, 1]);
    p.disabled = true;
    p.go(4);
    expect(pages).toHaveLength(3);
  });

  it('emits a valid new page size only', () => {
    const { p, sizes } = pager();
    p.changeSize('20');
    p.changeSize(10);
    p.changeSize('abc');
    p.changeSize(0);
    p.changeSize(-5);
    expect(sizes).toEqual([20]);
    p.disabled = true;
    p.changeSize(50);
    expect(sizes).toEqual([20]);
  });
});
