/** Minimal user details returned by the UAM batch lookup. */
export interface UserSummary {
  id: string;
  userName: string | null;
  displayName: string | null;
  email: string | null;
}
