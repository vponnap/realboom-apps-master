import { SearchFilters } from './members.models';

/** Audit screen keys (never rename or translate once released). */
export const MEMBERS_SCREEN_KEYS = {
  discover: 'members.search',
  profile: 'members.profile',
} as const;

/** Results per page of the search. */
export const SEARCH_PAGE_SIZE = 12;

/** Ages the search accepts. */
export const AGE_RANGE = { min: 18, max: 100 } as const;

/** A search form with nothing filled in. */
export const EMPTY_FILTERS: SearchFilters = {
  name: '',
  minAge: null,
  maxAge: null,
  city: '',
  state: '',
  country: '',
  community: '',
  religion: '',
  education: '',
  profession: '',
  diet: '',
  familyType: '',
};

/** Tabs of the discover screen. */
export type DiscoverTab = 'suggested' | 'search';
export const DISCOVER_TABS: readonly DiscoverTab[] = ['suggested', 'search'];

/** Text filters of the form, in display order, with the translation key of each label. */
export const TEXT_FILTERS: readonly { key: keyof SearchFilters; labelKey: string }[] = [
  { key: 'country', labelKey: 'customerApp.profile.fields.country' },
  { key: 'state', labelKey: 'customerApp.profile.fields.state' },
  { key: 'city', labelKey: 'customerApp.profile.fields.city' },
  { key: 'religion', labelKey: 'customerApp.profile.fields.religion' },
  { key: 'community', labelKey: 'customerApp.profile.fields.community' },
  { key: 'education', labelKey: 'customerApp.profile.fields.education' },
  { key: 'profession', labelKey: 'customerApp.profile.fields.profession' },
];

/** Details shown on another member's page, in order; a coded value names its enum so it can be translated. */
export const DETAIL_FIELDS: readonly { key: string; labelKey: string; enumName?: string }[] = [
  { key: 'maritalStatus', labelKey: 'customerApp.profile.fields.maritalStatus', enumName: 'MaritalStatus' },
  { key: 'heightCm', labelKey: 'customerApp.profile.fields.heightCm' },
  { key: 'religion', labelKey: 'customerApp.profile.fields.religion' },
  { key: 'community', labelKey: 'customerApp.profile.fields.community' },
  { key: 'motherTongue', labelKey: 'customerApp.profile.fields.motherTongue' },
  { key: 'gothram', labelKey: 'customerApp.profile.fields.gothram' },
  { key: 'nakshatra', labelKey: 'customerApp.profile.fields.nakshatra' },
  { key: 'education', labelKey: 'customerApp.profile.fields.education' },
  { key: 'profession', labelKey: 'customerApp.profile.fields.profession' },
  { key: 'annualIncome', labelKey: 'customerApp.profile.fields.annualIncome' },
  { key: 'diet', labelKey: 'customerApp.profile.fields.diet', enumName: 'Diet' },
  { key: 'bodyType', labelKey: 'customerApp.profile.fields.bodyType', enumName: 'BodyType' },
  { key: 'familyType', labelKey: 'customerApp.profile.fields.familyType', enumName: 'FamilyType' },
  { key: 'familyValues', labelKey: 'customerApp.profile.fields.familyValues', enumName: 'FamilyValues' },
  { key: 'createdBy', labelKey: 'customerApp.profile.fields.createdBy', enumName: 'CreatedBy' },
];

/** Why a member may report another (matrimonial-api ReportReason). */
export const REPORT_REASONS = ['INAPPROPRIATE_PHOTOS', 'FAKE_PROFILE', 'HARASSMENT', 'SPAM', 'OTHER'] as const;
export type ReportReason = (typeof REPORT_REASONS)[number];

/** Longest note a report may carry. */
export const REPORT_NOTES_MAX = 2000;

/** Fields that stay visible even when the member keeps the rest of their profile private. */
export const ALWAYS_VISIBLE_FIELDS: readonly string[] = ['maritalStatus', 'religion', 'community'];
