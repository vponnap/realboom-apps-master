/** The user record Rider_Web saves under `user_data` after sign-in (only the fields the portal reads). */
export interface HostStoredUser {
  id?: string;
  email?: string;
  role?: string;
}

/** The signed-in user as the portal's screens see it. */
export interface OpsSessionUser {
  userId: string;
  email: string;
  /** UAM roles plus the portal roles (OPS / AGENT) derived from them, which screens and nav are written against. */
  roles: string[];
}
