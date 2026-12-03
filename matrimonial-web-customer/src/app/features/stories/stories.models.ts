/** matrimonial-api SuccessStoryResponse. */
export interface SuccessStory {
  id: string;
  submitterProfileId: string;
  submitterFullName: string;
  partnerProfileId: string;
  partnerFullName: string;
  title: string;
  story: string;
  status: 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED';
  createdAt: string;
  reviewNotes?: string | null;
}

/** What a submission carries (SubmitSuccessStoryRequest). */
export interface SuccessStoryInput {
  partnerProfileId: string;
  title: string;
  story: string;
}

/** Which list: the public wall of approved stories, or the member's own. */
export type StoryTab = 'wall' | 'mine';

/** A matched member the story can be about. */
export interface StoryPartner {
  profileId: string;
  fullName: string;
}
