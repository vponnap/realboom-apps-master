/** UAM's self-service list of the signed-in account's organizations, under environment.apiUrl (authenticated only). */
export const MY_ORGANIZATIONS_PATH = '/uam/identity/me/organizations';

/** Claim of the access token that carries the organization the session works in. */
export const SESSION_TENANT_CLAIM = 'tenantId';

/** Where Rider_Web (and the standalone AdminWeb) keeps the access token. */
export const SESSION_ACCESS_TOKEN_STORAGE_KEY = 'access_token';
