/** Moderation state of a profile; only APPROVED profiles are visible to other members. */
export type ReviewStatus = 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED' | string;

/** A member's own profile, as much of matrimonial-api's ProfileResponse as the home page reads. */
export interface MyProfile {
  id: string;
  fullName: string;
  reviewStatus: ReviewStatus;
  completionPercentage: number;
  emailVerified: boolean;
  phoneVerified: boolean;
  photoVerified: boolean;
  photoIds?: string[];
}

/**
 * The counts on the home page's tiles. Each is null when that one request failed, so a single slow or failing
 * endpoint never hides the rest (the tile then shows a dash).
 */
export interface HomeStats {
  pendingInterests: number | null;
  viewers: number | null;
  favorites: number | null;
  conversations: number | null;
}

/** One tile of the home page's dashboard strip. */
export interface Kpi {
  key: keyof HomeStats;
  icon: string;
  labelKey: string;
  link: string;
  /** Null while unknown or when the request failed. */
  value: number | null;
}
