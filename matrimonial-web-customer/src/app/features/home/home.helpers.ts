import { RouChartSpec } from 'rou-shared-lib';
import { HomeStats, Kpi, MyProfile } from './home.models';

/** One thing the member can do to get more out of the app, with where to do it. */
export interface NextStep {
  key: 'photo' | 'details' | 'phone' | 'email';
  icon: string;
  labelKey: string;
  link: string;
  done: boolean;
}

/** The checklist shown on the home page: finish the profile, add photos, verify the phone and e-mail. */
export function nextSteps(profile: MyProfile): NextStep[] {
  return [
    { key: 'photo', icon: 'bi-camera', labelKey: 'customerApp.home.steps.photo', link: '/profile', done: (profile.photoIds?.length ?? 0) > 0 },
    { key: 'details', icon: 'bi-pencil-square', labelKey: 'customerApp.home.steps.details', link: '/profile/edit', done: profile.completionPercentage >= 100 },
    { key: 'phone', icon: 'bi-phone', labelKey: 'customerApp.home.steps.phone', link: '/settings', done: profile.phoneVerified },
    { key: 'email', icon: 'bi-envelope-check', labelKey: 'customerApp.home.steps.email', link: '/settings', done: profile.emailVerified },
  ];
}

/** Circumference of the completion ring (radius 42 in a 100 x 100 box). */
export const RING_LENGTH = 2 * Math.PI * 42;

/** The `stroke-dasharray` that fills the ring to `percent` (clamped to 0-100). */
export function ringDash(percent: number): string {
  const clamped = Math.min(100, Math.max(0, Number.isFinite(percent) ? percent : 0));
  const filled = (clamped / 100) * RING_LENGTH;
  return `${filled.toFixed(2)} ${RING_LENGTH.toFixed(2)}`;
}

/** The dashboard tiles for the loaded counts (`null` stats = not loaded yet: every tile then shows a dash). */
export function buildKpis(stats: HomeStats | null): Kpi[] {
  return [
    { key: 'pendingInterests', icon: 'bi-heart', labelKey: 'customerApp.home.stats.pendingInterests', link: '/interests', value: stats?.pendingInterests ?? null },
    { key: 'viewers', icon: 'bi-eye', labelKey: 'customerApp.nav.items.viewers', link: '/viewers', value: stats?.viewers ?? null },
    { key: 'favorites', icon: 'bi-star', labelKey: 'customerApp.nav.items.favorites', link: '/favorites', value: stats?.favorites ?? null },
    { key: 'conversations', icon: 'bi-chat-dots', labelKey: 'customerApp.messages.listTitle', link: '/messages', value: stats?.conversations ?? null },
  ];
}

/** Translates a key (the screen passes `TranslateService.instant`). */
export type HomeTranslate = (key: string) => string;

/** The checklist as a donut: steps done against steps left, with "done of total" in the middle. */
export function checklistSpec(steps: readonly NextStep[], t: HomeTranslate): RouChartSpec | null {
  if (steps.length === 0) {
    return null;
  }
  const done = steps.filter((step) => step.done).length;
  return {
    type: 'donut', series: [done, steps.length - done], labels: [t('customerApp.home.charts.done'), t('customerApp.home.charts.todo')],
    centerLabel: t('customerApp.home.charts.steps'), centerValue: `${done}/${steps.length}`,
  };
}

/** The activity counts as bars (a count that could not be read counts as zero); null until at least one count is above zero. */
export function activitySpec(kpis: readonly Kpi[], t: HomeTranslate): RouChartSpec | null {
  if (kpis.every((kpi) => !kpi.value)) {
    return null;
  }
  return { type: 'bar', series: [{ name: t('customerApp.home.charts.activitySeries'), data: kpis.map((kpi) => kpi.value ?? 0) }], labels: kpis.map((kpi) => t(kpi.labelKey)) };
}
