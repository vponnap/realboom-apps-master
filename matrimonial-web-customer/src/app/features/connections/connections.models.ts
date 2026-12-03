/** The lists of people around the member, all on one screen type. */
export type ConnectionKind = 'favorites' | 'viewers' | 'blocked' | 'referrals';

/** One person in a list. */
export interface ConnectionItem {
  profileId: string;
  fullName: string;
  photoId: string | null;
  /** When they were saved, viewed, blocked or referred. */
  when: string | null;
  /** Credits earned from a referral once that person was activated; null when not applicable or not yet earned. */
  rewardCredits: number | null;
}

/** matrimonial-api FavoriteProfileResponse. */
export interface FavoriteRow {
  profileId: string;
  fullName: string;
  favoritedAt: string;
  primaryPhotoId?: string | null;
}

/** matrimonial-api ProfileViewerResponse. */
export interface ViewerRow {
  profileId: string;
  fullName: string;
  primaryPhotoId?: string | null;
  viewedAt: string;
}

/** matrimonial-api BlockedProfileResponse. */
export interface BlockedRow {
  profileId: string;
  fullName: string;
  blockedAt: string;
}

/** matrimonial-api ReferredUserResponse. */
export interface ReferralRow {
  referredUserId: string;
  referredProfileId: string;
  referredProfileFullName: string;
  createdAt: string;
  rewardCredits?: number | null;
}
