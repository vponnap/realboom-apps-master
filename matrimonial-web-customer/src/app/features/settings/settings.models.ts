import { Diet, MaritalStatus } from '../profile/profile.models';
import { RouAmount } from 'rou-shared-lib';

export type NotificationChannel = 'PUSH' | 'EMAIL' | 'SMS' | 'NONE';

/** matrimonial-api AccountSelfResponse (the fields the settings page shows). */
export interface AccountSelf {
  userId: string;
  email?: string | null;
  phoneNumber?: string | null;
  emailVerified: boolean;
  phoneVerified: boolean;
  photoVerified: boolean;
  verificationLevel?: string | null;
  lastLoginAt?: string | null;
  passwordRotationDue?: boolean;
}

/** How the member wants to hear about each kind of event (NotificationPreferenceResponse / Request). */
export interface NotificationPreferences {
  newInterestChannel: NotificationChannel;
  interestAcceptedChannel: NotificationChannel;
  newMatchChannel: NotificationChannel;
  newMessageChannel: NotificationChannel;
}

/** The member's partner preferences (PreferenceResponse / PreferenceRequest). */
export interface PartnerPreferenceData {
  minAge?: number | null;
  maxAge?: number | null;
  preferredCommunities?: string[] | null;
  preferredLocations?: string[] | null;
  preferredEducation?: string[] | null;
  preferredProfessions?: string[] | null;
  preferredDiets?: Diet[] | null;
  minHeightCm?: number | null;
  maxHeightCm?: number | null;
  preferredMaritalStatuses?: MaritalStatus[] | null;
  /** Income range bounds { code, value } (money stage 3). */
  minAnnualIncome?: RouAmount | null;
  maxAnnualIncome?: RouAmount | null;
}
