import { NAV_SECTIONS, NavItem, NavSection } from './nav-items.constants';

/** The sections with only the links `canAccess` allows; sections left empty are dropped. */
export function visibleNavSections(
  canAccess: (permission: string) => boolean,
  sections: readonly NavSection[] = NAV_SECTIONS,
): NavSection[] {
  return sections
    .map((section) => ({ ...section, items: section.items.filter((item) => canAccess(item.permission)) }))
    .filter((section) => section.items.length > 0);
}

/**
 * The menu link for a URL: the item with the longest path that equals the URL's path or is a parent of it
 * (so `/admin/users/42` resolves to "User wallets", and `/admin` to "Overview").
 */
export function findNavItemForUrl(url: string, sections: readonly NavSection[] = NAV_SECTIONS): NavItem | undefined {
  const path = url.split(/[?#;]/)[0].replace(/\/+$/, '') || '/';
  let best: NavItem | undefined;
  for (const item of sections.flatMap((section) => section.items)) {
    const matches = path === item.path || path.startsWith(`${item.path}/`);
    if (matches && (!best || item.path.length > best.path.length)) {
      best = item;
    }
  }
  return best;
}
