import { EngagementPolicy } from '../core/models/engagement.models';
import { NAV_SECTIONS, NavAudience, NavItem, NavSection } from './nav-items.constants';

/**
 * The menu link for a URL: the item with the longest path that equals the URL's path or is a parent of it
 * (so `/profile/edit` resolves to "Profile").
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

/** The kind of member the engagement policy describes: agent-led (franchise-onboarded) or self-service (company-run). */
export function navAudience(policy: EngagementPolicy): NavAudience {
  return policy.mode === 'AGENT_LED' ? 'agentLed' : 'selfService';
}

/**
 * False when the item is for the other kind of member (`audience`), or needs a policy switch (chat, contact disclosure) that
 * the engagement policy turns off.
 */
export function isNavItemAllowed(item: NavItem, policy: EngagementPolicy): boolean {
  if (item.audience && item.audience !== navAudience(policy)) return false;
  if (item.feature === 'chat') return policy.chatAllowed;
  if (item.feature === 'contact') return policy.contactDisclosureAllowed;
  return true;
}

/** The item's label for this member: the agent-led wording when there is one and the member is agent-led. */
export function navItemLabelKey(item: NavItem, policy: EngagementPolicy): string {
  return navAudience(policy) === 'agentLed' && item.agentLedLabelKey ? item.agentLedLabelKey : item.labelKey;
}

/** The items this member sees, in order, each carrying the label meant for them (see {@link navItemLabelKey}). */
export function visibleNavItems(items: readonly NavItem[], policy: EngagementPolicy): NavItem[] {
  return items.filter((item) => isNavItemAllowed(item, policy)).map((item) => ({ ...item, labelKey: navItemLabelKey(item, policy) }));
}
