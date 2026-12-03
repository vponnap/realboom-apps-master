import { NAV_SECTIONS } from './nav-items.constants';
import { findNavItemForUrl, visibleNavSections } from './nav-items.utils';

describe('nav-items utils', () => {
  it('resolves a URL to the most specific menu link', () => {
    expect(findNavItemForUrl('/admin')?.path).toBe('/admin');
    expect(findNavItemForUrl('/admin/journals/42?tab=history')?.path).toBe('/admin/journals');
    expect(findNavItemForUrl('/agent/')?.path).toBe('/agent');
    expect(findNavItemForUrl('/administrator')).toBeUndefined();
    expect(findNavItemForUrl('/login')).toBeUndefined();
  });

  it('keeps every section when all is allowed and drops empty ones', () => {
    expect(visibleNavSections(() => true).length).toBe(NAV_SECTIONS.length);
    expect(visibleNavSections((key) => key.startsWith('view_wallet_')).map((s) => s.id)).toEqual(['configuration', 'operations']);
    expect(visibleNavSections(() => false)).toEqual([]);
  });

  it('has a unique path per link', () => {
    const paths = NAV_SECTIONS.flatMap((s) => s.items.map((i) => i.path));
    expect(new Set(paths).size).toBe(paths.length);
  });
});
