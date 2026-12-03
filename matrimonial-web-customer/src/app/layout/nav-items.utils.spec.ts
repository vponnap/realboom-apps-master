import { describe, expect, it } from 'vitest';
import { NAV_SECTIONS } from './nav-items.constants';
import { ENGAGEMENT_FALLBACK } from '../core/constants/engagement.constants';
import { EngagementPolicy } from '../core/models/engagement.models';
import { findNavItemForUrl, navAudience, navItemLabelKey, visibleNavItems } from './nav-items.utils';

describe('nav-items.utils', () => {
  it('finds the menu link for a URL, ignoring query string, fragment and trailing slash', () => {
    expect(findNavItemForUrl('/home')?.labelKey).toBe('customerApp.nav.items.home');
    expect(findNavItemForUrl('/home/?tab=1#top')?.labelKey).toBe('customerApp.nav.items.home');
  });

  it('does not match a path that only shares a prefix of characters', () => {
    expect(findNavItemForUrl('/homepage')).toBeUndefined();
  });

  it('gives every link a unique path and a label key under customerApp.nav', () => {
    const items = NAV_SECTIONS.flatMap((s) => s.items);
    expect(new Set(items.map((i) => i.path)).size).toBe(items.length);
    for (const item of items) expect(item.labelKey.startsWith('customerApp.nav.items.'), item.path).toBe(true);
  });

  describe('menu by kind of member', () => {
    const all = NAV_SECTIONS.flatMap((s) => s.items);
    const selfService: EngagementPolicy = { ...ENGAGEMENT_FALLBACK, mode: 'SELF_SERVICE', operatingModel: 'DIRECT' };
    // An agent-led member: the server switches chat and contact sharing off as well.
    const agentLed: EngagementPolicy = { ...ENGAGEMENT_FALLBACK, mode: 'AGENT_LED', operatingModel: 'FRANCHISE', chatAllowed: false, contactDisclosureAllowed: false };
    const paths = (policy: EngagementPolicy) => visibleNavItems(all, policy).map((i) => i.path);

    it('reads the kind of member from the engagement mode', () => {
      expect(navAudience(selfService)).toBe('selfService');
      expect(navAudience(agentLed)).toBe('agentLed');
    });

    it('gives a company-run (self-service) member the full self-service menu, without the agent pages', () => {
      expect(paths(selfService)).toEqual(all.filter((i) => i.audience !== 'agentLed').map((i) => i.path));
      expect(paths(selfService)).not.toContain('/settings/preferences');
    expect(paths(selfService)).not.toContain('/my-agent');
      expect(navItemLabelKey(all.find((i) => i.path === '/interests')!, selfService)).toBe('customerApp.nav.items.interests');
    });

    it('gives an agent-onboarded member the agent journey and none of the self-service screens', () => {
      expect(paths(agentLed)).toEqual([
        '/home', '/search', '/interests', '/profile',
        '/favorites', '/settings/preferences', '/stories', '/my-agent', '/help', '/settings',
      ]);
      const interests = visibleNavItems(all, agentLed).find((i) => i.path === '/interests');
      expect(interests?.labelKey).toBe('customerApp.nav.items.agentRequests');
    });
  });
});
