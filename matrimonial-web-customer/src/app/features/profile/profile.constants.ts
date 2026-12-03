import {
  BodyType,
  ConfigCategory,
  Diet,
  FamilyType,
  FamilyValues,
  Gender,
  MaritalStatus,
  ProfileCreatedBy,
  ReviewStatus,
} from './profile.models';

/** Audit screen keys (never rename or translate once released). */
export const PROFILE_SCREEN_KEYS = {
  overview: 'profile.overview',
  edit: 'profile.edit',
} as const;

/** Route paths below `/profile`. */
export const PROFILE_PATHS = {
  overview: '/profile',
  edit: '/profile/edit',
} as const;

/** HTTP status the API answers a member who has no profile yet. */
export const NO_PROFILE_STATUS = 404;

/** Photo rules enforced by the API (and checked here first so the member gets an answer at once). */
export const PHOTO_LIMITS = {
  maxCount: 6,
  maxBytes: 5 * 1024 * 1024,
  types: ['image/jpeg', 'image/png', 'image/webp'],
} as const;

/** Biggest page of config options (every active option is wanted for a suggestion list). */
export const CONFIG_OPTIONS_PAGE_SIZE = 1000;

/** Height range (cm) the form accepts; the API itself accepts a wider one (50 to 272). */
export const HEIGHT_RANGE_CM = { min: 120, max: 220 } as const;

/** Longest "about me" text offered in the form. */
export const ABOUT_ME_MAX_LENGTH = 1000;

/** Translation keys of each enum code: `customerApp.profile.enums.<ENUM>.<CODE>`. */
export function enumKey(enumName: string, code: string): string {
  return `customerApp.profile.enums.${enumName}.${code}`;
}

export const GENDERS: readonly Gender[] = ['MALE', 'FEMALE'];
export const MARITAL_STATUSES: readonly MaritalStatus[] = ['NEVER_MARRIED', 'DIVORCED', 'WIDOWED', 'AWAITING_DIVORCE'];
export const DIETS: readonly Diet[] = ['VEGETARIAN', 'NON_VEGETARIAN', 'EGGETARIAN', 'VEGAN'];
export const BODY_TYPES: readonly BodyType[] = ['SLIM', 'AVERAGE', 'ATHLETIC', 'HEAVY'];
export const FAMILY_TYPES: readonly FamilyType[] = ['NUCLEAR', 'JOINT'];
export const FAMILY_VALUES: readonly FamilyValues[] = ['TRADITIONAL', 'MODERATE', 'LIBERAL'];
export const CREATED_BY: readonly ProfileCreatedBy[] = ['SELF', 'PARENT', 'SIBLING', 'RELATIVE', 'FRIEND'];

/** Config categories behind the suggestion lists of the form, by form control. */
export const CONFIG_CATEGORY_BY_CONTROL: Readonly<Record<string, ConfigCategory>> = {
  community: 'COMMUNITY',
  religion: 'RELIGION',
  motherTongue: 'MOTHER_TONGUE',
  gothram: 'GOTHRAM',
  nakshatra: 'NAKSHATRA',
  education: 'EDUCATION',
  profession: 'PROFESSION',
  country: 'COUNTRY',
};

/** A state follows the country, a city follows the state: the child answer is cleared when its parent is changed by hand. */
export const GEO_PARENT_CONTROL: Readonly<Record<string, string>> = { state: 'country', city: 'state' };

/** Tone of the review state's badge. */
export const REVIEW_STATUS_TONES: Readonly<Record<ReviewStatus, 'success' | 'warning' | 'danger'>> = {
  PENDING_REVIEW: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
};

/** Fields shown on the overview, grouped in the order of the form. */
export const OVERVIEW_SECTIONS: readonly { titleKey: string; fields: readonly { key: string; labelKey: string; enumName?: string }[] }[] = [
  {
    titleKey: 'customerApp.profile.sections.basics',
    fields: [
      { key: 'gender', labelKey: 'customerApp.profile.fields.gender', enumName: 'Gender' },
      { key: 'maritalStatus', labelKey: 'customerApp.profile.fields.maritalStatus', enumName: 'MaritalStatus' },
      { key: 'heightCm', labelKey: 'customerApp.profile.fields.heightCm' },
      { key: 'createdBy', labelKey: 'customerApp.profile.fields.createdBy', enumName: 'CreatedBy' },
    ],
  },
  {
    titleKey: 'customerApp.profile.sections.background',
    fields: [
      { key: 'religion', labelKey: 'customerApp.profile.fields.religion' },
      { key: 'community', labelKey: 'customerApp.profile.fields.community' },
      { key: 'motherTongue', labelKey: 'customerApp.profile.fields.motherTongue' },
      { key: 'gothram', labelKey: 'customerApp.profile.fields.gothram' },
      { key: 'nakshatra', labelKey: 'customerApp.profile.fields.nakshatra' },
    ],
  },
  {
    titleKey: 'customerApp.profile.sections.career',
    fields: [
      { key: 'education', labelKey: 'customerApp.profile.fields.education' },
      { key: 'profession', labelKey: 'customerApp.profile.fields.profession' },
      { key: 'annualIncome', labelKey: 'customerApp.profile.fields.annualIncome' },
    ],
  },
  {
    titleKey: 'customerApp.profile.sections.location',
    fields: [
      { key: 'city', labelKey: 'customerApp.profile.fields.city' },
      { key: 'state', labelKey: 'customerApp.profile.fields.state' },
      { key: 'country', labelKey: 'customerApp.profile.fields.country' },
    ],
  },
  {
    titleKey: 'customerApp.profile.sections.lifestyle',
    fields: [
      { key: 'diet', labelKey: 'customerApp.profile.fields.diet', enumName: 'Diet' },
      { key: 'bodyType', labelKey: 'customerApp.profile.fields.bodyType', enumName: 'BodyType' },
      { key: 'familyType', labelKey: 'customerApp.profile.fields.familyType', enumName: 'FamilyType' },
      { key: 'familyValues', labelKey: 'customerApp.profile.fields.familyValues', enumName: 'FamilyValues' },
    ],
  },
];

/** Which tab of the profile centre is showing. */
export type ProfileTab = 'details' | 'photos';

/** The tabs of the profile centre: two stay on the page, two lead to the settings screens. */
export const PROFILE_TABS: readonly { key: string; labelKey: string; icon: string; link?: string }[] = [
  { key: 'details', labelKey: 'customerApp.profile.centre.tabs.details', icon: 'bi-person-lines-fill' },
  { key: 'photos', labelKey: 'customerApp.profile.centre.tabs.photos', icon: 'bi-images' },
  { key: 'preferences', labelKey: 'customerApp.profile.centre.tabs.preferences', icon: 'bi-sliders', link: '/settings/preferences' },
  { key: 'account', labelKey: 'customerApp.profile.centre.tabs.account', icon: 'bi-shield-lock', link: '/settings' },
];

/** Icons for the information tiles, in the order of {@link OVERVIEW_SECTIONS}. */
export const OVERVIEW_SECTION_ICONS: readonly string[] = ['bi-person-vcard', 'bi-globe2', 'bi-mortarboard', 'bi-geo-alt', 'bi-heart', 'bi-people'];

/** Query parameter of the profile overview that opens it on a tab (`/profile?tab=photos`). */
export const PROFILE_TAB_PARAM = 'tab';

/** Form controls an agent verifies in agent-led mode: the member cannot change them (the API answers PERSONAL_DETAILS_LOCKED). */
export const LOCKED_PERSONAL_CONTROLS = ['fullName', 'gender', 'dateOfBirth'] as const;
