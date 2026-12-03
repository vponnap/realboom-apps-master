import { RouAmount } from 'rou-shared-lib';
/** Closed value sets of matrimonial-api (DomainEnums); the codes go to and come from the API untranslated. */
export type Gender = 'MALE' | 'FEMALE';
export type MaritalStatus = 'NEVER_MARRIED' | 'DIVORCED' | 'WIDOWED' | 'AWAITING_DIVORCE';
export type Diet = 'VEGETARIAN' | 'NON_VEGETARIAN' | 'EGGETARIAN' | 'VEGAN';
export type BodyType = 'SLIM' | 'AVERAGE' | 'ATHLETIC' | 'HEAVY';
export type FamilyType = 'NUCLEAR' | 'JOINT';
export type FamilyValues = 'TRADITIONAL' | 'MODERATE' | 'LIBERAL';
export type ProfileCreatedBy = 'SELF' | 'PARENT' | 'SIBLING' | 'RELATIVE' | 'FRIEND';
/** Moderation state; only APPROVED profiles are visible to other members. */
export type ReviewStatus = 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED';

/** Categories of the platform's managed dropdown values (`/config/options?category=`). */
export type ConfigCategory =
  | 'COMMUNITY'
  | 'RELIGION'
  | 'EDUCATION'
  | 'PROFESSION'
  | 'MOTHER_TONGUE'
  | 'GOTHRAM'
  | 'NAKSHATRA'
  | 'COUNTRY'
  | 'STATE'
  | 'CITY';

/** The member's own profile (matrimonial-api ProfileResponse). */
export interface ProfileDetail {
  id: string;
  fullName: string;
  gender: Gender;
  dateOfBirth: string;
  maritalStatus: MaritalStatus;
  heightCm?: number | null;
  community?: string | null;
  religion?: string | null;
  motherTongue?: string | null;
  education?: string | null;
  profession?: string | null;
  /** Annual income { code, value } (money stage 3). */
  annualIncome?: RouAmount | null;
  country?: string | null;
  state?: string | null;
  city?: string | null;
  aboutMe?: string | null;
  diet?: Diet | null;
  gothram?: string | null;
  nakshatra?: string | null;
  bodyType?: BodyType | null;
  familyType?: FamilyType | null;
  familyValues?: FamilyValues | null;
  createdBy?: ProfileCreatedBy | null;
  photoIds: string[];
  /** The code other people give when they sign up through this member (rewards credits). */
  referralCode?: string | null;
  reviewStatus: ReviewStatus;
  completionPercentage: number;
  emailVerified: boolean;
  phoneVerified: boolean;
  photoVerified: boolean;
}

/** What create and update send (matrimonial-api CreateProfileRequest); blank optional fields are omitted. */
export interface ProfileInput {
  fullName: string;
  gender: Gender;
  dateOfBirth: string;
  maritalStatus: MaritalStatus;
  heightCm?: number;
  community?: string;
  religion?: string;
  motherTongue?: string;
  education?: string;
  profession?: string;
  /** Annual income { code, value }; left out when blank. */
  annualIncome?: RouAmount;
  country?: string;
  state?: string;
  city?: string;
  aboutMe?: string;
  diet?: Diet;
  gothram?: string;
  nakshatra?: string;
  bodyType?: BodyType;
  familyType?: FamilyType;
  familyValues?: FamilyValues;
  createdBy?: ProfileCreatedBy;
}

/** One page of platform config options. */
export interface ConfigOptionPage {
  content: { value: string; active: boolean; parentValue?: string | null }[];
}

/** A state or city with the country or state it sits under. */
export interface GeoOption {
  value: string;
  parent: string;
}

/** The state and city lists, each option with its parent. */
export interface GeoOptions {
  states: GeoOption[];
  cities: GeoOption[];
}

/** Answer to a photo upload. */
export interface PhotoUploadResult {
  photoId: string;
}
