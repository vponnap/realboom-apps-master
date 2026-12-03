import { NAV_AREA_ALL, NAV_AREAS } from './nav-areas.constants';
import {
  areaOfSection, availableAreas, effectiveArea, inArea, parseStoredPaths, pushRecent, toggleFavourite,
} from './nav-areas.helpers';
import { NAV_ITEMS, NavItem } from './nav-items.constants';

const item = (section: NavItem['section']): NavItem => ({ path: '/x', icon: 'bi-x', label: 'l', section, permission: null });

describe('nav areas', () => {
  it('puts every section of the menu in one area or in the always-visible main section', () => {
    const unassigned = [...new Set(NAV_ITEMS.map((i) => i.section))].filter((s) => !areaOfSection(s));

    expect(unassigned).toEqual(['nav.sections.main']);
  });

  it('lists only the areas the user has items in, in menu order', () => {
    const areas = availableAreas([item('nav.sections.reports'), item('nav.sections.main'), item('nav.sections.walletAgent')]);

    expect(areas.map((a) => a.key)).toEqual(['wallet', 'reports']);
  });

  it('falls back to everything when the wanted area is not available', () => {
    const areas = NAV_AREAS.filter((a) => a.key === 'reports');

    expect(effectiveArea('reports', areas)).toBe('reports');
    expect(effectiveArea('wallet', areas)).toBe(NAV_AREA_ALL);
    expect(effectiveArea(NAV_AREA_ALL, areas)).toBe(NAV_AREA_ALL);
  });

  it('shows the main section in every area and the other sections only in their own', () => {
    expect(inArea(item('nav.sections.main'), 'reports')).toBe(true);
    expect(inArea(item('nav.sections.reports'), 'reports')).toBe(true);
    expect(inArea(item('nav.sections.wallet'), 'reports')).toBe(false);
    expect(inArea(item('nav.sections.wallet'), NAV_AREA_ALL)).toBe(true);
  });

  it('reads stored paths defensively', () => {
    expect(parseStoredPaths(null)).toEqual([]);
    expect(parseStoredPaths('not json')).toEqual([]);
    expect(parseStoredPaths('{"a":1}')).toEqual([]);
    expect(parseStoredPaths('["/a",1,"/b"]')).toEqual(['/a', '/b']);
  });

  it('keeps the recents newest first, without repeats, within the limit', () => {
    expect(pushRecent(['/a', '/b', '/c'], '/b', 3)).toEqual(['/b', '/a', '/c']);
    expect(pushRecent(['/a', '/b', '/c'], '/d', 3)).toEqual(['/d', '/a', '/b']);
  });

  it('adds and removes favourites and stops adding at the limit', () => {
    expect(toggleFavourite(['/a'], '/b', 2)).toEqual(['/a', '/b']);
    expect(toggleFavourite(['/a', '/b'], '/a', 2)).toEqual(['/b']);
    expect(toggleFavourite(['/a', '/b'], '/c', 2)).toEqual(['/a', '/b']);
  });
});
