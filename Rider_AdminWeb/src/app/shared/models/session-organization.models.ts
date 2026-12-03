/** One organization of the signed-in account, as UAM lists it (`/uam/identity/me/organizations`). */
export interface SessionOrganization {
  tenantId: string;
  code: string;
  name: string;
}

/** UAM's response envelope. */
export interface UamEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject: T | null;
}
