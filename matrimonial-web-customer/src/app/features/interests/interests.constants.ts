import { Interest, InterestCounterpart, InterestDirection, InterestStatus } from './interests.models';

export const INTERESTS_SCREEN_KEY = 'interests.list';

/** Interests per page (the API caps the size; this is a comfortable page). */
export const INTERESTS_PAGE_SIZE = 12;

/** Tabs of the list, in order. */
export const INTEREST_DIRECTIONS: readonly InterestDirection[] = ['received', 'sent'];

/** Filters offered above the list; '' means every status. */
export const INTEREST_STATUS_FILTERS: readonly ('' | InterestStatus)[] = ['', 'PENDING', 'ACCEPTED', 'DECLINED'];

/** Translation key of each status. */
export function interestStatusKey(status: InterestStatus): string {
  return `customerApp.interests.status.${status}`;
}

/** Tone of the status badge. */
export const INTEREST_STATUS_TONES: Readonly<Record<InterestStatus, 'success' | 'warning' | 'danger'>> = {
  PENDING: 'warning',
  ACCEPTED: 'success',
  DECLINED: 'danger',
};

/** The other person of an interest, depending on which tab the member is looking at. */
export function counterpartOf(interest: Interest, direction: InterestDirection): InterestCounterpart {
  return direction === 'received'
    ? { profileId: interest.senderProfileId, fullName: interest.senderFullName, photoId: interest.senderPrimaryPhotoId ?? null }
    : { profileId: interest.receiverProfileId, fullName: interest.receiverFullName, photoId: interest.receiverPrimaryPhotoId ?? null };
}
