import { ConnectionKind } from './connections.models';

/** Audit screen keys (never rename or translate once released). */
export const CONNECTION_SCREEN_KEYS: Readonly<Record<ConnectionKind, string>> = {
  favorites: 'connections.favorites',
  viewers: 'connections.viewers',
  blocked: 'connections.blocked',
  referrals: 'connections.referrals',
};

/** Rows per page. */
export const CONNECTIONS_PAGE_SIZE = 20;

/** Route data key naming which list a route shows. */
export const CONNECTION_KIND_DATA_KEY = 'kind';

/** matrimonial-api paths of each list. */
export const CONNECTION_PATHS: Readonly<Record<ConnectionKind, string>> = {
  favorites: '/profiles/favorites',
  viewers: '/profiles/me/viewers',
  blocked: '/profiles/blocked',
  referrals: '/profiles/me/referrals',
};

/** Translation namespace of each list (`customerApp.connections.<kind>.*`). */
export function connectionKey(kind: ConnectionKind, leaf: string): string {
  return `customerApp.connections.${kind}.${leaf}`;
}

/** How many favourites are read to tell whether one profile is among them. */
export const FAVORITES_LOOKUP_SIZE = 200;
