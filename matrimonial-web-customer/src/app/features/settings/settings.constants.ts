import { NotificationChannel, NotificationPreferences } from './settings.models';

/** Audit screen keys (never rename or translate once released). */
export const SETTINGS_SCREEN_KEYS = {
  account: 'settings.account',
  preferences: 'settings.preferences',
} as const;

export const SETTINGS_PATHS = {
  account: '/settings',
  preferences: '/settings/preferences',
  blocked: '/blocked',
} as const;

/** Channels a member may pick for each kind of event. */
export const NOTIFICATION_CHANNELS: readonly NotificationChannel[] = ['PUSH', 'EMAIL', 'SMS', 'NONE'];

/** The events a member can choose a channel for, with the form control and label of each. */
export const NOTIFICATION_EVENTS: readonly { key: keyof NotificationPreferences; labelKey: string }[] = [
  { key: 'newInterestChannel', labelKey: 'customerApp.settings.notifications.newInterest' },
  { key: 'interestAcceptedChannel', labelKey: 'customerApp.settings.notifications.interestAccepted' },
  { key: 'newMatchChannel', labelKey: 'customerApp.settings.notifications.newMatch' },
  { key: 'newMessageChannel', labelKey: 'customerApp.settings.notifications.newMessage' },
];

/** A phone verification code. */
export const PHONE_CODE_PATTERN = /^[0-9]{6}$/;

/** Word a member must type to confirm deleting their account. */
export const DELETE_CONFIRM_WORD = 'DELETE';

/** Longest list entry count and length offered for the free-text preference lists. */
export const PREFERENCE_LIST_SEPARATOR = ',';

/** The pick-from-the-list boxes of the partner preferences: each reads one reference list (the same lists the sign-up form uses). */
export const PREFERENCE_PICKER_CATEGORY: Readonly<Record<string, string>> = {
  communities: 'COMMUNITY',
  locationStates: 'STATE',
  locationCities: 'CITY',
  education: 'EDUCATION',
  professions: 'PROFESSION',
};

/** Which typed field of the preferences form a picked value is added to. */
export const PREFERENCE_PICKER_TARGET: Readonly<Record<string, 'communities' | 'locations' | 'education' | 'professions'>> = {
  communities: 'communities',
  locationStates: 'locations',
  locationCities: 'locations',
  education: 'education',
  professions: 'professions',
};
