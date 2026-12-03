import { BodyType, Diet, FamilyType, FamilyValues, Gender, MaritalStatus, ProfileCreatedBy } from '../profile/profile.models';
import { RouAmount } from 'rou-shared-lib';

/** One row of a search (matrimonial-api SearchResultResponse). */
export interface SearchResult {
  profileId: string;
  fullName: string;
  gender: Gender;
  age: number;
  city?: string | null;
  state?: string | null;
  community?: string | null;
  diet?: Diet | null;
  primaryPhotoId?: string | null;
}

/** One suggested profile (matrimonial-api MatchResponse). */
export interface MatchResult {
  profileId: string;
  fullName: string;
  gender: Gender;
  age: number;
  city?: string | null;
  state?: string | null;
  community?: string | null;
  score: number;
  primaryPhotoId?: string | null;
}

/** What a list card shows, whichever list it came from. */
export interface MemberSummary {
  profileId: string;
  fullName: string;
  age: number;
  place: string;
  community: string | null;
  photoId: string | null;
  /** How well the profile matches this member's preferences, 0 to 100; only suggestions know it. */
  matchPercent?: number | null;
}

/** Another member's profile, as far as their privacy settings let this member see it (OtherProfileResponse). */
export interface OtherProfile {
  id: string;
  fullName: string;
  gender: Gender;
  age: number;
  maritalStatus: MaritalStatus;
  city?: string | null;
  state?: string | null;
  country?: string | null;
  community?: string | null;
  religion?: string | null;
  photoIds: string[];
  emailVerified: boolean;
  phoneVerified: boolean;
  photoVerified: boolean;
  /** False when the member keeps the rest of their profile private: the fields below are then all missing. */
  fullProfileVisible: boolean;
  heightCm?: number | null;
  motherTongue?: string | null;
  education?: string | null;
  profession?: string | null;
  /** Annual income { code, value } (money stage 3). */
  annualIncome?: RouAmount | null;
  aboutMe?: string | null;
  diet?: Diet | null;
  gothram?: string | null;
  nakshatra?: string | null;
  bodyType?: BodyType | null;
  familyType?: FamilyType | null;
  familyValues?: FamilyValues | null;
  createdBy?: ProfileCreatedBy | null;
  /** Present only when the member shares contact details and this member has access to them. */
  /** Whom to call to be introduced; the member's own phone and email are never sent. */
  managingAgent?: ManagingAgent | null;
}

/** The search form's values; blank fields are not sent. */
export interface SearchFilters {
  name: string;
  minAge: number | null;
  maxAge: number | null;
  city: string;
  state: string;
  country: string;
  community: string;
  religion: string;
  education: string;
  profession: string;
  diet: string;
  familyType: string;
}

/** The agent who manages a member's profile (name is null when the agent has no profile of their own). */
export interface ManagingAgent {
  agentUserId: string;
  name?: string | null;
  phoneNumber?: string | null;
  email?: string | null;
}
