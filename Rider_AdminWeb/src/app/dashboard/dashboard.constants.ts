import { RouKpiTrendMeaning } from 'rou-shared-lib';

/** How many notes the briefing banner shows next to its headline. */
export const ADMIN_DASHBOARD_BRIEFING_NOTES = 2;

/** The headline figures, in card order: where each value comes from, its icon, and its label/caption translation keys. */
export interface AdminKpiDefinition {
  key: 'activeDrivers' | 'liveRides' | 'todayRevenue' | 'pendingApprovals' | 'todayRides' | 'cancellations' | 'newUsers' | 'newDrivers';
  icon: string;
  link: string;
  tone: 'plain' | 'pending' | 'bad';
  trendMeaning?: RouKpiTrendMeaning;
}

export const ADMIN_KPI_DEFINITIONS: readonly AdminKpiDefinition[] = [
  { key: 'activeDrivers', icon: 'bi-car-front-fill', link: '/drivers', tone: 'plain' },
  { key: 'liveRides', icon: 'bi-activity', link: '/rides', tone: 'plain' },
  { key: 'todayRevenue', icon: 'bi-currency-rupee', link: '/finance', tone: 'plain' },
  { key: 'pendingApprovals', icon: 'bi-people-fill', link: '/drivers', tone: 'pending' },
  { key: 'todayRides', icon: 'bi-graph-up-arrow', link: '/rides', tone: 'plain' },
  { key: 'cancellations', icon: 'bi-x-circle-fill', link: '/rides', tone: 'bad' },
  { key: 'newUsers', icon: 'bi-person-plus-fill', link: '/customers', tone: 'plain' },
  { key: 'newDrivers', icon: 'bi-star-fill', link: '/drivers', tone: 'plain' },
];

/** Icons of the pending-approval rows of the decision list, by the key used in `pendingActions`. */
export const ADMIN_PENDING_ICONS: Readonly<Record<string, string>> = {
  drivers: 'bi-person-vcard',
  vendors: 'bi-shop',
  documents_resubmitted: 'bi-file-earmark-arrow-up',
};
