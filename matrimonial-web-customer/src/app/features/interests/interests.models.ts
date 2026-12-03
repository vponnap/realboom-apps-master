export type InterestStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED';

/** Which list of interests: those sent to the member or those the member sent. */
export type InterestDirection = 'received' | 'sent';

/** matrimonial-api InterestResponse. */
export interface Interest {
  id: string;
  senderProfileId: string;
  senderFullName: string;
  senderPrimaryPhotoId?: string | null;
  receiverProfileId: string;
  receiverFullName: string;
  receiverPrimaryPhotoId?: string | null;
  status: InterestStatus;
  createdAt: string;
  updatedAt: string;
  /** Whether the two may message each other right now (not just whether the interest was accepted). */
  messagingAllowed: boolean;
}

/** The other person of an interest, from the member's point of view. */
export interface InterestCounterpart {
  profileId: string;
  fullName: string;
  photoId: string | null;
}
