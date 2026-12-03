import { describe, expect, it } from 'vitest';
import { activitySpec, buildKpis, checklistSpec, nextSteps, ringDash, RING_LENGTH } from './home.helpers';
import { MyProfile } from './home.models';

const base: MyProfile = {
  id: 'p1',
  fullName: 'Asha',
  reviewStatus: 'APPROVED',
  completionPercentage: 60,
  emailVerified: true,
  phoneVerified: false,
  photoVerified: false,
  photoIds: [],
};

describe('home.helpers', () => {
  it('marks each next step done from the profile', () => {
    const steps = nextSteps({ ...base, photoIds: ['a'], completionPercentage: 100 });
    expect(steps.map((s) => [s.key, s.done])).toEqual([
      ['photo', true],
      ['details', true],
      ['phone', false],
      ['email', true],
    ]);
  });

  it('treats a missing photo list as no photos', () => {
    const steps = nextSteps({ ...base, photoIds: undefined });
    expect(steps.find((s) => s.key === 'photo')?.done).toBe(false);
  });

  it('points each step at the screen where it is done', () => {
    const links = Object.fromEntries(nextSteps(base).map((s) => [s.key, s.link]));
    expect(links).toEqual({ photo: '/profile', details: '/profile/edit', phone: '/settings', email: '/settings' });
  });

  it('fills the ring in proportion and clamps out-of-range values', () => {
    expect(ringDash(0)).toBe(`0.00 ${RING_LENGTH.toFixed(2)}`);
    expect(ringDash(100)).toBe(`${RING_LENGTH.toFixed(2)} ${RING_LENGTH.toFixed(2)}`);
    expect(ringDash(150)).toBe(ringDash(100));
    expect(ringDash(-5)).toBe(ringDash(0));
    expect(ringDash(Number.NaN)).toBe(ringDash(0));
  });

  it('builds the four dashboard tiles, with a dash (null) where a count is missing', () => {
    const tiles = buildKpis({ pendingInterests: 3, viewers: null, favorites: 0, conversations: 12 });
    expect(tiles.map((k) => [k.key, k.value])).toEqual([
      ['pendingInterests', 3],
      ['viewers', null],
      ['favorites', 0],
      ['conversations', 12],
    ]);
    expect(buildKpis(null).every((k) => k.value === null)).toBe(true);
    expect(tiles.map((k) => k.link)).toEqual(['/interests', '/viewers', '/favorites', '/messages']);
  });
});

describe('home charts', () => {
  const t = (key: string): string => key;
  const profile = { id: 'p', fullName: 'A', reviewStatus: 'APPROVED', completionPercentage: 100, emailVerified: true, phoneVerified: false, photoVerified: false, photoIds: ['x'] };

  it('draws the checklist as done against to-do with the fraction in the middle', () => {
    expect(checklistSpec(nextSteps(profile), t)).toEqual({
      type: 'donut', series: [3, 1], labels: ['customerApp.home.charts.done', 'customerApp.home.charts.todo'],
      centerLabel: 'customerApp.home.charts.steps', centerValue: '3/4',
    });
    expect(checklistSpec([], t)).toBeNull();
  });

  it('draws the activity counts as bars, treating a failed count as zero, and nothing while all are zero', () => {
    const spec = activitySpec(buildKpis({ pendingInterests: 3, viewers: 7, favorites: null, conversations: 0 }), t);
    expect(spec).toMatchObject({ type: 'bar', series: [{ data: [3, 7, 0, 0] }] });
    expect(spec?.labels).toHaveLength(4);
    expect(activitySpec(buildKpis({ pendingInterests: 0, viewers: 0, favorites: null, conversations: 0 }), t)).toBeNull();
    expect(activitySpec(buildKpis(null), t)).toBeNull();
  });
});
